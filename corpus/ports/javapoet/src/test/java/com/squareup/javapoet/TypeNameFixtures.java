/*
 * Copyright (C) 2015 Square, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.squareup.javapoet;

import java.lang.reflect.Method;

/**
 * The Java types that {@code TypeNameTest} reads through reflection and that Axolotl cannot write: arrays of
 * type variables and inner classes of generic classes. Moved here from TypeNameTest.
 */
public final class TypeNameFixtures {
  private TypeNameFixtures() {
  }

  public static <E extends Enum<E>> E generic(E[] values) {
    return values[0];
  }

  public static class TestGeneric<T> {
    public class Inner {}

    public class InnerGeneric<T2> {}

    public static class NestedNonGeneric {}
  }

  public static TestGeneric<String>.Inner testGenericStringInner() {
    return null;
  }

  public static TestGeneric<Integer>.Inner testGenericIntInner() {
    return null;
  }

  public static TestGeneric<Short>.InnerGeneric<Long> testGenericInnerLong() {
    return null;
  }

  public static TestGeneric<Short>.InnerGeneric<Integer> testGenericInnerInt() {
    return null;
  }

  public static TestGeneric.NestedNonGeneric testNestedNonGeneric() {
    return null;
  }

  /** The method of this class with the name {@code name}. */
  public static Method method(String name) {
    for (Method method : TypeNameFixtures.class.getDeclaredMethods()) {
      if (method.getName().equals(name)) {
        return method;
      }
    }
    throw new IllegalArgumentException("no method " + name);
  }
}
