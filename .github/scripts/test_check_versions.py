"""Exercise the real shell guard against isolated copies, without Gradle or Git calls."""

import json
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / ".github/scripts/check-versions.sh"
VERSION = re.search(r'^\s*version\s*=\s*"([^"\n]+)"', (ROOT / "build.gradle.kts").read_text(), re.MULTILINE)[1]


class VersionGuardTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        files = ["README.md", "editors/vscode/package.json", "editors/vscode/package-lock.json",
                 "editors/vscode/README.md", "samples/maven-app/pom.xml", "samples/multi-module-gradle/build.gradle.kts",
                 "axl-maven-plugin/pom.xml", "axl-maven-plugin/axl-archetype-quickstart/pom.xml",
                 "axl-maven-plugin/axl-archetype-quickstart/src/main/resources/META-INF/maven/archetype-metadata.xml",
                 "axl-maven-plugin/axl-archetype-quickstart/src/main/resources/archetype-resources/pom.xml",
                 "gradle/libs.versions.toml"]
        files += [str(p.relative_to(ROOT)) for p in (ROOT / "docs").glob("*.md")]
        files += [str(p.relative_to(ROOT)) for p in (ROOT / "axl-maven-plugin/src/it").glob("*/pom.xml")]
        for name in files:
            target = self.root / name
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(ROOT / name, target)
        # The guard only asks Gradle for the version. No build or network access is needed.
        stub = self.root / "gradlew"
        stub.write_text(f"#!/bin/sh\nprintf 'version: {VERSION}\\n'\n")
        stub.chmod(0o755)

    def check_guard(self):
        return subprocess.run(["sh", str(SCRIPT)], cwd=self.root, capture_output=True, text=True)

    def test_current_versions_pass(self):
        result = self.check_guard()
        self.assertEqual(result.returncode, 0, result.stderr)

    def test_each_lockfile_version_is_independently_checked(self):
        path = self.root / "editors/vscode/package-lock.json"
        original = json.loads(path.read_text())
        for nested in (False, True):
            with self.subTest(nested=nested):
                data = json.loads(json.dumps(original))
                (data["packages"][""] if nested else data)["version"] = "99.0.0"
                path.write_text(json.dumps(data, indent=2) + "\n")
                result = self.check_guard()
                self.assertNotEqual(result.returncode, 0)
                self.assertIn('packages[""]' if nested else '(root)', result.stderr)
                self.assertIn("99.0.0", result.stderr)

    def test_each_runtime_path_version_is_independently_checked(self):
        path = self.root / "docs/install.md"
        original = path.read_text()
        for before, after in [(f"axl-runtime/{VERSION}/", "axl-runtime/99.0.0/"),
                              (f"axl-runtime-{VERSION}.jar", "axl-runtime-99.0.0.jar")]:
            with self.subTest(copy=before):
                self.assertIn(before, original)
                path.write_text(original.replace(before, after))
                result = self.check_guard()
                self.assertNotEqual(result.returncode, 0)
                self.assertIn("docs/install.md", result.stderr)
                self.assertIn("99.0.0", result.stderr)


if __name__ == "__main__":
    unittest.main()
