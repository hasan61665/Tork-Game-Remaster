"""Prepare a Tork job archive. Only run on a disposable, trusted CI runner."""
import argparse, json, pathlib, shutil, stat, zipfile
P = pathlib.Path
LIMIT = 12 * 1024**3

def unpack(src, dest):
    dest.mkdir(parents=True, exist_ok=True)
    total = 0
    with zipfile.ZipFile(src) as z:
        for e in z.infolist():
            n = pathlib.PurePosixPath(e.filename)
            if n.is_absolute() or ".." in n.parts or "\\" in e.filename or stat.S_ISLNK(e.external_attr >> 16):
                raise ValueError("Unsafe archive entry: " + e.filename)
            total += e.file_size
            if total > LIMIT:
                raise ValueError("Archive exceeds 12 GiB")
            target = dest.joinpath(*n.parts)
            if e.is_dir():
                target.mkdir(parents=True, exist_ok=True)
            else:
                target.parent.mkdir(parents=True, exist_ok=True)
                with z.open(e) as inp, target.open("xb") as out:
                    shutil.copyfileobj(inp, out, 1024*1024)

def project_root(folder):
    roots = [p.parent.parent for p in folder.rglob("ProjectVersion.txt")
             if p.parent.name == "ProjectSettings" and (p.parent.parent / "Assets").is_dir()]
    if len(roots) != 1:
        raise ValueError("Expected one valid Unity source project, found " + str(len(roots)))
    return roots[0]

def prepare(archive, mode, work):
    work.mkdir(parents=True, exist_ok=False)
    src = work / "job"
    unpack(archive, src)
    manifest = src / "tork-job.json"
    if manifest.exists():
        meta = json.loads(manifest.read_text())
        if meta.get("schema") != 1 or meta.get("operation") != mode:
            raise ValueError("Tork job mode mismatch")
        inputs = []
        for name in meta["files"]:
            path = (src / name).resolve()
            if not path.is_relative_to(src.resolve()) or not path.is_file():
                raise ValueError("Invalid job input")
            inputs.append(path)
    else:
        inputs = []
    if mode == "recover":
        data = work / "game"
        data.mkdir()
        if not inputs:
            inputs = [archive]
        for i, file in enumerate(inputs):
            out = data / str(i)
            if zipfile.is_zipfile(file):
                unpack(file, out)
                for j, sub in enumerate(list(out.rglob("*"))):
                    if sub.is_file() and sub.suffix.lower() in {".apk",".obb"} and zipfile.is_zipfile(sub):
                        unpack(sub, data / f"nested-{i}-{j}")
            else:
                shutil.copy2(file, data / (str(i) + "-" + file.name))
        print(data)
        return
    if inputs:
        for i, file in enumerate(inputs):
            if zipfile.is_zipfile(file):
                unpack(file, work / ("source-" + str(i)))
    root = project_root(work)
    shutil.copytree(root, work / "project", ignore=shutil.ignore_patterns("Library","Temp","Logs","obj",".git"))
    print(work / "project")

if __name__ == "__main__":
    a = argparse.ArgumentParser()
    a.add_argument("archive", type=P)
    a.add_argument("mode", choices=["recover","WebGL","Android"])
    a.add_argument("work", type=P)
    args = a.parse_args()
    prepare(args.archive.resolve(), args.mode, args.work.resolve())
