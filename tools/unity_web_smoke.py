"""Serve the actual build locally and require a frame from the compiled Unity runtime."""
import argparse, functools, http.server, json, pathlib, threading
from playwright.sync_api import sync_playwright

def run(root,report):
    report.mkdir(parents=True,exist_ok=True)
    errors=[]; failed=[]; external=[]
    result={"status":"failed","scope":"desktop Chromium startup only; not full gameplay"}
    server=None
    try:
        candidates=[p for p in root.rglob("index.html") if p.is_file()]
        if len(candidates)!=1:raise RuntimeError(f"Expected one HTML entry, found {len(candidates)}")
        site=candidates[0].parent
        for suffix in (".wasm",".data",".framework.js",".loader.js"):
            if not any(p.name.endswith(suffix) and p.stat().st_size for p in site.rglob("*") if p.is_file()):
                raise RuntimeError("Missing uncompressed Unity build component "+suffix)
        handler=functools.partial(http.server.SimpleHTTPRequestHandler,directory=str(site))
        server=http.server.ThreadingHTTPServer(("127.0.0.1",0),handler)
        threading.Thread(target=server.serve_forever,daemon=True).start()
        with sync_playwright() as p:
            browser=p.chromium.launch(args=["--use-gl=angle","--use-angle=swiftshader","--enable-unsafe-swiftshader"])
            page=browser.new_page(viewport={"width":1280,"height":720},service_workers="block")
            origin=f"http://127.0.0.1:{server.server_port}"
            def route(r):
                if r.request.url.startswith(origin+"/") or r.request.url.startswith(("data:","blob:")):r.continue_()
                else:external.append(r.request.url);r.abort()
            page.route("**/*",route)
            page.on("pageerror",lambda e:errors.append(str(e)))
            page.on("requestfailed",lambda r:failed.append(r.url+" "+str(r.failure)))
            page.on("response",lambda r:failed.append(r.url+" HTTP "+str(r.status)) if r.status>=400 and not r.url.endswith("/favicon.ico") else None)
            page.on("dialog",lambda d:(errors.append(d.message),d.dismiss()))
            page.on("console",lambda c:errors.append(c.text) if c.type=="error" else None)
            try:
                page.goto(origin+"/index.html",wait_until="domcontentloaded",timeout=120000)
                probe=page.wait_for_function("window.__torkStartup && window.__torkStartup.frameReached === true",timeout=240000)
                result["probe"]=probe.json_value()
                page.wait_for_timeout(5000)
                if not page.locator("canvas").first.is_visible():raise RuntimeError("Unity canvas not visible")
                if errors or failed or external:raise RuntimeError("Browser errors, missing resources or external dependencies")
                result["status"]="startup_passed"
            finally:
                try:page.screenshot(path=str(report/"startup.png"),timeout=10000)
                except Exception:pass
                browser.close()
    except Exception as exc:
        result["failure"]=str(exc)
        raise
    finally:
        if server:server.shutdown()
        result.update(errors=errors,failed_requests=failed,external_requests=external)
        (report/"startup-report.json").write_text(json.dumps(result,indent=2),encoding="utf-8")
if __name__=="__main__":
    a=argparse.ArgumentParser();a.add_argument("root",type=pathlib.Path);a.add_argument("report",type=pathlib.Path)
    x=a.parse_args();run(x.root.resolve(),x.report.resolve())
