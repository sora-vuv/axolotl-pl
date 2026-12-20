#!/usr/bin/env python3
"""Measure a normal Gradle edit/compile loop in an isolated commons-cli copy."""

import argparse
import datetime
import hashlib
import html.parser
import json
import os
from pathlib import Path
import platform
import re
import shutil
import statistics
import subprocess
import sys
import tempfile
import time
from urllib.parse import urlparse
from urllib.request import url2pathname

MODULES = ("axl-runtime", "axl-compiler", "axl-compiler-javac", "axl-smap", "axl-gradle-plugin")
CASES = ("clean", "unchanged", "body", "declaration")
OPTION = Path("src/main/axl/org/apache/commons/cli/Option.axl")
MARKER = b"Either opt or longOpt must be specified"


class MeasurementError(Exception):
    pass


class ProfileParser(html.parser.HTMLParser):
    def __init__(self):
        super().__init__()
        self.tasks = {}
        self.cells = []
        self.cell = None
        self.task_row = False

    def handle_starttag(self, tag, attrs):
        if tag == "tr":
            self.cells, self.task_row = [], False
        elif tag == "td":
            self.cell = []
            self.task_row |= "indentPath" in dict(attrs).get("class", "").split()

    def handle_data(self, data):
        if self.cell is not None:
            self.cell.append(data)

    def handle_endtag(self, tag):
        if tag == "td" and self.cell is not None:
            self.cells.append("".join(self.cell).strip())
            self.cell = None
        elif tag == "tr" and self.task_row and len(self.cells) == 3:
            name, duration, result = self.cells
            parts = re.findall(r"(\d+(?:\.\d+)?)\s*([hms])", duration)
            if not parts or re.sub(r"\d+(?:\.\d+)?\s*[hms]|\s+", "", duration):
                raise MeasurementError("unsupported Gradle profile duration: " + duration)
            seconds = sum(float(n) * {"h": 3600, "m": 60, "s": 1}[unit] for n, unit in parts)
            self.tasks[name] = {"seconds": seconds, "result": result}


def snapshot(directory, suffix):
    return {
        path.relative_to(directory).as_posix(): {
            "sha256": hashlib.sha256(path.read_bytes()).hexdigest(),
            "mtime_ns": path.stat().st_mtime_ns,
        }
        for path in sorted(directory.rglob("*" + suffix))
    }


def changes(before, after):
    return {
        "added": sorted(after.keys() - before.keys()),
        "removed": sorted(before.keys() - after.keys()),
        "content_changed": sorted(k for k in before.keys() & after.keys() if before[k]["sha256"] != after[k]["sha256"]),
        "rewritten": sorted(k for k in before.keys() & after.keys() if before[k]["mtime_ns"] != after[k]["mtime_ns"]),
    }


def prepare_output(repo, requested):
    if requested is None:
        parent = repo / "benchmarks/build"
        parent.mkdir(parents=True, exist_ok=True)
        return Path(tempfile.mkdtemp(prefix="edit-loop-", dir=parent))
    output = requested.resolve()
    if output.exists() and (not output.is_dir() or any(output.iterdir())):
        raise MeasurementError("output directory must be empty: " + str(output))
    output.mkdir(parents=True, exist_ok=True)
    return output


def project_version(repo):
    match = re.search(r'^\s*version\s*=\s*"([^"\n]+)"', (repo / "build.gradle.kts").read_text(), re.MULTILINE)
    if not match:
        raise MeasurementError("cannot read the version from build.gradle.kts")
    return match[1]


