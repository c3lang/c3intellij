package org.c3lang.intellij.intention;

import com.intellij.codeInspection.LocalQuickFixAndIntentionActionOnPsiElement;
import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.util.PsiTreeUtil;
import org.c3lang.intellij.completion.PsiElementUtils;
import org.c3lang.intellij.completion.TypeCompletionContributor;
import org.c3lang.intellij.psi.C3DefaultModuleSection;
import org.c3lang.intellij.psi.C3FullyQualifiedNamePsiElement;
import org.c3lang.intellij.psi.C3ImportDecl;
import org.c3lang.intellij.psi.C3ModuleDefinition;
import org.c3lang.intellij.psi.C3ModuleSection;
import org.c3lang.intellij.psi.C3Path;
import org.c3lang.intellij.psi.ModuleName;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class AddImportQuickFix extends LocalQuickFixAndIntentionActionOnPsiElement
{
    public static final Key<ModuleName> KEY = Key.create("AddImportQuickFix");

    private final ModuleName importIntention;

    public AddImportQuickFix(@NotNull PsiElement target, @NotNull ModuleName importIntention)
    {
        super(target);
        this.importIntention = importIntention;
    }

    @Override
    public @NotNull String getFamilyName()
    {
        return "Add import " + importIntention.getValue();
    }

    @Override
    public @NotNull String getText()
    {
        return "Add import " + importIntention.getValue();
    }

    @Override
    public @NotNull IntentionPreviewInfo generatePreview(
            @NotNull Project project,
            @NotNull Editor editor,
            @NotNull PsiFile file)
    {
        // invoke() performs multi-step PSI surgery inside a write action, which is
        // forbidden on the background read-action thread used for intention previews.
        return IntentionPreviewInfo.EMPTY;
    }

    @Override
    public void invoke(
            @NotNull Project project,
            @NotNull PsiFile file,
            @Nullable Editor editor,
            @NotNull PsiElement startElement,
            @NotNull PsiElement endElement)
    {
        WriteCommandAction.runWriteCommandAction(project, () -> {
            C3Path path = startElement instanceof C3Path c3Path
                ? c3Path
                : PsiTreeUtil.findChildOfType(startElement, C3Path.class);
            if (path == null)
            {
                return;
            }
            C3ModuleDefinition moduleSection = java.util.Objects.requireNonNull(
                PsiTreeUtil.getParentOfType(path, C3ModuleDefinition.class)
            );

            path.putUserData(KEY, importIntention);

            Document document = editor != null
                ? editor.getDocument()
                : PsiDocumentManager.getInstance(project).getDocument(file);
            if (document == null)
            {
                return;
            }

            ImportAction importAction = addImportAsText(importIntention, moduleSection);
            if (importAction != null)
            {
                // Check the module the path names, not importAction's module: for an
                // already-visible prefix that is the prefix, but shorten() keeps the
                // path's own last segment.
                if (!hasAmbiguousShortQualifier(moduleSection, importIntention, project)) path.shorten();
                importAction.write(document);
                PsiDocumentManager.getInstance(project).commitDocument(document);
            }
        });
    }

    /**
     * Shortening {@code second::sub::Foo} to {@code sub::Foo} is ambiguous
     * when {@code sub} already names another module visible here: an
     * import, a submodule an import covers, or the current module. Uses the
     * same resolution as qualified completion, so the two always agree.
     */
    private static boolean hasAmbiguousShortQualifier(
            @NotNull C3ModuleDefinition moduleSection,
            @NotNull ModuleName moduleName,
            @NotNull Project project)
    {
        return TypeCompletionContributor.resolveQualifierModules(moduleName.getSuffix(), moduleSection, project)
            .stream()
            .anyMatch(visible -> !visible.equals(moduleName.getValue()));
    }

    public static @Nullable ModuleName addImport(
            @NotNull C3FullyQualifiedNamePsiElement element,
            @NotNull C3ModuleDefinition moduleSection,
            @NotNull Project project)
    {
        ModuleName moduleName = element.getModuleName();
        if (moduleName == null) return null;

        ModuleName visibleModulePrefix = moduleSection.getVisibleModulePrefix(moduleName);
        if (visibleModulePrefix != null)
        {
            return visibleModulePrefix;
        }

        List<C3ImportDecl> imports = moduleSection.getImportDeclarations();
        if (!imports.isEmpty())
        {
            PsiElement importDeclarationElement = moduleSection.addAfter(
                PsiElementUtils.createImportTopLevel(project, moduleName.getValue()),
                imports.get(imports.size() - 1).getParent()
            );
            moduleSection.addBefore(PsiElementUtils.createNewLine(project), importDeclarationElement);
        }
        else if (moduleSection instanceof C3ModuleSection module)
        {
            PsiElement importDeclarationElement = moduleSection.addAfter(
                PsiElementUtils.createImportTopLevel(project, moduleName.getValue()),
                module.getModule()
            );
            moduleSection.addBefore(PsiElementUtils.createNewLine(project), importDeclarationElement);
        }
        else if (moduleSection instanceof C3DefaultModuleSection)
        {
            PsiElement importDeclarationElement = moduleSection.addBefore(
                PsiElementUtils.createImportTopLevel(project, moduleName.getValue()),
                moduleSection.getFirstChild()
            );
            moduleSection.addAfter(PsiElementUtils.createNewLine(project), importDeclarationElement);
        }

        return moduleName;
    }

    public static @Nullable ImportAction addImportAsText(
            @NotNull C3FullyQualifiedNamePsiElement element,
            @NotNull C3ModuleDefinition moduleSection)
    {
        ModuleName moduleName = element.getModuleName();
        if (moduleName == null) return null;

        return addImportAsText(moduleName, moduleSection);
    }

    public static @NotNull ImportAction addImportAsText(
            @NotNull ModuleName moduleName,
            @NotNull C3ModuleDefinition moduleSection)
    {
        ModuleName visibleModulePrefix = moduleSection.getVisibleModulePrefix(moduleName);
        if (visibleModulePrefix != null)
        {
            return new ImportAction.Imported(visibleModulePrefix);
        }

        List<C3ImportDecl> imports = moduleSection.getImportDeclarations();
        if (!imports.isEmpty())
        {
            C3ImportDecl lastImport = imports.get(imports.size() - 1);
            return new ImportAction.AppendToImport(
                lastImport.getImportPaths().getTextRange().getEndOffset(),
                moduleName
            );
        }

        int startOffset;
        if (moduleSection instanceof C3ModuleSection module)
        {
            startOffset = module.getModule().getTextRange().getEndOffset();
        }
        else
        {
            startOffset = moduleSection.getFirstChild().getTextRange().getStartOffset();
        }

        return new ImportAction.InsertImport(startOffset, moduleName);
    }

    public static void writeImport(@NotNull Document document, int offset, @NotNull ModuleName moduleName)
    {
        document.insertString(offset, "\nimport " + moduleName.getValue() + ";\n");
    }

    public sealed interface ImportAction permits ImportAction.InsertImport, ImportAction.AppendToImport, ImportAction.Imported
    {
        @NotNull
        ModuleName getModuleName();

        default void write(@NotNull Document document)
        {
        }

        final class InsertImport implements ImportAction
        {
            private final int offset;
            private final ModuleName moduleName;

            public InsertImport(int offset, @NotNull ModuleName moduleName)
            {
                this.offset = offset;
                this.moduleName = moduleName;
            }

            public int getOffset()
            {
                return offset;
            }

            @Override
            public @NotNull ModuleName getModuleName()
            {
                return moduleName;
            }

            @Override
            public void write(@NotNull Document document)
            {
                document.insertString(offset, "\nimport " + moduleName.getValue() + ";\n");
            }
        }

        final class AppendToImport implements ImportAction
        {
            private final int offset;
            private final ModuleName moduleName;

            public AppendToImport(int offset, @NotNull ModuleName moduleName)
            {
                this.offset = offset;
                this.moduleName = moduleName;
            }

            public int getOffset()
            {
                return offset;
            }

            @Override
            public @NotNull ModuleName getModuleName()
            {
                return moduleName;
            }

            @Override
            public void write(@NotNull Document document)
            {
                document.insertString(offset, ", " + moduleName.getValue());
            }
        }

        final class Imported implements ImportAction
        {
            private final ModuleName moduleName;

            public Imported(@NotNull ModuleName moduleName)
            {
                this.moduleName = moduleName;
            }

            @Override
            public @NotNull ModuleName getModuleName()
            {
                return moduleName;
            }
        }
    }
}
