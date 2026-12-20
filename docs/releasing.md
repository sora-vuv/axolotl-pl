# Versions and releases

## What a version number means

Axolotl follows [semantic versioning](https://semver.org) adapted to 0.x, as [Stability](stability.md) describes:

- **0.y.0, a minor release:** new constructs, new options and changes of behaviour, each listed in the changelog.
  Before 1.0, source, default checking and Java API changes may require migration. Each is called out in the
  changelog and upgrade guide; deprecated syntax keeps its announced warning period.
- **0.y.z, a patch release:** fixes only, no new syntax and no new options. A program that compiled with 0.y.0
  according to the specified language keeps compiling with the same meaning. A fix can reject code accepted
  contrary to those rules, with the correction documented in the changelog.
- **1.0.0:** the specified language and public API are frozen; every 1.x keeps the meaning of correct code.

The CLI, the libraries, the Gradle and Maven plugins and the editor plugins always share one version number.

## Between releases

Main stays at the version of the last release, so that the version in the build, the POMs, the samples and the
documentation always names artifacts that exist (`.github/scripts/check-versions.sh` checks that they agree). Every
change goes into the section `## Unreleased` at the end of [CHANGELOG.md](https://github.com/sora-vuv/axolotl-pl/blob/main/CHANGELOG.md).
Main includes those unreleased changes even while its build version is the last release's. Check out the release
tag to reproduce a published version. The compatibility policy applies to published releases.

## Making a release

Before changing the version, run the retained application and legacy runtime
replacement checks in `audits/README.md` alongside the normal full check and
application corpus. Record which historical baseline was used; a source commit
does not establish the identity of a published artifact. The latest results and
coverage limits are in [Development audits](audits.md).

1. A release commit sets the new version everywhere `check-versions.sh` looks, renames `## Unreleased` to
   `## X.Y.Z (date)` and adds `.github/release/vX.Y.Z.md`, the notes the release page shows.
2. Once CI is green on that commit, the tag `vX.Y.Z` on it starts `.github/workflows/release.yml`, which checks
   that the tag is new and matches the build, runs `./gradlew check`, builds the zip, the editor plugins, the
   installers for Windows, macOS and Linux and the guides, and publishes them on a GitHub release.
3. The release can also be started by hand from the Actions tab with the tag to create.

The version guard uses Python 3 to read both lockfile version fields. The workflow installs the pinned guide
dependencies from `installers/guides/requirements.txt` and the Liberation/DejaVu fonts, then generates the six
English/Russian guides for the requested tag. The publishing job takes those generated PDFs from the build
artifact. Historical PDFs in `docs/guides` remain associated with their own versions.

To preview upcoming guides locally with those dependencies and fonts available:

```sh
python3 installers/guides/make.py 0.4.0 --output-dir build/release-guides
```

The libraries and plugins are not yet published to Maven Central or the Gradle Plugin Portal; the installers and the
zip carry them, and `axl setup` puts them into the local Maven repository.

## CI artifacts

CI cancels an older run when a newer push targets the same event and ref. Checks
of other branches and pull requests keep their own runs.

CI editor packages, failed-test reports, installer artifacts and files transferred
between release jobs are temporary and retained for five days. Published release assets are kept separately on the release
page. In ordinary CI, a failed upload of an editor package or standalone installer
produces a warning. The download may be missing even on a green run. Archive checks,
installer smoke tests and test suites remain mandatory. Release jobs require the transfers
between jobs to succeed, so a full Actions artifact store can block a release.

Changing the retention of future uploads does not shorten the expiration of
existing artifacts. The GitHub Actions storage quota must have room before those
uploads can succeed.