def prepare_project(repo, output, version):
    project = output / "project"
    sources = repo / "corpus/ports/commons-cli/src/main"
    for kind in ("axl", "java"):
        shutil.copytree(sources / kind, project / "src/main" / kind)
    # as_uri handles spaces, Windows drive letters and non-ASCII paths; JSON quoting is valid Kotlin here.
    repository = json.dumps((repo / "build/test-repo").as_uri())
    (project / "settings.gradle.kts").write_text(f'''pluginManagement {{
    repositories {{
        exclusiveContent {{
            forRepository {{ maven {{ url = uri({repository}) }} }}
            filter {{ includeGroup("org.axl"); includeGroup("org.axl.lang") }}
        }}
        gradlePluginPortal()
    }}
    plugins {{ id("org.axl.lang") version {json.dumps(version)} }}
}}
dependencyResolutionManagement {{
    repositories {{
        exclusiveContent {{
            forRepository {{ maven {{ url = uri({repository}) }} }}
            filter {{ includeGroup("org.axl") }}
        }}
        mavenCentral()
    }}
}}
rootProject.name = "axl-edit-loop"
''', encoding="utf-8")
    (project / "build.gradle.kts").write_text('''plugins {
    java
    id("org.axl.lang")
}
java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }
''', encoding="utf-8")
    (project / "gradle.properties").write_text('''org.gradle.caching=false
org.gradle.parallel=false
org.gradle.configuration-cache=true
org.gradle.workers.max=2
''', encoding="utf-8")
    return project


def command(argv, repo, log, timeout):
    start = time.perf_counter()
    try:
        with log.open("w", encoding="utf-8") as stream:
            stream.write("Command: " + json.dumps(argv) + "\n")
            stream.flush()
            result = subprocess.run(argv, cwd=repo, stdout=stream, stderr=subprocess.STDOUT, timeout=timeout)
    except (OSError, subprocess.TimeoutExpired) as exc:
        raise MeasurementError(f"{exc}; log: {log}") from exc
    elapsed = time.perf_counter() - start
    if result.returncode:
        raise MeasurementError(f"command exited {result.returncode}; log: {log}")
    return elapsed


def linux_cpu_max():
    # Best effort only: this is not a complete effective CPU/cpuset calculation.
    try:
        return Path("/sys/fs/cgroup/cpu.max").read_text().strip() if sys.platform == "linux" else None
    except OSError:
        return None


def git_output(repo, *args):
    result = subprocess.run(["git", *args], cwd=repo, capture_output=True, text=True, check=True)
    return result.stdout.strip()


def write_results(output, metadata, records, error=None):
    data = {"metadata": metadata, "error": error, "runs": records}
    (output / "results.json").write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    lines = ["# Gradle edit/compile loop", "", f"Revision: `{metadata['revision']}`; Axolotl {metadata['axl_version']}.",
             f"Sources: {metadata['sources'].get('axl', 0)} Axolotl, {metadata['sources'].get('java', 0)} Java files.", "",
             "| Case | Samples | Wall median (s) | generateAxl median (s) | compileJava median (s) | Task outcomes (generate / compile) |",
             "|---|---:|---:|---:|---:|---|"]
    for case in CASES:
        rows = [r for r in records if r["case"] == case and r["phase"] == "sample"]
        if rows:
            values = [statistics.median(r["wall_seconds"] for r in rows)]
            values += [statistics.median(r["tasks"][task]["seconds"] for r in rows) for task in (":generateAxl", ":compileJava")]
            outcomes = sorted({" / ".join(r["tasks"][task]["result"] or "EXECUTED" for task in (":generateAxl", ":compileJava")) for r in rows})
            lines.append(f"| {case} | {len(rows)} | " + " | ".join(f"{v:.3f}" for v in values) + " | " + "; ".join(outcomes) + " |")
    lines += ["", "All normal strict, Error Prone and NullAway checks remain enabled. Configuration cache is on; build cache is off.",
              "Wall time includes the launcher/client. Task times come from Gradle profiles. Cases run in groups: JIT warming and shared-machine drift mean differences between body and declaration edits are not causal comparisons.",
              "", "See results.json for commands, runtime metadata, warmups, task outcomes, hashes and mtime changes; logs/ and profiles/ retain raw evidence."]
    if error:
        lines += ["", "Run incomplete: " + error]
    (output / "RESULTS.md").write_text("\n".join(lines) + "\n", encoding="utf-8")


