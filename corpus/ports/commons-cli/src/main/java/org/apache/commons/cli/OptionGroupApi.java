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

import axl.lang.Err;
import axl.lang.Result;

/**
 * Port support: the part of the {@link OptionGroup} API that Axolotl cannot declare (a method that throws a checked
 * exception). The Axolotl class OptionGroup implements {@link #select(Option)}.
 */
public interface OptionGroupApi {

    /** Implemented by OptionGroup: selects the option or returns the error setSelected throws. */
    Result<Void, AlreadySelectedException> select(Option option);

    /**
     * Sets the selected option of this group to {@code name}.
     *
     * @param option the option that is selected
     * @throws AlreadySelectedException if an option from this group has already been selected.
     */
    default void setSelected(final Option option) throws AlreadySelectedException {
        if (select(option) instanceof Err<Void, AlreadySelectedException> err) {
            throw err.error();
        }
    }
}
