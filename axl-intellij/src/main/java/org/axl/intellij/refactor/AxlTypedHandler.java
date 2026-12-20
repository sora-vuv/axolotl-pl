package org.axl.intellij.refactor;

import com.intellij.codeInsight.AutoPopupController;
import com.intellij.codeInsight.editorActions.TypedHandlerDelegate;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiFile;
import org.axl.intellij.psi.AxlFile;
import org.jetbrains.annotations.NotNull;

/** Shows the parameter info after `(` of a call, as in Java. */
public final class AxlTypedHandler extends TypedHandlerDelegate {

    @Override
    public @NotNull Result charTyped(char c, @NotNull Project project, @NotNull Editor editor, @NotNull PsiFile file) {
        if (c == '(' && file instanceof AxlFile) {
            AutoPopupController.getInstance(project).autoPopupParameterInfo(editor, null);
        }
        return Result.CONTINUE;
    }
}
