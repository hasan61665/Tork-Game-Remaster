"""Package a reviewed Unreal source project with a locally installed HTML5-enabled UE4."""
import argparse, json, os, pathlib, shutil, subprocess, zipfile
from recovery_job import inputs
from unity_prepare import unpack

def prepare(archive,work):
    files=inputs(archive,"UnrealWeb",work)
    for i,p in enumerate(files):
        if not zipfile.is_zipfile(p):raise ValueError("Unreal source ZIP required")
        unpack(p,work/f"source-{i}")
    roots=list(work.glob("source-*/**/*.uproject"))
    if len(roots)!=1:raise ValueError(f"Expected one .uproject, found {len(roots)}")
    project=roots[0]
    if not (project.parent/"Content").is_dir():raise ValueError("Content directory missing; cooked APK is not source")
    data=json.loads(project.read_text(encoding="utf-8-sig"))
    version=str(data.get("EngineAssociation",""))
    if version and version[0].isdigit() and not version.startswith(("4.24","4.27")):raise ValueError("Use an explicitly ported UE 4.24/4.27 project")
    return project

def verify(out):
    html=[p for p in out.rglob("*.html") if p.is_file() and p.stat().st_size and p.name.lower()!="readme.html"]
    wasm=[p for p in out.rglob("*") if p.is_file() and p.stat().st_size and p.name.lower().endswith((".wasm",".wasm.gz",".wasm.br"))]
    if not html or not wasm:raise RuntimeError("HTML5/WASM output missing")
    return html,wasm

def build(archive,work,out,engine):
    project=prepare(archive,work)
    version=json.loads((engine/"Engine/Build/Build.version").read_text(encoding="utf-8"))
    if version.get("MajorVersion")!=4 or version.get("MinorVersion") not in (24,27):raise ValueError("HTML5-enabled UE 4.24 or 4.27 required")
    if not (engine/"Engine/Platforms/HTML5").is_dir():raise ValueError("HTML5 platform extension missing")
    uat=engine/"Engine/Build/BatchFiles/RunUAT.bat"
    if not uat.is_file():raise ValueError("RunUAT.bat missing")
    out.mkdir(parents=True,exist_ok=False)
    args=[str(uat),"BuildCookRun",f"-project={project}","-noP4","-platform=HTML5","-clientconfig=Development","-build","-cook","-stage","-pak","-package","-archive",f"-archivedirectory={out}","-unattended","-utf8output"]
    # Windows batch runner; reject shell control characters in paths.
    if any(any(c in str(p) for c in '&|<>^%!\r\n"') for p in (uat,project,out)):raise ValueError("Unsupported Windows path characters")
    subprocess.run(args,check=True,timeout=14400)
    html,wasm=verify(out)
    (out/"TORK-BUILD-REPORT.json").write_text(json.dumps({"html":[str(p.relative_to(out)) for p in html],"wasm":[str(p.relative_to(out)) for p in wasm],"runtime_tested":False},indent=2),encoding="utf-8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for x in ("archive","work","output","engine"):p.add_argument(x,type=pathlib.Path)
    a=p.parse_args();build(a.archive.resolve(),a.work.resolve(),a.output.resolve(),a.engine.resolve())
