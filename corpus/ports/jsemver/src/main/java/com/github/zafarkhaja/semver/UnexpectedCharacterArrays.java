/*
 * The MIT License. Copyright 2012-2024 Zafar Khaja <zafarkhaja@gmail.com>.
 */
package com.github.zafarkhaja.semver;

import com.github.zafarkhaja.semver.VersionParser.CharType;
import java.util.List;

/** Java support for the Axolotl port: the array form of {@link UnexpectedCharacterException#expectedCharTypes()}. */
public interface UnexpectedCharacterArrays {

    List<CharType> expectedCharTypes();

    default CharType[] getExpectedCharTypes() {
        return expectedCharTypes().toArray(new CharType[0]);
    }
}