def sample(args, repo, output, project, launcher, case, phase, index):
    tag = f"{case}-{phase}-{index}"
    generated = project / "build/generated/axl/main"
    classes = project / "build/classes/java/main"
    before_java, before_classes = snapshot(generated, ".java"), snapshot(classes, ".class")
    tasks = ["clean", "compileJava"] if case == "clean" else ["compileJava"]
    argv = [str(launcher), "-p", str(project), *tasks, "--console=plain", "--profile", "--info",
            "--no-build-cache", "--configuration-cache", "--no-parallel", "--max-workers=2"]
    log = output / "logs" / (tag + ".log")
    elapsed = command(argv, repo, log, args.timeout)
    text = log.read_text(encoding="utf-8", errors="replace")
    match = re.search(r"profiling report at:\s*(file:[^\r\n]+\.html)", text)
    if not match:
        raise MeasurementError(f"no Gradle profile URL; log: {log}")
    url = urlparse(match[1])
    profile = Path(url2pathname(("//" + url.netloc if url.netloc else "") + url.path))
    copied = output / "profiles" / (tag + ".html")
    shutil.copy2(profile, copied)
    for name in ("css", "js"):
        if (profile.parent / name).is_dir():
            shutil.copytree(profile.parent / name, copied.parent / name, dirs_exist_ok=True)
    parser = ProfileParser()
    parser.feed(copied.read_text(encoding="utf-8"))
    if not {":generateAxl", ":compileJava"} <= parser.tasks.keys():
        raise MeasurementError(f"profile is missing compile tasks: {copied}")
    outcomes = [parser.tasks[task]["result"] for task in (":generateAxl", ":compileJava")]
    if case in ("clean", "body", "declaration") and any(outcomes):
        raise MeasurementError(f"{case} {phase} did not execute both compile tasks ({outcomes}); log: {log}")
    if case == "unchanged" and outcomes != ["UP-TO-DATE", "UP-TO-DATE"]:
        raise MeasurementError(f"unchanged {phase} was not UP-TO-DATE for both tasks ({outcomes}); log: {log}")
    after_java, after_classes = snapshot(generated, ".java"), snapshot(classes, ".class")
    return {
        "case": case, "phase": phase, "index": index, "command": argv, "wall_seconds": elapsed,
        "tasks": parser.tasks, "log": str(log.relative_to(output)), "profile": str(copied.relative_to(output)),
        "configuration_cache_reused": "Reusing configuration cache." in text,
        "translated_files": [int(n) for n in re.findall(r"Translated (\d+) \.axl file", text)],
        "generated": {"changes": changes(before_java, after_java), "snapshot": after_java},
        "classes": {"changes": changes(before_classes, after_classes), "snapshot": after_classes},
    }


