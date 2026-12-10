"""Prepare authorized Unity source or recursively unpack game inputs for recovery."""
import argparse, json, pathlib, shutil, stat, zipfile
P=pathlib.Path
LIMIT=12*1024**3
def unpack(src,dest,budget=None):
    dest.mkdir(parents=True,exist_ok=True)
    budget=[0,0] if budget is None else budget
    with zipfile.ZipFile(src) as z:
        for e in z.infolist():
            n=pathlib.PurePosixPath(e.filename)
            if n.is_absolute() or ".." in n.parts or "\\" in e.filename or stat.S_ISLNK(e.external_attr>>16):raise ValueError("Unsafe archive entry: "+e.filename)
            budget[0]+=e.file_size;budget[1]+=1
            if budget[0]>LIMIT or budget[1]>500000:raise ValueError("Combined archive size/entry limit")
            target=dest.joinpath(*n.parts)
            if e.is_dir():target.mkdir(parents=True,exist_ok=True)
            else:
                target.parent.mkdir(parents=True,exist_ok=True)
                with z.open(e) as a,target.open("xb") as b:shutil.copyfileobj(a,b,1024*1024)
def roots(folder):
    return [p.parent.parent for p in folder.rglob("ProjectVersion.txt") if p.parent.name=="ProjectSettings" and (p.parent.parent/"Assets").is_dir()]
def project_root(folder):
    r=roots(folder)
    if len(r)!=1:raise ValueError("Expected one valid Unity source project, found "+str(len(r)))
    return r[0]
def copy_project(root,dest):
    shutil.copytree(root,dest,ignore=shutil.ignore_patterns("Library","Temp","Logs","obj",".git"))
def prepare(archive,mode,work):
    work.mkdir(parents=True,exist_ok=False)
    budget=[0,0];src=work/"job"
    if zipfile.is_zipfile(archive) and archive.suffix.lower() not in (".apk",".obb",".apks",".xapk"):unpack(archive,src,budget)
    else:src.mkdir()
    manifest=src/"tork-job.json"
    if manifest.exists():
        meta=json.loads(manifest.read_text(encoding="utf-8"))
        if meta.get("schema")!=1 or meta.get("operation")!=mode:raise ValueError("Tork job mode mismatch")
        inputs=[]
        for name in meta["files"]:
            path=(src/name).resolve()
            if not path.is_relative_to(src.resolve()) or not path.is_file():raise ValueError("Invalid job input")
            inputs.append(path)
        if not inputs:raise ValueError("Empty job")
    else:inputs=[archive]
    if mode!="recover":
        for i,p in enumerate(inputs):
            if p.suffix.lower()==".zip" and zipfile.is_zipfile(p) and manifest.exists():unpack(p,work/f"source-{i}",budget)
        found=roots(work)
        if len(found)>1:raise ValueError("Multiple Unity projects; select exactly one")
        if found:
            copy_project(found[0],work/"project")
            (work/"route.txt").write_text("source",encoding="utf-8")
            return
        if mode!="AutoWebGL":raise ValueError("Unity source project with Assets and ProjectSettings required")
    data=work/"game";data.mkdir()
    def expand(file,dest,depth):
        if depth>4:raise ValueError("Nested archive depth limit")
        if zipfile.is_zipfile(file):
            unpack(file,dest,budget)
            nested=[p for p in dest.rglob("*") if p.is_file() and p.suffix.lower() in (".apk",".obb",".apks",".xapk",".zip") and zipfile.is_zipfile(p)]
            for j,p in enumerate(nested):
                expand(p,dest/f"nested-{j}",depth+1);p.unlink()
        else:
            dest.mkdir(parents=True,exist_ok=True);budget[0]+=file.stat().st_size
            if budget[0]>LIMIT:raise ValueError("Recovery size limit")
            shutil.copy2(file,dest/file.name)
    for i,p in enumerate(inputs):expand(p,data/str(i),0)
    (work/"route.txt").write_text("recover",encoding="utf-8")
if __name__=="__main__":
    a=argparse.ArgumentParser()
    a.add_argument("archive",type=P);a.add_argument("mode",choices=["recover","WebGL","AutoWebGL","Android"]);a.add_argument("work",type=P)
    x=a.parse_args();prepare(x.archive.resolve(),x.mode,x.work.resolve())
