import tempfile, unittest
from pathlib import Path
from source_web import verify
class WebTest(unittest.TestCase):
    def test_missing(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d); (p/"index.html").write_text('<script src="game.js"></script>')
            with self.assertRaises(ValueError): verify(p)
            (p/"game.js").write_text("console.log('ok')")
            verify(p)
    def test_invalid_index(self):
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaises(ValueError):verify(Path(d))
if __name__=="__main__":unittest.main()
