package org.c3lang.intellij.index;

import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.psi.stubs.StubIndex;
import com.intellij.util.indexing.FileBasedIndex;
import org.c3lang.intellij.project.C3ProjectService;
import org.c3lang.intellij.psi.C3ModuleDefinition;
import org.c3lang.intellij.psi.FullyQualifiedName;
import org.c3lang.intellij.psi.ModuleName;
import org.c3lang.intellij.types.TypeCanonicalizer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Types of top-level globals declared in other files (see {@link C3GlobalIndex}). */
public final class GlobalService
{
	private GlobalService() {}

	/**
	 * The base type of the global {@code name} visible from {@code context}:
	 * one in the same module first, otherwise one in a visible module.
	 * {@code null} when unknown or ambiguous.
	 */
	public static @Nullable FullyQualifiedName typeOf(
			@NotNull String name,
			@NotNull C3ModuleDefinition context,
			@NotNull Project project)
	{
		if (DumbService.isDumb(project)) return null;
		List<String> values;
		try
		{
			values = FileBasedIndex.getInstance().getValues(
				C3GlobalIndex.KEY, name, C3ProjectService.getInstance(project).getSearchScope());
		}
		catch (Exception e)
		{
			return null;
		}
		C3GlobalIndex.GlobalEntry sameModule = null;
		C3GlobalIndex.GlobalEntry visible = null;
		int visibleCount = 0;
		for (String value : values)
		{
			C3GlobalIndex.GlobalEntry entry = C3GlobalIndex.GlobalEntry.decode(value);
			ModuleName module = entry.module().isEmpty() ? null : new ModuleName(entry.module());
			if (module != null && context.isSameModule(module))
			{
				sameModule = entry;
				break;
			}
			if (context.containsImportOrSameModule(module))
			{
				visible = entry;
				visibleCount++;
			}
		}
		C3GlobalIndex.GlobalEntry chosen = sameModule != null ? sameModule : visibleCount == 1 ? visible : null;
		return chosen != null ? resolveType(chosen, project) : null;
	}

	private static @Nullable FullyQualifiedName resolveType(
			@NotNull C3GlobalIndex.GlobalEntry entry,
			@NotNull Project project)
	{
		String base = entry.baseType();
		int generic = base.indexOf('{');
		if (generic > 0) base = base.substring(0, generic);
		if (base.isEmpty() || !Character.isUpperCase(base.charAt(base.lastIndexOf(':') + 1))) return null;
		if (base.contains("::")) return FullyQualifiedName.parse(base);
		ModuleName declaring = entry.module().isEmpty() ? null : new ModuleName(entry.module());
		FullyQualifiedName own = new FullyQualifiedName(declaring, base);
		if (declaring == null || TypeCanonicalizer.isDeclaredInItsModule(own, project)) return own;
		// Declared in a module the global's file imports (imports are recursive).
		FullyQualifiedName found = null;
		try
		{
			for (String key : StubIndex.getInstance().getAllKeys(TypeIndex.KEY, project))
			{
				if (!key.endsWith("::" + base)) continue;
				ModuleName module = new ModuleName(key.substring(0, key.length() - base.length() - 2));
				boolean covered = declaring.covers(module) || ModuleName.autoImportedPrefix(module) != null;
				for (String imported : entry.imports())
				{
					if (new ModuleName(imported).covers(module)) covered = true;
				}
				if (!covered) continue;
				FullyQualifiedName candidate = new FullyQualifiedName(module, base);
				if (!TypeCanonicalizer.isDeclaredInItsModule(candidate, project)) continue;
				if (found != null && !found.equals(candidate)) return null;
				found = candidate;
			}
		}
		catch (Exception ignored)
		{
		}
		return found != null ? found : own;
	}
}
