import tempfile, unittest, zipfile
from pathlib import Path
from godot_job import prepare, ensure_web_preset
class GodotJobTest(unittest.TestCase):
    def test_source_and_preset(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d); z=p/"project.zip"
            with zipfile.ZipFile(z,"w") as a:
                a.writestr("game/project.godot",'config_version=5\n[rendering]\nrenderer/rendering_method="gl_compatibility"\n')
                a.writestr("game/main.gd","extends Node\n")
            project=prepare(z,"GodotWeb",p/"work")
            self.assertTrue((project/"main.gd").is_file())
            self.assertEqual(ensure_web_preset(project),"Tork Web")
            self.assertEqual(ensure_web_preset(project),"Tork Web")
    def test_reject_non_source(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d); z=p/"game.zip"
            with zipfile.ZipFile(z,"w") as a:a.writestr("assets/file.txt","no source")
            with self.assertRaises(ValueError):prepare(z,"GodotWeb",p/"work")
    def test_reject_renderer(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d); (p/"project.godot").write_text("config_version=5\n")
            with self.assertRaises(ValueError):ensure_web_preset(p)
if __name__=="__main__":unittest.main()