def execute(args, repo):
    output = prepare_output(repo, args.output)
    print("Results: " + str(output), flush=True)
    for name in ("logs", "profiles"):
        (output / name).mkdir()
    launcher = (args.gradle or repo / ("gradlew.bat" if os.name == "nt" else "gradlew")).resolve()
    metadata = {"revision": git_output(repo, "rev-parse", "HEAD"), "dirty_paths": git_output(repo, "status", "--porcelain"),
                "axl_version": project_version(repo), "repository": str(repo), "launcher": str(launcher),
                "started_utc": datetime.datetime.now(datetime.timezone.utc).isoformat(), "platform": platform.platform(),
                "python": platform.python_version(), "reported_logical_cpu_count": os.cpu_count(),
                "linux_cgroup_v2_cpu_max": linux_cpu_max(), "java_home_environment": os.environ.get("JAVA_HOME"),
                "repetitions": args.repetitions, "warmups": args.warmups, "sources": {}}
    records, original, option, error = [], None, None, None
    try:
        if not args.skip_publish:
            tasks = [f":{module}:publishAllPublicationsToTestRepoRepository" for module in MODULES]
            command([str(launcher), *tasks, "--console=plain"], repo, output / "logs/publish.log", args.timeout)
        artifacts = repo / "build/test-repo"
        for module in MODULES:
            for suffix in ("pom", "jar"):
                artifact = artifacts / "org/axl" / module / metadata["axl_version"] / f"{module}-{metadata['axl_version']}.{suffix}"
                if not artifact.is_file():
                    raise MeasurementError(f"missing published {module} {suffix}; run without --skip-publish")
        marker = artifacts / "org/axl/lang/org.axl.lang.gradle.plugin" / metadata["axl_version"] / f"org.axl.lang.gradle.plugin-{metadata['axl_version']}.pom"
        if not marker.is_file():
            raise MeasurementError("missing Gradle plugin marker; run without --skip-publish")
        metadata["published_artifacts"] = {
            p.relative_to(artifacts).as_posix(): hashlib.sha256(p.read_bytes()).hexdigest()
            for p in sorted(artifacts.rglob("*")) if p.is_file() and metadata["axl_version"] in p.parts and p.suffix in (".jar", ".pom", ".module")
        }
        command([str(launcher), "--version", "--console=plain"], repo, output / "logs/gradle-version.log", args.timeout)
        metadata["gradle_version_output"] = (output / "logs/gradle-version.log").read_text(encoding="utf-8", errors="replace")
        project = prepare_project(repo, output, metadata["axl_version"])
        metadata["sources"] = {kind: len(list((project / "src/main" / kind).rglob("*." + suffix))) for kind, suffix in (("axl", "axl"), ("java", "java"))}
        option = project / OPTION
        original = option.read_bytes()
        if original.count(MARKER) != 1 or b"fn editLoopProbe" in original or b"fn editLoopWarmup" in original:
            raise MeasurementError("Option.axl no longer has the expected unique edit fixture")
        for case in CASES:
            option.write_bytes(original)
            if case == "declaration":
                records.append(sample(args, repo, output, project, launcher, "restore", "setup", 0))
            for phase, count in (("warmup", args.warmups), ("sample", args.repetitions)):
                for index in range(count):
                    if case == "body":
                        suffix = f" [edit-loop {phase} {index % 2}]".encode()
                        option.write_bytes(original.replace(MARKER, MARKER + suffix))
                    elif case == "declaration":
                        name = "Warmup" if phase == "warmup" else "Probe"
                        option.write_bytes(original + f"\nfn editLoop{name}{index % 2}() -> Int = 1\n".encode())
                    row = sample(args, repo, output, project, launcher, case, phase, index)
                    records.append(row)
                    write_results(output, metadata, records)
                    print(f"{case} {phase} {index + 1}: {row['wall_seconds']:.3f}s", flush=True)
    except (MeasurementError, OSError, ValueError, subprocess.SubprocessError, KeyboardInterrupt) as exc:
        error = str(exc) or "interrupted"
        raise MeasurementError(error) from exc
    finally:
        if option is not None and original is not None:
            option.write_bytes(original)
        write_results(output, metadata, records, error)
    return output


def positive(value):
    number = int(value)
    if number < 1:
        raise argparse.ArgumentTypeError("must be at least 1")
    return number


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gradle", type=Path, help="Gradle executable/launcher path (default: this checkout's gradlew)")
    parser.add_argument("--output", type=Path, help="empty output directory (default: a new directory under benchmarks/build)")
    parser.add_argument("--repetitions", type=positive, default=4, help="measured repetitions per case (default: 4)")
    parser.add_argument("--warmups", type=positive, default=2, help="executed warmups per case (default: 2)")
    parser.add_argument("--timeout", type=positive, default=600, help="timeout in seconds per Gradle invocation (default: 600)")
    parser.add_argument("--skip-publish", action="store_true", help="use artifacts already published to this checkout's build/test-repo")
    args = parser.parse_args()
    try:
        execute(args, Path(__file__).resolve().parents[1])
    except (MeasurementError, OSError, subprocess.SubprocessError) as exc:
        print("edit_loop: " + str(exc), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
