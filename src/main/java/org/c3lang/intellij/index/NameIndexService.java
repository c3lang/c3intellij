package org.c3lang.intellij.index;

import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.psi.stubs.StubIndex;
import org.c3lang.intellij.project.C3ProjectService;
import org.c3lang.intellij.psi.C3CallablePsiElement;
import org.c3lang.intellij.psi.C3BaseType;
import org.c3lang.intellij.psi.C3FuncDef;
import org.c3lang.intellij.psi.C3FullyQualifiedNamePsiElement;
import org.c3lang.intellij.psi.C3Path;
import org.c3lang.intellij.psi.C3PsiElement;
import org.c3lang.intellij.psi.ModuleName;
import org.jetbrains.annotations.NotNull;

import com.intellij.psi.util.CachedValueProvider;
import com.intellij.psi.util.CachedValuesManager;
import com.intellij.psi.util.PsiModificationTracker;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class NameIndexService
{
    public static final NameIndexService INSTANCE = new NameIndexService();

    private NameIndexService()
    {
    }

    /**
     * Name index keys grouped by their last segment (after the final
     * {@code ::} or {@code .}): {@code std::io::File.open} is under
     * {@code open}. Every lookup here matches on a whole last segment, so
     * this replaces a scan of all keys (thousands with the stdlib) per
     * resolve. Rebuilt when PSI changes.
     */
    private static @NotNull Map<String, List<String>> keysByLastSegment(@NotNull Project project)
    {
        return CachedValuesManager.getManager(project).getCachedValue(project, () ->
        {
            Map<String, List<String>> map = new HashMap<>();
            for (String key : StubIndex.getInstance().getAllKeys(NameIndex.KEY, project))
            {
                map.computeIfAbsent(lastSegment(key), k -> new ArrayList<>(1)).add(key);
            }
            return CachedValueProvider.Result.create(map, PsiModificationTracker.getInstance(project));
        });
    }

    static @NotNull String lastSegment(@NotNull String name)
    {
        int index = Math.max(name.lastIndexOf(':'), name.lastIndexOf('.'));
        return index >= 0 ? name.substring(index + 1).strip() : name.strip();
    }

    private static @NotNull List<String> candidateKeys(@NotNull String name, @NotNull Project project)
    {
        return keysByLastSegment(project).getOrDefault(lastSegment(name), List.of());
    }

    @NotNull
    public Collection<C3FullyQualifiedNamePsiElement> findByNameEndsWith(@NotNull String name, @NotNull Project project)
    {
        List<C3FullyQualifiedNamePsiElement> result = new ArrayList<>();
        if (DumbService.isDumb(project)) return result;
        for (String key : candidateKeys(name, project))
        {
            if (endsWithName(key, name))
            {
                for (C3PsiElement element : getElementsByName(key, project))
                {
                    if (element instanceof C3FullyQualifiedNamePsiElement named)
                    {
                        result.add(named);
                    }
                }
            }
        }
        return result;
    }

    /**
     * Whether {@code key} ends with the whole name {@code name}: equal, or
     * preceded by a {@code ::} or {@code .} separator. A plain suffix
     * match would let {@code AT} find {@code TypeKind.FLOAT}.
     */
    static boolean endsWithName(@NotNull String key, @NotNull String name)
    {
        if (name.isEmpty() || !key.endsWith(name)) return false;
        int start = key.length() - name.length();
        if (start == 0) return true;
        char before = key.charAt(start - 1);
        return before == ':' || before == '.';
    }

    @NotNull
    public Collection<C3CallablePsiElement> findMethodsForType(@NotNull org.c3lang.intellij.psi.FullyQualifiedName type, @org.jetbrains.annotations.Nullable String methodName, @NotNull Project project)
    {
        List<C3CallablePsiElement> result = new ArrayList<>();
        if (DumbService.isDumb(project)) return result;
        String suffix = methodName != null ? "." + methodName : null;
        String typeName = type.getName();
        int ltIndex = typeName.indexOf('<');
        if (ltIndex > 0)
        {
            typeName = typeName.substring(0, ltIndex).trim();
        }
        int parenIndex = typeName.indexOf('(');
        if (parenIndex > 0)
        {
            typeName = typeName.substring(0, parenIndex).trim();
        }

        for (String key : methodName != null
            ? candidateKeys(methodName, project)
            : StubIndex.getInstance().getAllKeys(NameIndex.KEY, project))
        {
            if (suffix != null && !key.endsWith(suffix) && (methodName == null || !key.endsWith("::" + methodName))) continue;
            for (C3PsiElement element : getElementsByName(key, project))
            {
                if (!(element instanceof C3CallablePsiElement callable)) continue;
                if (callable.getType() != null)
                {
                    String targetTypeName = callable.getType().getValue();
                    if ((targetTypeName.equals(typeName) || targetTypeName.equals(type.getFullName()))
                        && !ownsOtherTypeOfThatName(callable, type, typeName, project))
                    {
                        if (suffix == null || callable.getFqName().getName().endsWith(suffix))
                        {
                            result.add(callable);
                        }
                    }
                }
                else if (callable instanceof C3FuncDef funcDef
                    && InterfaceService.isInterfaceMethodOf(funcDef, type, typeName)
                    && (suffix == null || (funcDef.getNameIdent() != null && funcDef.getNameIdent().equals(methodName))))
                {
                    // Method declared in a matching interface, e.g. `fn String myname();`
                    // in `interface MyName` for a `MyName` receiver. Interface methods
                    // have no owner type, they are matched via the parent interface.
                    result.add(funcDef);
                }
            }
        }
        return result;
    }

    /**
     * A method `RipeMd.transform` in a module that declares its own `RipeMd`
     * extends that type, not a same-named `RipeMd` of another module: the
     * bare receiver name matches by text only. Applies when the wanted type
     * is known to be declared in its module.
     */
    private static boolean ownsOtherTypeOfThatName(
            @NotNull C3CallablePsiElement callable,
            @NotNull org.c3lang.intellij.psi.FullyQualifiedName type,
            @NotNull String typeName,
            @NotNull Project project)
    {
        try
        {
            ModuleName wanted = type.getModule();
            ModuleName own = callable.getFqName().getModule();
            if (wanted == null || own == null || wanted.equals(own)) return false;
            if (typeName.contains("::")) return false;
            return org.c3lang.intellij.types.TypeCanonicalizer.isDeclaredInItsModule(
                    new org.c3lang.intellij.psi.FullyQualifiedName(own, typeName), project)
                && org.c3lang.intellij.types.TypeCanonicalizer.isDeclaredInItsModule(type, project);
        }
        catch (Exception e)
        {
            return false;
        }
    }

    @NotNull
    public Collection<C3CallablePsiElement> findMethodsByName(@NotNull String name, @NotNull Project project)
    {
        List<C3CallablePsiElement> result = new ArrayList<>();
        for (C3FullyQualifiedNamePsiElement element : findByNameEndsWith(name, project))
        {
            if (element instanceof C3CallablePsiElement callable
                && callable.getType() != null
                && callable.getFqName().getName().endsWith("." + name))
            {
                result.add(callable);
            }
        }
        return result;
    }

    @NotNull
    public Collection<C3FullyQualifiedNamePsiElement> findType(@NotNull C3BaseType type, @NotNull Project project)
    {
        String nameIdent = type.getNameIdent();
        if (nameIdent == null) return Collections.emptyList();

        C3Path path = type.getPath();
        String target = path != null
            ? new ModuleName(path.getText()).getValue() + nameIdent
            : nameIdent;

        List<C3FullyQualifiedNamePsiElement> result = new ArrayList<>();
        if (DumbService.isDumb(project)) return result;
        for (String key : candidateKeys(nameIdent, project))
        {
            String normalizedKey = new ModuleName(key).getValue();
            if (normalizedKey.equals(target) || normalizedKey.endsWith("::" + target))
            {
                for (C3PsiElement element : getElementsByName(key, project))
                {
                    if (element instanceof C3FullyQualifiedNamePsiElement named)
                    {
                        result.add(named);
                    }
                }
            }
        }
        return result;
    }

    @NotNull
    private Collection<C3PsiElement> getElementsByName(@NotNull String string, @NotNull Project project)
    {
        if (DumbService.isDumb(project)) return Collections.emptyList();
        try
        {
            return StubIndex.getElements(
                NameIndex.KEY,
                string,
                project,
                C3ProjectService.getInstance(project).getSearchScope(),
                C3PsiElement.class
            );
        }
        catch (Exception ignored)
        {
            // Stale index entry for a file without a stub tree: degrade to
            // empty instead of breaking highlighting/resolution.
            return Collections.emptyList();
        }
    }
}
