"""Small harness checks; the fake launcher never starts Gradle or a JVM."""

import argparse
import importlib.util
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("edit_loop", Path(__file__).with_name("edit_loop.py"))
edit_loop = importlib.util.module_from_spec(spec)
spec.loader.exec_module(edit_loop)

FAKE_GRADLE = r'''#!/usr/bin/env python3
import os, pathlib, shutil, sys, time
if '--version' in sys.argv:
    print('Gradle fake-test\nLauncher JVM: fake-test-only')
    sys.exit(0)
p = pathlib.Path(sys.argv[sys.argv.index('-p')+1])
b = p/'build'
if 'clean' in sys.argv and b.exists(): shutil.rmtree(b)
s = (p/'src/main/axl/org/apache/commons/cli/Option.axl').read_bytes()
if os.environ.get('EDIT_LOOP_FAKE_FAIL') and b'[edit-loop sample' in s:
    print('intentional fake compile failure')
    sys.exit(7)
previous = b/'previous'
same = previous.exists() and previous.read_bytes() == s
for suffix, directory in [('java', b/'generated/axl/main'), ('class', b/'classes/java/main')]:
    directory.mkdir(parents=True, exist_ok=True)
    if not same:
        (directory/('Option.'+suffix)).write_bytes(s)
        (directory/('Other.'+suffix)).write_bytes(b'unchanged')
previous.write_bytes(s)
profile = b/'reports/profile'/('profile-'+str(time.time_ns())+'.html')
profile.parent.mkdir(parents=True, exist_ok=True)
status = 'UP-TO-DATE' if same else ''
profile.write_text('<table>'+''.join('<tr><td class="indentPath">:'+t+'</td><td class="numeric">0.001s</td><td>'+status+'</td></tr>' for t in ['generateAxl','compileJava'])+'</table>')
print('Reusing configuration cache.')
print('Translated 1 .axl file(s)' if not same else 'Both tasks UP-TO-DATE')
print('See the profiling report at: '+profile.as_uri())
'''


class HarnessTest(unittest.TestCase):
    def fixture(self, root):
        repo = root / "repo"
        repo.mkdir()
        (repo / "build.gradle.kts").write_text('allprojects {\n version = "0.4.0"\n}\n')
        source = repo / "corpus/ports/commons-cli" / edit_loop.OPTION
        source.parent.mkdir(parents=True)
        source.write_bytes(b'package example\n// ' + edit_loop.MARKER + b'\n')
        java = repo / "corpus/ports/commons-cli/src/main/java/Other.java"
        java.parent.mkdir(parents=True)
        java.write_text('class Other {}')
        for module in edit_loop.MODULES:
            directory = repo / "build/test-repo/org/axl" / module / "0.4.0"
            directory.mkdir(parents=True)
            for suffix in ("pom", "jar"):
                (directory / f"{module}-0.4.0.{suffix}").write_text("fake artifact")
        marker = repo / "build/test-repo/org/axl/lang/org.axl.lang.gradle.plugin/0.4.0"
        marker.mkdir(parents=True)
        (marker / "org.axl.lang.gradle.plugin-0.4.0.pom").write_text("fake marker")
        launcher = root / "fake-gradle"
        launcher.write_text(FAKE_GRADLE)
        launcher.chmod(0o755)
        args = argparse.Namespace(output=root / "output %20 space", gradle=launcher, repetitions=1, warmups=1, timeout=10, skip_publish=True)
        return repo, source, args

    @unittest.skipIf(os.name == "nt", "fake executable uses a POSIX shebang")
    def test_four_cases_profiles_and_restoration(self):
        with tempfile.TemporaryDirectory() as temp:
            repo, source, args = self.fixture(Path(temp))
            original = source.read_bytes()
            with patch.object(edit_loop, "git_output", return_value="fake-revision"):
                output = edit_loop.execute(args, repo)
            results = json.loads((output / "results.json").read_text())
            self.assertEqual(results["metadata"]["sources"], {"axl": 1, "java": 1})
            self.assertIsNone(results["error"])
            self.assertEqual({r["case"] for r in results["runs"] if r["phase"] == "sample"}, set(edit_loop.CASES))
            for row in results["runs"]:
                if row["case"] in ("body", "declaration"):
                    self.assertEqual(row["tasks"][":compileJava"]["result"], "")
                    self.assertEqual(row["generated"]["changes"]["content_changed"], ["Option.java"])
                self.assertTrue((output / row["profile"]).is_file())
                for flag in ("--no-build-cache", "--configuration-cache", "--no-parallel", "--max-workers=2"):
                    self.assertIn(flag, row["command"])
            self.assertEqual(source.read_bytes(), original)
            self.assertEqual((output / "project" / edit_loop.OPTION).read_bytes(), original)
            self.assertIn("fake-test-only", results["metadata"]["gradle_version_output"])

    @unittest.skipIf(os.name == "nt", "fake executable uses a POSIX shebang")
    def test_failed_edit_retains_logs_and_restores_source(self):
        with tempfile.TemporaryDirectory() as temp:
            repo, source, args = self.fixture(Path(temp))
            with patch.object(edit_loop, "git_output", return_value="fake-revision"), patch.dict(os.environ, {"EDIT_LOOP_FAKE_FAIL": "1"}):
                with self.assertRaisesRegex(edit_loop.MeasurementError, "command exited 7; log:"):
                    edit_loop.execute(args, repo)
            self.assertEqual((args.output / "project" / edit_loop.OPTION).read_bytes(), source.read_bytes())
            result = json.loads((args.output / "results.json").read_text())
            self.assertIn("command exited 7", result["error"])
            self.assertIn("intentional fake compile failure", (args.output / "logs/body-sample-0.log").read_text())

    @unittest.skipIf(os.name == "nt", "fake executable uses a POSIX shebang")
    def test_protocol_rejects_cache_hits_and_unexpected_recompiles(self):
        for replacement, message in [("'FROM-CACHE'", "did not execute"), ("''", "was not UP-TO-DATE")]:
            with self.subTest(replacement=replacement), tempfile.TemporaryDirectory() as temp:
                repo, _, args = self.fixture(Path(temp))
                args.gradle.write_text(FAKE_GRADLE.replace("status = 'UP-TO-DATE' if same else ''", "status = " + replacement))
                with patch.object(edit_loop, "git_output", return_value="fake-revision"):
                    with self.assertRaisesRegex(edit_loop.MeasurementError, message):
                        edit_loop.execute(args, repo)

    def test_nonempty_output_is_rejected_without_overwrite(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            sentinel = root / "keep"
            sentinel.write_text("untouched")
            with self.assertRaisesRegex(edit_loop.MeasurementError, "must be empty"):
                edit_loop.prepare_output(root, root)
            self.assertEqual(sentinel.read_text(), "untouched")

    def test_profile_minutes_and_html_escaping(self):
        parser = edit_loop.ProfileParser()
        parser.feed('<tr><td class="indentPath">:a&amp;b</td><td class="numeric">1m 2.500s</td><td>UP-TO-DATE</td></tr>')
        self.assertEqual(parser.tasks[":a&b"], {"seconds": 62.5, "result": "UP-TO-DATE"})


if __name__ == "__main__":
    unittest.main()
