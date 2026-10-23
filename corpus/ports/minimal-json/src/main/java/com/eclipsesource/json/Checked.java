package com.eclipsesource.json;

/**
 * Port support: Axolotl functions cannot declare or throw checked exceptions. {@code throw Checked.sneaky(e)}
 * rethrows {@code e} unchanged, so callers see the same IOException as with the original library, only without a
 * {@code throws} clause.
 */
public final class Checked {

  private Checked() {
  }

  public static RuntimeException sneaky(Throwable t) {
    throw Checked.<RuntimeException>doThrow(t);
  }

  @SuppressWarnings("unchecked")
  private static <E extends Throwable> E doThrow(Throwable t) throws E {
    throw (E)t;
  }
}
