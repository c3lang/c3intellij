package org.c3lang.intellij.psi;

import com.intellij.psi.util.PsiTreeUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class ModuleName
{
    private static final ModuleName CORE_MODULE = new ModuleName("std::core");

    private final String value;
    private final String suffix;

    public ModuleName(@NotNull String value)
    {
        this.value = value.replaceAll("\\s*::\\s*", "::").trim();
        int separator = this.value.lastIndexOf("::");
        this.suffix = separator >= 0 ? this.value.substring(separator + 2) : this.value;
    }

    @NotNull
    public String getValue()
    {
        return value;
    }

    @NotNull
    public String getSuffix()
    {
        return suffix;
    }

    public boolean covers(@Nullable ModuleName moduleName)
    {
        if (moduleName == null) return false;
        return moduleName.value.equals(value) || moduleName.value.startsWith(value + "::");
    }

    public @Nullable String relativePathTo(@Nullable ModuleName moduleName)
    {
        if (!covers(moduleName)) return null;
        if (moduleName.value.equals(value)) return "";
        return moduleName.value.substring((value + "::").length());
    }

    public static @Nullable ModuleName from(@NotNull C3PsiElement psi)
    {
        if (psi instanceof C3Module module)
        {
            C3ModulePath path = module.getModulePath();
            return path != null ? new ModuleName(path.getText()) : null;
        }
        C3ModuleSection moduleSection = psi instanceof C3ModuleSection
            ? (C3ModuleSection) psi
            : PsiTreeUtil.getParentOfType(psi, C3ModuleSection.class, false);
        if (moduleSection == null || moduleSection.getModule() == null) return null;
        C3ModulePath path = moduleSection.getModule().getModulePath();
        return path != null ? new ModuleName(path.getText()) : null;
    }

    public static @NotNull ModuleName deserialize(@NotNull String string)
    {
        return new ModuleName(string);
    }

    public static @Nullable ModuleName autoImportedPrefix(@Nullable ModuleName moduleName)
    {
        return CORE_MODULE.covers(moduleName) ? CORE_MODULE : null;
    }

    public static @NotNull List<ModuleName> getImportList(@NotNull C3PsiElement psi)
    {
        C3ModuleDefinition moduleSection;
        if (psi instanceof C3ModuleDefinition definition)
        {
            moduleSection = definition;
        }
        else
        {
            moduleSection = PsiTreeUtil.getParentOfType(psi, C3ModuleDefinition.class, false);
        }
        if (moduleSection == null) return List.of();

		List<ModuleName> imports = new ArrayList<>();
		for (C3ImportDecl importDecl : moduleSection.getImportDeclarations())
		{
			for (C3ImportPath importPath : importDecl.getImportPaths().getImportPathList())
			{
				ModuleName moduleName = importPath.getModuleName();
				if (moduleName != null) imports.add(moduleName);
			}
		}
		return imports;
	}

    @Override
    public boolean equals(Object o)
    {
        if (this == o) return true;
        if (!(o instanceof ModuleName that)) return false;
        return value.equals(that.value);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(value);
    }

    @Override
    public String toString()
    {
        return "ModuleName(value=" + value + ")";
    }

}
