"""Prepare authorized Godot source, run recovery or export on an isolated runner."""
import argparse, json, pathlib, re, shutil, subprocess, zipfile
from unity_prepare import unpack

def prepare(archive, mode, work):
    work.mkdir(parents=True, exist_ok=False)
    job = work / "job"
    if mode == "GodotRecover" and archive.suffix.lower() in (".pck", ".apk"):
        return archive
    unpack(archive, job)
    manifest = job / "tork-job.json"
    if manifest.exists():
        meta = json.loads(manifest.read_text(encoding="utf-8"))
        if meta.get("schema") != 1 or meta.get("operation") != mode:
            raise ValueError("Invalid Godot job")
        inputs = []
        for name in meta["files"]:
            p = (job / name).resolve()
            if not p.is_relative_to(job.resolve()) or not p.is_file():
                raise ValueError("Invalid input path")
            inputs.append(p)
    else:
        inputs = [archive]
    if mode == "GodotRecover":
        candidates = [p for p in inputs if p.suffix.lower() in (".apk", ".pck")]
        if not manifest.exists():
            candidates += [p for p in job.rglob("*") if p.is_file() and p.suffix.lower() in (".apk", ".pck")]
        if len(candidates) != 1:
            raise ValueError("Select exactly one authorized Godot APK/PCK")
        return candidates[0]
    if manifest.exists():
        for i, p in enumerate(inputs):
            if zipfile.is_zipfile(p):
                unpack(p, work / f"source-{i}")
    roots = [p.parent for p in work.rglob("project.godot") if p.is_file()]
    if len(roots) != 1:
        raise ValueError(f"Expected one Godot source project, found {len(roots)}")
    project = work / "project"
    shutil.copytree(roots[0], project, ignore=shutil.ignore_patterns(".godot", ".git", ".import"))
    return project

def ensure_web_preset(project):
    config = (project / "project.godot").read_text(encoding="utf-8")
    if not re.search(r'^config_version\s*=\s*5\s*$', config, re.M):
        raise ValueError("This workflow supports Godot 4 source projects")
    if re.search(r'\bC#\b', config) or list(project.rglob("*.csproj")):
        raise ValueError("Godot 4 .NET/C# web export is not supported by this workflow")
    if not re.search(r'^renderer/rendering_method\s*=\s*"gl_compatibility"', config, re.M):
        raise ValueError("Use Compatibility renderer before Web export; source is not silently changed")
    p = project / "export_presets.cfg"
    content = p.read_text(encoding="utf-8") if p.exists() else ""
    for section in re.split(r'(?=^\[preset\.\d+\]\s*$)', content, flags=re.M):
        if re.search(r'^platform\s*=\s*"Web"', section, re.M):
            m = re.search(r'^name\s*=\s*"([^"\n]+)"', section, re.M)
            if m: return m.group(1)
    indexes = [int(x) for x in re.findall(r'^\[preset\.(\d+)\]', content, re.M)]
    n = max(indexes, default=-1) + 1
    name = "Tork Web"
    if f'name="{name}"' in content:
        name += f" {n}"
    with p.open("a", encoding="utf-8") as f:
        f.write(f'\n[preset.{n}]\nname="{name}"\nplatform="Web"\nrunnable=true\nexport_filter="all_resources"\ninclude_filter=""\nexclude_filter=""\nexport_path=""\n\n[preset.{n}.options]\nvariant/thread_support=false\n')
    return name

def main():
    p = argparse.ArgumentParser()
    p.add_argument("archive", type=pathlib.Path)
    p.add_argument("mode", choices=("GodotWeb","GodotRecover"))
    p.add_argument("work", type=pathlib.Path)
    p.add_argument("executable", type=pathlib.Path)
    p.add_argument("output", type=pathlib.Path)
    args = p.parse_args()
    source = prepare(args.archive.resolve(), args.mode, args.work.resolve())
    out = args.output.resolve()
    out.mkdir(parents=True, exist_ok=False)
    binary = str(args.executable.resolve())
    if args.mode == "GodotRecover":
        subprocess.run([binary,"--headless",f"--recover={source}",f"--output-dir={out}"], check=True, timeout=1800)
        if not list(out.rglob("project.godot")):
            raise RuntimeError("No recovered project.godot; inspect recovery log")
        (out/"RECOVERY-STATUS.txt").write_text("Recovered source must be reviewed; no gameplay or full recovery guarantee.\n")
    else:
        preset = ensure_web_preset(source)
        subprocess.run([binary,"--headless","--path",str(source),"--editor","--import"],check=True,timeout=1800)
        subprocess.run([binary,"--headless","--path",str(source),"--export-release",preset,str(out/"index.html")],check=True,timeout=1800)
        if not all((out/f"index.{ext}").is_file() and (out/f"index.{ext}").stat().st_size>0 for ext in ("html","js","wasm","pck")):
            raise RuntimeError("Missing Godot Web output files")
if __name__ == "__main__":
    main()
