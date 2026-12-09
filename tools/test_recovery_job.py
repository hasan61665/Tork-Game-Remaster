import json,tempfile,unittest,zipfile
from pathlib import Path
from recovery_job import collect
from unreal_web import prepare,verify
class RecoveryTests(unittest.TestCase):
    def test_inventory(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d); a=p/"game.apk"; out=p/"tmp";out.mkdir()
            with zipfile.ZipFile(a,"w") as z:
                z.writestr("classes.dex",b"dex");z.writestr("lib/arm64-v8a/libgame.so",b"elf")
            apk,dex,items=collect([a],out)
            self.assertEqual(apk,[a]);self.assertEqual(len(items),2)
    def test_unreal_project(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d);a=p/"game.zip"
            with zipfile.ZipFile(a,"w") as z:
                z.writestr("Game/Game.uproject",json.dumps({"EngineAssociation":"4.27"}))
                z.writestr("Game/Content/test.txt","content")
            self.assertEqual(prepare(a,p/"work").name,"Game.uproject")
            out=p/"web";out.mkdir();(out/"Game.html").write_text("html")
            with self.assertRaises(RuntimeError):verify(out)
            (out/"Game.wasm.gz").write_bytes(b"wasm");verify(out)
if __name__=="__main__":unittest.main()
