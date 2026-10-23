package org.axl.intellij.refactor;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.psi.PsiDirectory;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiReference;
import com.intellij.psi.search.searches.ReferencesSearch;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.refactoring.listeners.RefactoringElementListener;
import com.intellij.refactoring.rename.RenamePsiElementProcessor;
import com.intellij.refactoring.rename.RenameUtil;
import com.intellij.refactoring.util.CommonRefactoringUtil;
import com.intellij.usageView.UsageInfo;
import com.intellij.util.IncorrectOperationException;
import com.intellij.util.containers.MultiMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.parse.AxolotlLexer;
import org.axl.intellij.lexer.AxlTokenTypes;
import org.axl.intellij.psi.AxlFile;
import org.axl.intellij.psi.AxlFunction;
import org.axl.intellij.psi.AxlNamedElement;
import org.axl.intellij.psi.AxlReferenceExpression;
import org.axl.intellij.psi.AxlResolver;
import org.axl.intellij.psi.AxlTypeDeclaration;
import org.axl.intellij.psi.AxlVariable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Rename with the language server's rules: the members of the same name in the .axl types connected through supertypes
 * are renamed together, a type named like its file renames the file, a field of a data class its withers, and a
 * parameter the labels that name it. A member that overrides a Java method is not renamed, and a new name that is
 * already taken where the name is used is a conflict. Java code that uses the name is renamed with it, through the light
 * classes, so unlike the language server the plugin does not refuse those names.
 */
public final class AxlRenameProcessor extends RenamePsiElementProcessor {

    @Override
    public boolean canProcessElement(@NotNull PsiElement element) {
        return element instanceof AxlNamedElement;
    }

    @Override
    public @Nullable PsiElement substituteElementToRename(@NotNull PsiElement element, @Nullable Editor editor) {
        String overridden = element instanceof AxlNamedElement named ? overrides(named) : null;
        if (overridden != null) {
            CommonRefactoringUtil.showErrorHint(element.getProject(), editor, "Cannot rename: " + overridden, "Rename", null);
            return null;
        }
        return element;
    }

    @Override
    public void prepareRenaming(@NotNull PsiElement element, @NotNull String newName, @NotNull Map<PsiElement, String> allRenames) {
        if (!(element instanceof AxlNamedElement named)) {
            return;
        }
        for (AxlNamedElement related : AxlMembers.related(named)) {
            allRenames.put(related, newName);
        }
        PsiFile file = fileOf(named);
        if (file != null) {
            allRenames.put(file, newName + ".axl");
        }
    }

    /** The withers of a renamed data class field follow its name: `withRoom` becomes `withPlace`, in .axl and Java code. */
    @Override
    public void renameElement(@NotNull PsiElement element, @NotNull String newName, UsageInfo @NotNull [] usages,
                              @Nullable RefactoringElementListener listener) throws IncorrectOperationException {
        String wither = element instanceof AxlVariable field && field.getParent() instanceof AxlTypeDeclaration owner && owner.isDataClass()
                && field.getName() != null ? Decl.witherName(field.getName()) : null;
        List<UsageInfo> others = new ArrayList<>();
        for (UsageInfo usage : usages) {
            PsiReference reference = usage.getReference();
            if (wither != null && reference != null
                    && wither.equals(reference.getRangeInElement().substring(reference.getElement().getText()).replace("`", ""))) {
                reference.handleElementRename(Decl.witherName(newName));
            } else {
                others.add(usage);
            }
        }
        RenameUtil.doRenameGenericNamedElement(element, newName, others.toArray(UsageInfo.EMPTY_ARRAY), listener);
    }

