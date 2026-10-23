/*
 * The MIT License. Copyright 2012-2024 Zafar Khaja <zafarkhaja@gmail.com>.
 */
package com.github.zafarkhaja.semver;

import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Java support for the Axolotl port: the varargs methods of {@link Version.Builder}, which Axolotl cannot declare. */
public interface BuilderArrays {

    Version.Builder setPreReleaseVersion(List<String> ids);

    Version.Builder addPreReleaseIdentifiers(List<String> ids);

    Version.Builder setBuildMetadata(List<String> ids);

    Version.Builder addBuildIdentifiers(List<String> ids);

    default Version.Builder setPreReleaseVersion(String... ids) {
        return setPreReleaseVersion(Version.oneOrMoreNonNulls(listOf(ids), "ids"));
    }

    default Version.Builder addPreReleaseIdentifiers(String... ids) {
        return addPreReleaseIdentifiers(Version.oneOrMoreNonNulls(listOf(ids), "ids"));
    }

    default Version.Builder setBuildMetadata(String... ids) {
        return setBuildMetadata(Version.oneOrMoreNonNulls(listOf(ids), "ids"));
    }

    default Version.Builder addBuildIdentifiers(String... ids) {
        return addBuildIdentifiers(Version.oneOrMoreNonNulls(listOf(ids), "ids"));
    }

    private static @Nullable List<@Nullable String> listOf(String @Nullable [] ids) {
        return ids == null ? null : Arrays.asList(ids);
    }
}
