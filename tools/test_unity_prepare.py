import tempfile,unittest,zipfile,io,json
from pathlib import Path
from unity_prepare import prepare
class UnityPrepareTest(unittest.TestCase):
 def test_source(self):
  with tempfile.TemporaryDirectory() as d:
   p=Path(d);z=p/"source.zip"
   with zipfile.ZipFile(z,"w") as a:
    a.writestr("Game/ProjectSettings/ProjectVersion.txt","m_EditorVersion: 2022.3.62f1")
    a.writestr("Game/Assets/main.unity","scene")
   prepare(z,"AutoWebGL",p/"work")
   self.assertEqual((p/"work/route.txt").read_text(),"source")
   self.assertTrue((p/"work/project/Assets/main.unity").is_file())
 def test_nested_apks(self):
  with tempfile.TemporaryDirectory() as d:
   p=Path(d);z=p/"game.apks";b=io.BytesIO()
   with zipfile.ZipFile(b,"w") as a:a.writestr("assets/bin/Data/globalgamemanagers","unity")
   with zipfile.ZipFile(z,"w") as a:a.writestr("base.apk",b.getvalue())
   prepare(z,"AutoWebGL",p/"work")
   self.assertEqual((p/"work/route.txt").read_text(),"recover")
   self.assertTrue(list((p/"work/game").rglob("globalgamemanagers")))
 def test_job_source(self):
  with tempfile.TemporaryDirectory() as d:
   p=Path(d);z=p/"job.zip";b=io.BytesIO()
   with zipfile.ZipFile(b,"w") as a:
    a.writestr("ProjectSettings/ProjectVersion.txt","m_EditorVersion: 2022.3.62f1")
    a.writestr("Assets/main.unity","scene")
   with zipfile.ZipFile(z,"w") as a:
    a.writestr("inputs/1/source.zip",b.getvalue())
    a.writestr("tork-job.json",json.dumps({"schema":1,"operation":"AutoWebGL","files":["inputs/1/source.zip"]}))
   prepare(z,"AutoWebGL",p/"work")
   self.assertEqual((p/"work/route.txt").read_text(),"source")
 def test_reject_traversal(self):
  with tempfile.TemporaryDirectory() as d:
   p=Path(d);z=p/"bad.zip"
   with zipfile.ZipFile(z,"w") as a:a.writestr("../escape","bad")
   with self.assertRaises(ValueError):prepare(z,"AutoWebGL",p/"work")
if __name__=="__main__":unittest.main()