    @Override
    public void findExistingNameConflicts(@NotNull PsiElement element, @NotNull String newName, @NotNull MultiMap<PsiElement, String> conflicts) {
        if (!(element instanceof AxlNamedElement named) || newName.equals(named.getName())) {
            return;
        }
        String overridden = overrides(named);
        if (overridden != null) {
            conflicts.putValue(element, overridden);
        }
        List<AxlNamedElement> related = AxlMembers.related(named);
        if (AxlMembers.isMember(named)) {
            for (AxlNamedElement member : related) {
                AxlTypeDeclaration type = (AxlTypeDeclaration) member.getParent();
                if (AxlMembers.memberNamed(type, newName) != null) {
                    conflicts.putValue(member, "`" + type.getName() + "` has a member named `" + newName + "` already");
                }
                String java = AxlMembers.javaDeclaring(type, newName);
                if (java != null) {
                    conflicts.putValue(member, "`" + newName + "` is a member of `" + java + "`, which `" + type.getName() + "` would then override");
                }
            }
        } else if (named instanceof AxlVariable variable && !variable.isTopLevel()) {
            localClash(variable, newName, conflicts);
        }
        AxlFile file = named instanceof AxlTypeDeclaration && named.getParent() instanceof AxlFile f ? f : null;
        PsiDirectory directory = file == null ? null : file.getContainingDirectory();
        if (directory != null && directory.findFile(newName + ".axl") != null) {
            String pkg = file.packageName();
            conflicts.putValue(element, "the package " + (pkg.isEmpty() ? "" : "`" + pkg + "` ") + "has a file " + newName
                    + ".axl, whose class is named `" + newName + "`");
        }
        for (AxlNamedElement declaration : related) {
            for (PsiReference reference : ReferencesSearch.search(declaration, declaration.getUseScope()).findAll()) {
                if (reference.getElement() instanceof AxlReferenceExpression use && use.qualifier() == null
                        && AxlResolver.visibleDeclarations(use).stream().anyMatch(d -> d instanceof AxlNamedElement other
                        && newName.equals(other.getName()) && !related.contains(other))) {
                    conflicts.putValue(use, taken(newName, use));
                }
            }
        }
    }

    /** Why renaming a member would stop it overriding a Java method; null when no member of its hierarchy overrides one. */
    private static @Nullable String overrides(AxlNamedElement element) {
        if (!AxlMembers.isMember(element)) {
            return null;
        }
        for (AxlNamedElement member : AxlMembers.related(element)) {
            String java = AxlMembers.overriddenJava(member);
            if (java != null) {
                return "`" + member.getName() + "` of `" + ((AxlTypeDeclaration) member.getParent()).getName() + "` overrides the member of `"
                        + java + "`, which renaming it would stop overriding";
            }
        }
        return null;
    }

    /** A local or parameter: a name of the new name anywhere in the function around it, also after the uses. */
    private static void localClash(AxlVariable variable, String newName, MultiMap<PsiElement, String> conflicts) {
        PsiElement function = PsiTreeUtil.getParentOfType(variable, AxlFunction.class);
        if (function == null) {
            return;
        }
        for (PsiElement leaf = PsiTreeUtil.firstChild(function); leaf != null && function.getTextRange().contains(leaf.getTextRange());
                leaf = PsiTreeUtil.nextLeaf(leaf)) {
            PsiElement previous = PsiTreeUtil.prevCodeLeaf(leaf);
            boolean member = previous != null && (previous.getNode().getElementType() == AxlTokenTypes.of(AxolotlLexer.DOT)
                    || previous.getNode().getElementType() == AxlTokenTypes.of(AxolotlLexer.SAFE_DOT));
            if (leaf.getNode().getElementType() == AxlTokenTypes.IDENTIFIER && leaf.getText().replace("`", "").equals(newName) && !member) {
                conflicts.putValue(leaf, taken(newName, leaf));
                return;
            }
        }
    }

    private static String taken(String name, PsiElement at) {
        Document document = PsiDocumentManager.getInstance(at.getProject()).getDocument(at.getContainingFile());
        int line = document == null ? 0 : document.getLineNumber(at.getTextOffset()) + 1;
        return "`" + name + "` is used already where the name is, at " + at.getContainingFile().getName() + ":" + line;
    }

    /** The file of a type named like it, which is the class of the file. */
    private static @Nullable PsiFile fileOf(AxlNamedElement element) {
        return element instanceof AxlTypeDeclaration && element.getParent() instanceof AxlFile file
                && file.className().equals(element.getName()) ? file : null;
    }
}
