"""Extract authorized archives and recover DEX source without executing the APK."""
import argparse, json, pathlib, shutil, stat, subprocess, zipfile
from unity_prepare import unpack

LIMIT=12*1024**3
def inputs(archive, mode, work):
    work.mkdir(parents=True,exist_ok=False)
    if archive.suffix.lower() in (".apk",".dex",".obb",".apks",".xapk"):
        return [archive]
    job=work/"job"
    unpack(archive,job)
    manifest=job/"tork-job.json"
    if not manifest.is_file():return [archive]
    meta=json.loads(manifest.read_text(encoding="utf-8"))
    if meta.get("schema")!=1 or meta.get("operation")!=mode:raise ValueError("Job mode mismatch")
    result=[]
    for name in meta["files"]:
        p=(job/name).resolve()
        if not p.is_relative_to(job.resolve()) or not p.is_file():raise ValueError("Invalid job file")
        result.append(p)
    if not result:raise ValueError("No inputs")
    return result

def collect(files,out):
    apk=[]; dex=[]; inventory=[]; total=0; count=0
    def visit(p,depth):
        nonlocal total,count
        if depth>4:raise ValueError("Nested package depth limit")
        ext=p.suffix.lower()
        if ext in (".apk",".dex"):
            (apk if ext==".apk" else dex).append(p)
        if not zipfile.is_zipfile(p):
            inventory.append({"container":p.name,"type":ext,"size":p.stat().st_size})
            return
        with zipfile.ZipFile(p) as z:
            for e in z.infolist():
                if e.is_dir():continue
                count+=1
                if count>500000:raise ValueError("Entry limit")
                n=pathlib.PurePosixPath(e.filename)
                if n.is_absolute() or ".." in n.parts or "\\" in e.filename or stat.S_ISLNK(e.external_attr>>16):raise ValueError("Unsafe archive entry")
                total+=e.file_size
                if total>LIMIT:raise ValueError("Combined archive size limit")
                entry={"container":p.name,"path":e.filename,"size":e.file_size}
                inventory.append(entry)
                suffix=n.suffix.lower()
                if suffix in (".apk",".apks",".xapk",".zip",".obb") or (ext!=".apk" and suffix==".dex"):
                    target=out/f"nested-{count}{suffix}"
                    with z.open(e) as a,target.open("xb") as b:shutil.copyfileobj(a,b,1024*1024)
                    visit(target,depth+1)
    for p in files:visit(p,0)
    return apk,dex,inventory

def recover(archive,work,out,jadx):
    files=inputs(archive,"ApkRecover",work)
    scratch=work/"nested";scratch.mkdir()
    out.mkdir(parents=True,exist_ok=False)
    apk,dex,inventory=collect(files,scratch)
    (out/"inventory.json").write_text(json.dumps(inventory,ensure_ascii=False,indent=2),encoding="utf-8")
    results=[]
    for i,p in enumerate(apk+dex):
        target=out/f"code-{i+1}"
        log=out/f"jadx-{i+1}.log"
        with log.open("wb") as stream:
            try:
                r=subprocess.run([str(jadx),"-j","2","-d",str(target),str(p)],stdout=stream,stderr=subprocess.STDOUT,timeout=1800)
                status=r.returncode
            except subprocess.TimeoutExpired:status="timeout"
        java=sum(1 for x in target.rglob("*.java") if x.is_file())
        results.append({"input":p.name,"exit":status,"java_files":java})
    native=[e for e in inventory if e.get("path","").lower().endswith(".so")]
    (out/"recovery-report.json").write_text(json.dumps({"results":results,"native_libraries":native,"status":"partial_recovery","notes":"JADX source is approximate; .so files are inventoried, not C++ source. No HTML5 or buildability guarantee."},ensure_ascii=False,indent=2),encoding="utf-8")
    if not results:raise RuntimeError("No APK/DEX input; inventory only")
    if not any(x["java_files"] for x in results):raise RuntimeError("No Java source recovered; see logs")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("archive",type=pathlib.Path);p.add_argument("work",type=pathlib.Path);p.add_argument("output",type=pathlib.Path);p.add_argument("jadx",type=pathlib.Path)
    a=p.parse_args();recover(a.archive.resolve(),a.work.resolve(),a.output.resolve(),a.jadx.resolve())
