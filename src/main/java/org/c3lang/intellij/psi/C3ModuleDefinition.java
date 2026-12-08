package org.c3lang.intellij.psi;

import com.intellij.psi.PsiElement;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.List;
import java.util.Objects;

public interface C3ModuleDefinition extends C3ModuleNamePsiElement
{
	@NotNull List<ModuleName> getImports();
	@NotNull List<C3ImportDecl> getImportDeclarations();
	@NotNull List<C3ImportPath> getImportPaths();

	boolean containsImportOrSameModule(@NotNull C3FullyQualifiedNamePsiElement callable);

	/**
	 * Module-name variant of {@link #containsImportOrSameModule}: same
	 * module, imported modules and the module family, without touching the
	 * target's stubs or attributes. Used to filter index-wide fallbacks
	 * (e.g. struct fields matched by bare name) down to visible modules. A
	 * {@code null} module is treated as visible (nothing to judge by).
	 */
	default boolean containsImportOrSameModule(@Nullable ModuleName module)
	{
		if (module == null) return true;
		if (isSameModule(module)) return true;
		if (getVisibleModulePrefix(module) != null) return true;
		return isInModuleFamily(module);
	}

	/**
	 * Symbols from parent and sibling modules (e.g. {@code encoding::X}
	 * from {@code encoding::base32}) are visible through the qualified path
	 * without an import: C3 resolves them against the module hierarchy.
	 */
	default boolean isInModuleFamily(@Nullable ModuleName other)
	{
		ModuleName here = getModuleName();
		if (here == null || other == null) return false;
		String hereValue = here.getValue();
		String otherValue = other.getValue();
		int separator = hereValue.lastIndexOf("::");
		// Parent module: encoding::base32 sees encoding.
		if (separator >= 0 && otherValue.equals(hereValue.substring(0, separator))) return true;
		// Sibling modules share the parent: encoding::base32 sees encoding::base64.
		if (separator >= 0)
		{
			String hereParent = hereValue.substring(0, separator);
			int otherSeparator = otherValue.lastIndexOf("::");
			if (otherSeparator >= 0 && otherValue.substring(0, otherSeparator).equals(hereParent)) return true;
		}
		return false;
	}
	boolean contains(@NotNull C3PathIdent pathIdent);
	boolean contains(@NotNull C3Path path);
	@NotNull List<C3ImportPath> getImportOf(@NotNull C3PathIdent pathIdent);
	@NotNull List<C3ImportPath> getImportOf(@NotNull C3PathIdentExpr pathIdentExpr);
	@NotNull List<FullyQualifiedName> resolve(@NotNull C3PathIdentExpr pathIdent);
	@NotNull List<FullyQualifiedName> resolve(@NotNull C3Type type);
	@NotNull List<C3ImportPath> getImportPaths(@NotNull ModuleName moduleName);

	default boolean isSameModule(@Nullable ModuleName moduleName)
	{
		return Objects.equals(getModuleName(), moduleName);
	}

	default boolean isParentModule(@Nullable ModuleName moduleName)
	{
		ModuleName currentModule = getModuleName();
		return moduleName != null
			&& currentModule != null
			&& moduleName.covers(currentModule)
			&& !moduleName.equals(currentModule);
	}

	/**
	 * Whether {@code importPath} imports {@code moduleName}: the module
	 * itself and, unless the import is {@code @norecurse}, its submodules.
	 */
	static boolean importCovers(@NotNull C3ImportPath importPath, @Nullable ModuleName moduleName)
	{
		ModuleName imported = importPath.getModuleName();
		if (imported == null || moduleName == null) return false;
		return importPath.isNoRecurseImport() ? imported.equals(moduleName) : imported.covers(moduleName);
	}

	/**
	 * The parent module, which is imported implicitly (and recursively):
	 * inside {@code zz::sub::inner}, {@code zz::sub} and its submodules are
	 * visible as if imported. {@code null} for a top-level module.
	 */
	default @Nullable ModuleName getImplicitParentImport()
	{
		ModuleName here = getModuleName();
		if (here == null) return null;
		String value = here.getValue();
		int separator = value.lastIndexOf("::");
		return separator > 0 ? new ModuleName(value.substring(0, separator)) : null;
	}

	default @Nullable ModuleName getImportedModuleCovering(@Nullable ModuleName moduleName)
	{
		ModuleName best = null;
		ModuleName parent = getImplicitParentImport();
		if (parent != null && moduleName != null && parent.covers(moduleName)) best = parent;
		for (C3ImportPath importPath : getImportPaths())
		{
			ModuleName imported = importPath.getModuleName();
			if (importCovers(importPath, moduleName)
				&& (best == null || imported.getValue().length() > best.getValue().length()))
			{
				best = imported;
			}
		}
		return best;
	}

	default @Nullable ModuleName getPublicImportedModuleCovering(@Nullable ModuleName moduleName)
	{
		ModuleName best = null;
		for (C3ImportPath importPath : getImportPaths())
		{
			if (!importPath.isPublicImport()) continue;

			ModuleName imported = importPath.getModuleName();
			// c3c's module_inclusion_match works both ways: `import
			// std::gfx::egl @public` also exposes the private declarations of
			// the ancestor `std::gfx` (unless `@norecurse`).
			boolean ancestor = imported != null && moduleName != null
				&& !importPath.isNoRecurseImport() && moduleName.covers(imported);
			if ((importCovers(importPath, moduleName) || ancestor)
				&& (best == null || imported.getValue().length() > best.getValue().length()))
			{
				best = imported;
			}
		}
		return best;
	}

	default @Nullable ModuleName getVisibleModulePrefix(@Nullable ModuleName moduleName)
	{
		if (isSameModule(moduleName)) return moduleName;
		if (isParentModule(moduleName)) return moduleName;

		ModuleName autoImported = ModuleName.autoImportedPrefix(moduleName);
		if (autoImported != null) return autoImported;

		return getImportedModuleCovering(moduleName);
	}

	default boolean isVisible(@NotNull C3FullyQualifiedNamePsiElement element)
	{
		ModuleName moduleName = element.getModuleName();
		if (isSameModule(moduleName)) return true;

		// Stub-first `@private` check: reading attributes off index-backed
		// PSI would force AST loads during index reads
		// (UpToDateStubIndexMismatch).
		if (!org.c3lang.intellij.stubs.StubPrivacy.isPrivate(element))
		{
			return getVisibleModulePrefix(moduleName) != null;
		}

		return getPublicImportedModuleCovering(moduleName) != null;
	}
}
