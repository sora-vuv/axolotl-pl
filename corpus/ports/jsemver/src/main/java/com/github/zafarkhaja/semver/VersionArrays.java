/*
 * The MIT License. Copyright 2012-2024 Zafar Khaja <zafarkhaja@gmail.com>.
 */
package com.github.zafarkhaja.semver;

import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Java support for the Axolotl port: the varargs methods of {@link Version}, which Axolotl cannot declare. */
public interface VersionArrays {

    Version nextMajorVersion(long major, List<String> ids);

    Version nextMinorVersion(long minor, List<String> ids);

    Version nextPatchVersion(long patch, List<String> ids);

    Version nextPreReleaseVersion(List<String> ids);

    Version withBuildMetadata(List<String> ids);

    long majorVersion();

    long minorVersion();

    long patchVersion();

    default Version nextMajorVersion(String... preReleaseIds) {
        return nextMajorVersion(Math.incrementExact(majorVersion()), preReleaseIds);
    }

    default Version nextMajorVersion(long major, String... preReleaseIds) {
        return nextMajorVersion(major, Version.zeroOrMoreNonNulls(listOf(preReleaseIds), "preReleaseIds"));
    }

    default Version nextMinorVersion(String... preReleaseIds) {
        return nextMinorVersion(Math.incrementExact(minorVersion()), preReleaseIds);
    }

    default Version nextMinorVersion(long minor, String... preReleaseIds) {
        return nextMinorVersion(minor, Version.zeroOrMoreNonNulls(listOf(preReleaseIds), "preReleaseIds"));
    }

    default Version nextPatchVersion(String... preReleaseIds) {
        return nextPatchVersion(Math.incrementExact(patchVersion()), preReleaseIds);
    }

    default Version nextPatchVersion(long patch, String... preReleaseIds) {
        return nextPatchVersion(patch, Version.zeroOrMoreNonNulls(listOf(preReleaseIds), "preReleaseIds"));
    }

    default Version nextPreReleaseVersion(String... ids) {
        return nextPreReleaseVersion(Version.zeroOrMoreNonNulls(listOf(ids), "ids"));
    }

    default Version withBuildMetadata(String... ids) {
        return withBuildMetadata(Version.oneOrMoreNonNulls(listOf(ids), "ids"));
    }

    private static @Nullable List<@Nullable String> listOf(String @Nullable [] ids) {
        return ids == null ? null : Arrays.asList(ids);
    }
}
