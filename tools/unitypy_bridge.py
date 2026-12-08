#!/usr/bin/env python3
"""Offline UnityPy bridge: export a catalog, then apply reviewed replacements.
Works on individual assets or bundles. A desktop/Termux Python environment with native UnityPy dependencies is required."""
import argparse, json, pathlib, re, hashlib
import UnityPy
from PIL import Image
P=pathlib.Path
def read_obj(obj):
    return obj.parse_as_object() if hasattr(obj,"parse_as_object") else obj.read()
def key(obj):
    return hashlib.sha256((str(obj.assets_file.name)+":"+str(obj.path_id)).encode()).hexdigest()[:24]
def main():
    a=argparse.ArgumentParser()
    a.add_argument("source",type=P,help="Unity serialized file or bundle, with resource sidecars nearby")
    a.add_argument("directory",type=P,help="Catalog and replacement files")
    a.add_argument("--apply",type=P,help="Write edited asset to a NEW path")
    args=a.parse_args()
    if not args.source.is_file(): a.error("Select an individual Unity asset or bundle")
    if args.apply and (args.apply.exists() or args.apply.resolve()==args.source.resolve()): a.error("Output must be a new path")
    env=UnityPy.load(str(args.source)); args.directory.mkdir(parents=True,exist_ok=True)
    source_hash=hashlib.sha256(args.source.read_bytes()).hexdigest()
    catalog=[];changed=0
    if args.apply:
        index=json.loads((args.directory/"catalog.json").read_text(encoding="utf8"))
        if index["source_sha256"]!=source_hash: raise ValueError("Catalog is not from this source")
    for obj in env.objects:
        typ=obj.type.name
        if typ not in ("Texture2D","TextAsset"):continue
        ident=key(obj)
        try:
            data=read_obj(obj)
            entry={"id":ident,"name":data.m_Name,"type":typ,"path_id":obj.path_id}
            if typ=="Texture2D":
                entry.update(width=data.m_Width,height=data.m_Height,format=int(data.m_TextureFormat))
                if args.apply:
                    path=args.directory/(ident+".replacement.png")
                    if not path.exists():continue
                    with Image.open(path) as img:
                        # Avoid implicit atlas coordinate / texture dimension changes by default.
                        if img.size!=(data.m_Width,data.m_Height):raise ValueError("Replacement must preserve dimensions")
                        original_format=int(data.m_TextureFormat)
                        mips=data.m_MipCount or 1
                        data.set_image(img.convert("RGBA"),target_format=data.m_TextureFormat,mip_count=mips)
                        if int(data.m_TextureFormat)!=original_format:raise ValueError("Original texture format not preserved")
                        data.save();changed+=1
                else:data.image.save(args.directory/(ident+".png"))
            else:
                if args.apply:
                    path=args.directory/(ident+".replacement.txt")
                    if not path.exists():continue
                    data.m_Script=path.read_bytes().decode("utf8");data.save();changed+=1
                else:(args.directory/(ident+".txt")).write_bytes(data.m_Script.encode("utf8","surrogateescape"))
            catalog.append(entry)
        except Exception as ex:
            if args.apply:raise
            catalog.append({"id":ident,"type":typ,"error":str(ex)})
    if not args.apply:
        (args.directory/"catalog.json").write_text(json.dumps({"source_sha256":source_hash,"objects":catalog},ensure_ascii=False,indent=2),encoding="utf8")
        print("Catalog objects:",len(catalog))
        return
    if not changed:raise RuntimeError("No replacement files applied")
    tmp=args.apply.with_suffix(args.apply.suffix+".partial")
    try:
        tmp.write_bytes(env.file.save())
        check=UnityPy.load(str(tmp))
        if len(list(check.objects))!=len(list(env.objects)):raise RuntimeError("Object count changed after save")
        tmp.rename(args.apply)
    finally:tmp.unlink(missing_ok=True)
    print("Saved and reopened",changed,"edited objects; game runtime not tested")
if __name__=="__main__":main()
