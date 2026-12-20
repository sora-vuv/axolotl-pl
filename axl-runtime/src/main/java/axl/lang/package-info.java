/**
 * The runtime of Axolotl, which every library and program written in it depends on.
 *
 * <p>Java and Kotlin code that calls an Axolotl library meets {@link axl.lang.Result} with its two cases
 * {@link axl.lang.Ok} and {@link axl.lang.Err}. {@link axl.lang.Nulls} and {@link axl.lang.Attempts} are called by the
 * Java that the compiler writes and are not for direct use. The only dependency of this artifact is JSpecify, whose
 * annotations mark what may be null.
 */
package axl.lang;
