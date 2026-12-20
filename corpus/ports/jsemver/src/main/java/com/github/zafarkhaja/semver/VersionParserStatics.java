/*
 * The MIT License. Copyright 2012-2024 Zafar Khaja <zafarkhaja@gmail.com>.
 */
package com.github.zafarkhaja.semver;

/**
 * Java support for the Axolotl port: the static methods of {@link VersionParser} that give arrays. VersionParser
 * extends this class, so that {@code VersionParser.parsePreRelease(...)} keeps working for Java callers.
 */
abstract class VersionParserStatics {

    static String[] parsePreRelease(String preRelease) {
        return VersionParser.parsePreReleaseIds(preRelease).toArray(new String[0]);
    }

    static String[] parseBuild(String build) {
        return VersionParser.parseBuildIds(build).toArray(new String[0]);
    }
}
