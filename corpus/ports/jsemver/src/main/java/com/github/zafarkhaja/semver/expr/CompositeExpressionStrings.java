/*
 * The MIT License. Copyright 2012-2024 Zafar Khaja <zafarkhaja@gmail.com>.
 */
package com.github.zafarkhaja.semver.expr;

import com.github.zafarkhaja.semver.Version;

/**
 * Java support for the Axolotl port: {@code interpret(String)} of {@link CompositeExpression}. Written in Axolotl next
 * to {@code interpret(Version)}, the overload is either rejected or marked {@code @Override} (finding B1).
 */
public interface CompositeExpressionStrings {

    boolean interpret(Version version);

    default boolean interpret(String version) {
        return interpret(Version.parse(version));
    }
}
