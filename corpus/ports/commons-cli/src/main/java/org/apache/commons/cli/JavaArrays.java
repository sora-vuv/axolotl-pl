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

import java.util.List;

/**
 * Port support: what the Axolotl sources cannot write themselves (arrays, unchecked casts, rethrowing checked
 * exceptions). Not part of the original library.
 */
final class JavaArrays {

    static final String[] EMPTY_STRING_ARRAY = {};

    static final Option[] EMPTY_OPTION_ARRAY = {};

    static boolean isEmpty(final Object[] array) {
        return array == null || array.length == 0;
    }

    static String[] toArray(final List<String> list) {
        return list.toArray(EMPTY_STRING_ARRAY);
    }

    /** An unchecked cast, which Axolotl cannot write. */
    @SuppressWarnings("unchecked")
    static <T> T cast(final Object value) {
        return (T) value;
    }

    /** Throws a checked exception from code that cannot declare it (Axolotl functions have no throws clause). */
    @SuppressWarnings("unchecked")
    static <E extends Throwable> RuntimeException sneakyThrow(final Throwable e) throws E {
        throw (E) e;
    }

    private JavaArrays() {
    }
}
