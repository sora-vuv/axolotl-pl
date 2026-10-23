/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.commons.cli;

import java.lang.reflect.Array;
import java.util.List;
import java.util.function.Supplier;

import axl.lang.Err;
import axl.lang.Ok;
import axl.lang.Result;

/**
 * Port support: the part of the {@link CommandLine} API that Axolotl cannot declare: methods that return arrays and
 * methods that throw the checked {@link ParseException}. The Axolotl class CommandLine implements the abstract
 * methods and inherits the default methods.
 */
public interface CommandLineApi {

    // Implemented by the Axolotl class CommandLine.

    List<String> getArgList();

    List<Option> getOptionList();

    List<String> getOptionValuesList(Option option);

    List<String> getOptionValuesList(OptionGroup optionGroup);

    List<String> getOptionValuesList(String optionName);

    Option resolveOption(String optionName);

    Result<Object, ParseException> parsedValue(Option option, Supplier<?> defaultValue);

    // The Java API shape.

    default String[] getArgs() {
        return JavaArrays.toArray(getArgList());
    }

    default Option[] getOptions() {
        return getOptionList().toArray(JavaArrays.EMPTY_OPTION_ARRAY);
    }

    default String[] getOptionValues(final char optionChar) {
        return getOptionValues(String.valueOf(optionChar));
    }

    default String[] getOptionValues(final Option option) {
        final List<String> values = getOptionValuesList(option);
        return values == null ? null : JavaArrays.toArray(values);
    }

    default String[] getOptionValues(final OptionGroup optionGroup) {
        final List<String> values = getOptionValuesList(optionGroup);
        return values == null ? null : JavaArrays.toArray(values);
    }

    default String[] getOptionValues(final String optionName) {
        final List<String> values = getOptionValuesList(optionName);
        return values == null ? null : JavaArrays.toArray(values);
    }

    default <T> T getParsedOptionValue(final char optionChar) throws ParseException {
        return getParsedOptionValue(String.valueOf(optionChar));
    }

    default <T> T getParsedOptionValue(final char optionChar, final Supplier<T> defaultValue) throws ParseException {
        return getParsedOptionValue(String.valueOf(optionChar), defaultValue);
    }

    default <T> T getParsedOptionValue(final char optionChar, final T defaultValue) throws ParseException {
        return getParsedOptionValue(String.valueOf(optionChar), defaultValue);
    }

    default <T> T getParsedOptionValue(final Option option) throws ParseException {
        return getParsedOptionValue(option, () -> null);
    }

    @SuppressWarnings("unchecked")
    default <T> T getParsedOptionValue(final Option option, final Supplier<T> defaultValue) throws ParseException {
        final Result<Object, ParseException> result = parsedValue(option, defaultValue);
        if (result instanceof Err<Object, ParseException> err) {
            throw err.error();
        }
        return (T) ((Ok<Object, ParseException>) result).value();
    }

    default <T> T getParsedOptionValue(final Option option, final T defaultValue) throws ParseException {
        return getParsedOptionValue(option, () -> defaultValue);
    }

    default <T> T getParsedOptionValue(final OptionGroup optionGroup) throws ParseException {
        return getParsedOptionValue(optionGroup, () -> null);
    }

    default <T> T getParsedOptionValue(final OptionGroup optionGroup, final Supplier<T> defaultValue) throws ParseException {
        if (optionGroup == null || !optionGroup.isSelected()) {
            return defaultValue == null ? null : defaultValue.get();
        }
        return getParsedOptionValue(optionGroup.getSelected(), defaultValue);
    }

    default <T> T getParsedOptionValue(final OptionGroup optionGroup, final T defaultValue) throws ParseException {
        return getParsedOptionValue(optionGroup, () -> defaultValue);
    }

    default <T> T getParsedOptionValue(final String optionName) throws ParseException {
        return getParsedOptionValue(resolveOption(optionName));
    }

    default <T> T getParsedOptionValue(final String optionName, final Supplier<T> defaultValue) throws ParseException {
        return getParsedOptionValue(resolveOption(optionName), defaultValue);
    }

    default <T> T getParsedOptionValue(final String optionName, final T defaultValue) throws ParseException {
        return getParsedOptionValue(resolveOption(optionName), defaultValue);
    }

    default <T> T[] getParsedOptionValues(final char optionChar) throws ParseException {
        return getParsedOptionValues(String.valueOf(optionChar));
    }

    default <T> T[] getParsedOptionValues(final char optionChar, final Supplier<T[]> defaultValue) throws ParseException {
        return getParsedOptionValues(String.valueOf(optionChar), defaultValue);
    }

    default <T> T[] getParsedOptionValues(final char optionChar, final T[] defaultValue) throws ParseException {
        return getParsedOptionValues(String.valueOf(optionChar), defaultValue);
    }

    default <T> T[] getParsedOptionValues(final Option option) throws ParseException {
        return getParsedOptionValues(option, () -> null);
    }

    @SuppressWarnings("unchecked")
    default <T> T[] getParsedOptionValues(final Option option, final Supplier<T[]> defaultValue) throws ParseException {
        if (option == null) {
            return defaultValue == null ? null : defaultValue.get();
        }
        final Class<? extends T> clazz = (Class<? extends T>) option.getType();
        final String[] values = getOptionValues(option);
        if (values == null) {
            return defaultValue == null ? null : defaultValue.get();
        }
        final T[] result = (T[]) Array.newInstance(clazz, values.length);
        try {
            for (int i = 0; i < values.length; i++) {
                result[i] = clazz.cast(option.getConverter().apply(values[i]));
            }
            return result;
        } catch (final Exception t) {
            throw ParseException.wrap(t);
        }
    }

    default <T> T[] getParsedOptionValues(final Option option, final T[] defaultValue) throws ParseException {
        return getParsedOptionValues(option, () -> defaultValue);
    }

    default <T> T[] getParsedOptionValues(final OptionGroup optionGroup) throws ParseException {
        return getParsedOptionValues(optionGroup, () -> null);
    }

    default <T> T[] getParsedOptionValues(final OptionGroup optionGroup, final Supplier<T[]> defaultValue) throws ParseException {
        if (optionGroup == null || !optionGroup.isSelected()) {
            return defaultValue == null ? null : defaultValue.get();
        }
        return getParsedOptionValues(optionGroup.getSelected(), defaultValue);
    }

    default <T> T[] getParsedOptionValues(final OptionGroup optionGroup, final T[] defaultValue) throws ParseException {
        return getParsedOptionValues(optionGroup, () -> defaultValue);
    }

    default <T> T[] getParsedOptionValues(final String optionName) throws ParseException {
        return getParsedOptionValues(resolveOption(optionName));
    }

    default <T> T[] getParsedOptionValues(final String optionName, final Supplier<T[]> defaultValue) throws ParseException {
        return getParsedOptionValues(resolveOption(optionName), defaultValue);
    }

    default <T> T[] getParsedOptionValues(final String optionName, final T[] defaultValue) throws ParseException {
        return getParsedOptionValues(resolveOption(optionName), defaultValue);
    }
}
