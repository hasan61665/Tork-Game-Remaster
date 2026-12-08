#!/usr/bin/env python3
"""Run official UE Viewer on a local machine without uploading game files.
Only exports resources; never overwrites original packages."""
import argparse, pathlib, subprocess, zipfile, tempfile, shutil, stat, json
P=pathlib.Path
MAX=8*1024**3

def unpack(src,dst,depth=0):
    if depth>4: raise ValueError("Nested archive depth limit")
    dst.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(src) as z:
        total=0
        for e in z.infolist():
            n=pathlib.PurePosixPath(e.filename)
            if n.is_absolute() or ".." in n.parts or "\\" in e.filename or stat.S_ISLNK(e.external_attr>>16):
                raise ValueError("Unsafe archive path")
            total+=e.file_size
            if total>MAX: raise ValueError("8 GiB archive limit")
            p=dst.joinpath(*n.parts)
            if e.is_dir(): p.mkdir(parents=True,exist_ok=True); continue
            p.parent.mkdir(parents=True,exist_ok=True)
            with z.open(e) as i,p.open("xb") as o: shutil.copyfileobj(i,o,1024*1024)
            if p.suffix.lower() in {".obb",".zip",".apk"} and zipfile.is_zipfile(p):
                unpack(p,p.with_name(p.name+".unpacked"),depth+1)
def main():
    a=argparse.ArgumentParser()
    a.add_argument("--umodel",required=True,type=P,help="Official local UE Viewer executable")
    a.add_argument("--output",required=True,type=P)
    a.add_argument("inputs",nargs="+",type=P)
    args=a.parse_args()
    exe=args.umodel.resolve(); out=args.output.resolve()
    if not exe.is_file(): a.error("UE Viewer executable missing")
    out.mkdir(parents=True,exist_ok=False)
    results=[]
    with tempfile.TemporaryDirectory(prefix="tork-ue3-") as td:
        root=P(td)
        for i,f in enumerate(args.inputs):
            f=f.resolve()
            dest=root/str(i)
            if zipfile.is_zipfile(f): unpack(f,dest)
            elif f.is_dir(): shutil.copytree(f,dest)
            else: dest.mkdir();shutil.copy2(f,dest/f.name)
        packages=[p for p in root.rglob("*") if p.is_file() and p.suffix.lower() in {".xxx",".upk",".u",".umap",".pcc",".ukx"}]
        if not packages: raise RuntimeError("No known Unreal package extension found")
        for index,p in enumerate(packages):
            target=out/"exports"/str(index)
            target.mkdir(parents=True)
            cmd=[str(exe),"-export","-android","-png","-nomesh","-nostat","-noanim","-path="+str(root),"-out="+str(target),str(p)]
            try:
                with (target/"umodel.log").open("wb") as log:
                    r=subprocess.run(cmd,stdout=log,stderr=subprocess.STDOUT,timeout=900)
                count=sum(1 for x in target.rglob("*") if x.suffix.lower() in {".png",".tga",".dds"})
                results.append({"package":str(p.relative_to(root)),"exit":r.returncode,"exported_images":count})
            except subprocess.TimeoutExpired:
                results.append({"package":str(p.relative_to(root)),"error":"timeout"})
    (out/"report.json").write_text(json.dumps(results,indent=2),encoding="utf-8")
    if not any(x.get("exported_images",0)>0 for x in results): raise RuntimeError("UE Viewer did not export any textures. See logs.")
if __name__=="__main__": main()
