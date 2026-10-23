package com.github.difflib.unifieddiff;

import axl.lang.Result;
import com.github.difflib.Checked;
import com.github.difflib.patch.PatchFailedException;
import java.util.List;
import java.util.function.Predicate;

/** PORT: gives {@link UnifiedDiff#applyPatchTo} its {@code throws PatchFailedException}. */
public interface UnifiedDiffApi {
    Result<List<String>, PatchFailedException> tryApplyPatchTo(Predicate<String> findFile, List<String> originalLines);

    default List<String> applyPatchTo(Predicate<String> findFile, List<String> originalLines)
            throws PatchFailedException {
        return Checked.get(tryApplyPatchTo(findFile, originalLines));
    }
}
