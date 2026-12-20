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
 * Port support: the part of the {@link Option} API that Axolotl cannot declare (a String[] result).
 * The Axolotl class Option implements this interface and inherits the default method.
 */
public interface OptionArrays {

    /** Implemented by Option. */
    boolean isValuesEmpty();

    /** Implemented by Option. */
    List<String> getValuesList();

    /**
     * Gets the values of this Option as a String array or null if there are no values.
     *
     * @return the values of this Option as a String array or null if there are no values.
     */
    default String[] getValues() {
        return isValuesEmpty() ? null : JavaArrays.toArray(getValuesList());
    }
}
