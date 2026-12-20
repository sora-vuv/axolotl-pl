"""Guide configuration checks; no PDF rendering or real font dependency."""

from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import make


class GuideConfigurationTest(unittest.TestCase):
    def test_project_version_not_hardcoded(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "build.gradle.kts").write_text('allprojects {\n version = "0.4.0"\n}\n')
            self.assertEqual(make.project_version(root), "0.4.0")

    def test_both_liberation_layouts_and_clear_missing_font_errors(self):
        for layout in ("liberation", "liberation2"):
            with self.subTest(layout=layout), tempfile.TemporaryDirectory() as temp:
                root = Path(temp)
                directory = root / layout
                directory.mkdir()
                for face in ("Regular", "Bold", "Italic", "BoldItalic"):
                    (directory / f"LiberationSans-{face}.ttf").touch()
                with self.assertRaisesRegex(FileNotFoundError, "DejaVu"):
                    make.font_files(root)
                (root / "dejavu").mkdir()
                mono = root / "dejavu/DejaVuSansMono.ttf"
                mono.touch()
                self.assertEqual(make.font_files(root), (directory, mono))
        with tempfile.TemporaryDirectory() as temp:
            with self.assertRaisesRegex(FileNotFoundError, "Liberation Sans"):
                make.font_files(Path(temp))

    def test_positional_version_and_optional_output_directory(self):
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "pdfs"
            with patch("sys.argv", ["make.py", "0.4.0", "--output-dir", str(output)]), patch.object(make, "register_fonts"), patch.object(make, "build") as build, patch("builtins.print"):
                make.main()
            self.assertEqual(build.call_count, 6)
            self.assertEqual({call.args[0] for call in build.call_args_list}, {"0.4.0"})
            self.assertEqual({call.args[3] for call in build.call_args_list}, {output})

    def test_requested_version_reaches_guide_text_and_metadata(self):
        for system in ("windows", "macos", "linux"):
            for language in ("en", "ru"):
                with self.subTest(system=system, language=language):
                    blocks, metadata = make.guide("0.4.0", system, language)
                    text = str((blocks, metadata))
                    self.assertIn("axl 0.4.0", text)
                    self.assertIn("axolotl-0.4.0-", text)
                    self.assertNotIn("0.3.0", text)

    def test_omitted_version_uses_project_version(self):
        with tempfile.TemporaryDirectory() as temp:
            with patch("sys.argv", ["make.py", "--output-dir", temp]), patch.object(make, "project_version", return_value="0.8.0"), patch.object(make, "register_fonts"), patch.object(make, "build") as build, patch("builtins.print"):
                make.main()
            self.assertEqual({call.args[0] for call in build.call_args_list}, {"0.8.0"})


if __name__ == "__main__":
    unittest.main()
