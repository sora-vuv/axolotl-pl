package com.github.difflib.patch;

import axl.lang.Result;
import com.github.difflib.Checked;
import java.util.ArrayList;
import java.util.List;

/**
 * PORT: the methods of {@link Patch} that declare {@link PatchFailedException}. Axolotl cannot declare
 * {@code throws}, so the Axolotl class implements the {@code try...} methods and this interface gives Java
 * callers the original signatures.
 */
public interface PatchApi<T> {
    Result<Void, PatchFailedException> tryApplyToExisting(List<T> target);

    Result<List<T>, PatchFailedException> tryApplyFuzzy(List<T> target, int maxFuzz);

    /** Apply this patch to the given target. */
    default List<T> applyTo(List<? extends T> target) throws PatchFailedException {
        List<T> result = new ArrayList<>(target);
        applyToExisting(result);
        return result;
    }

    /** Applies the patch to the supplied list. */
    default void applyToExisting(List<T> target) throws PatchFailedException {
        Checked.get(tryApplyToExisting(target));
    }

    /** Creates a new list, containing the result of the patch applied with fuzz. */
    default List<T> applyFuzzy(List<T> target, int maxFuzz) throws PatchFailedException {
        return Checked.get(tryApplyFuzzy(target, maxFuzz));
    }
}
