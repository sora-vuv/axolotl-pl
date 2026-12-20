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

import java.util.Arrays;
import java.util.List;
import java.util.Properties;

import axl.lang.Err;
import axl.lang.Ok;
import axl.lang.Result;

/**
 * Port support: the part of the {@link DefaultParser} API that Axolotl cannot declare: parse methods that take arrays
 * (one with varargs) and throw the checked {@link ParseException}. The Axolotl class DefaultParser implements
 * {@link #parseList(Options, Properties, DefaultParser.NonOptionAction, List)}.
 */
public interface DefaultParserApi extends CommandLineParser {

    /** Implemented by DefaultParser. */
    Result<CommandLine, ParseException> parseList(Options options, Properties properties, DefaultParser.NonOptionAction nonOptionAction,
            List<String> arguments);

    /**
     * Parses the arguments according to the specified options and properties.
     *
     * @param options         the specified Options
     * @param properties      command line option name-value pairs
     * @param nonOptionAction see {@link DefaultParser.NonOptionAction}.
     * @param arguments       the command line arguments
     * @return the list of atomic option and value tokens
     * @throws ParseException if there are any problems encountered while parsing the command line tokens.
     */
    default CommandLine parse(final Options options, final Properties properties, final DefaultParser.NonOptionAction nonOptionAction,
            final String... arguments) throws ParseException {
        final Result<CommandLine, ParseException> result = parseList(options, properties, nonOptionAction,
                arguments == null ? null : Arrays.asList(arguments));
        if (result instanceof Err<CommandLine, ParseException> err) {
            throw err.error();
        }
        return ((Ok<CommandLine, ParseException>) result).value();
    }

    @Override
    default CommandLine parse(final Options options, final String[] arguments) throws ParseException {
        return parse(options, arguments, (Properties) null);
    }

    @Override
    default CommandLine parse(final Options options, final String[] arguments, final boolean stopAtNonOption) throws ParseException {
        return parse(options, arguments, null, stopAtNonOption);
    }

    default CommandLine parse(final Options options, final String[] arguments, final Properties properties) throws ParseException {
        return parse(options, arguments, properties, false);
    }

    default CommandLine parse(final Options options, final String[] arguments, final Properties properties, final boolean stopAtNonOption)
            throws ParseException {
        return parse(options, properties, stopAtNonOption ? DefaultParser.NonOptionAction.STOP : DefaultParser.NonOptionAction.THROW, arguments);
    }
}
