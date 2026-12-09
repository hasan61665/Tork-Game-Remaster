"""Build only a reviewed source project already configured for a web target."""
import argparse, pathlib, shutil, subprocess, zipfile
from unity_prepare import unpack
from html.parser import HTMLParser
from urllib.parse import urlsplit, unquote

class References(HTMLParser):
    def __init__(self):
        super().__init__(); self.paths=[]
    def handle_starttag(self, tag, attrs):
        a=dict(attrs)
        if tag in ("script","img","audio","video","source","iframe") and a.get("src"):
            self.paths.append(a["src"])
        if tag=="link" and a.get("rel") in ("stylesheet","modulepreload","preload") and a.get("href"):
            self.paths.append(a["href"])

def verify(out):
    index=out/"index.html"
    if not index.is_file() or not index.stat().st_size: raise ValueError("No index.html")
    p=References();p.feed(index.read_text(encoding="utf-8",errors="replace"))
    missing=[]
    for ref in p.paths:
        u=urlsplit(ref)
        if u.scheme or u.netloc or not u.path: continue
        target=(out/unquote(u.path).lstrip("/")).resolve()
        if not target.is_relative_to(out.resolve()) or not target.is_file():missing.append(ref)
    if missing: raise ValueError("Missing local web assets: "+", ".join(missing[:30]))

def run(archive, mode, work, out, relative, artifact):
    work.mkdir(parents=True, exist_ok=False); unpack(archive,work/"source")
    base=(work/"source").resolve(); project=(base/relative).resolve()
    if not project.is_relative_to(base) or not project.is_dir(): raise ValueError("Invalid project root")
    if mode=="Emscripten":
        if not (project/"CMakeLists.txt").is_file(): raise ValueError("CMake source project required")
        build=work/"build"
        subprocess.run(["emcmake","cmake","-S",str(project),"-B",str(build),"-DCMAKE_BUILD_TYPE=Release"],check=True,timeout=900)
        subprocess.run(["cmake","--build",str(build),"--parallel","2"],check=True,timeout=3600)
        root=build
    else:
        if not (project/"gradlew").is_file() or not (project/"html").is_dir(): raise ValueError("libGDX project with HTML/GWT module and Gradle wrapper required")
        subprocess.run(["bash","gradlew","--no-daemon","html:dist"],cwd=project,check=True,timeout=3600)
        root=project/"html"/"build"
    selected=(root/artifact).resolve()
    if not selected.is_relative_to(root.resolve()) or not selected.is_dir(): raise ValueError("Invalid web output directory")
    verify(selected)
    shutil.copytree(selected,out)
    verify(out)

if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("archive",type=pathlib.Path);p.add_argument("mode",choices=["Emscripten","LibGDX"])
    p.add_argument("work",type=pathlib.Path);p.add_argument("output",type=pathlib.Path)
    p.add_argument("--project-root",default=".");p.add_argument("--web-output",default=".")
    a=p.parse_args()
    run(a.archive.resolve(),a.mode,a.work.resolve(),a.output.resolve(),a.project_root,a.web_output)
