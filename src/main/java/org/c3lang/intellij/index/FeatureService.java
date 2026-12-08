package org.c3lang.intellij.index;

import com.intellij.lang.ASTNode;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiManager;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.util.indexing.FileBasedIndex;
import org.c3lang.intellij.project.C3ProjectService;
import org.c3lang.intellij.psi.C3CtFeatdefDecl;
import org.c3lang.intellij.psi.C3Types;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Features for {@code $feat(...)} and {@code @feat(...)}: the compiler's
 * built-in ones plus those declared with {@code $featdef} anywhere in the
 * project or the standard library.
 */
public final class FeatureService
{
	/** The compiler's built-in features (c3c {@code builtin_feats}). */
	public static final Set<String> BUILTIN = Set.of(
		"AARCH64", "ANDROID", "ARCH_128_BIT", "ARCH_16_BIT", "ARCH_32_BIT", "ARCH_64_BIT", "ARCH_8_BIT",
		"ARM", "ARMB", "ASAN", "BACKTRACE", "BENCHMARKING", "BIG_ENDIAN", "BSD", "CUSTOM_LIBC", "DARWIN",
		"DEBUG_SYMBOLS", "EMSCRIPTEN", "FREEBSD", "FREESTANDING", "FREESTANDING_ELF", "FREESTANDING_MACHO",
		"FREESTANDING_PE32", "FREESTANDING_WASM", "IOS", "LIBC", "LINUX", "LITTLE_ENDIAN", "MACOS", "MSAN",
		"NATIVE_F16", "NATIVE_I128", "NETBSD", "NO_LIBC", "OPENBSD", "POSIX", "PRINT_PANIC", "RISCV32",
		"RISCV64", "SAFE_MODE", "TESTING", "TSAN", "TVOS", "WASI", "WASM", "WASM32", "WASM64", "WATCHOS",
		"WIN32", "X86", "X86_64", "XTENSA");

	private FeatureService() {}

	public static boolean isBuiltin(@NotNull String name)
	{
		return BUILTIN.contains(name);
	}

	public static @Nullable PsiElement nameElement(@NotNull C3CtFeatdefDecl decl)
	{
		ASTNode node = decl.getNode().findChildByType(C3Types.CONST_IDENT);
		return node != null ? node.getPsi() : null;
	}

	public static @Nullable String nameOf(@NotNull C3CtFeatdefDecl decl)
	{
		PsiElement name = nameElement(decl);
		return name != null ? name.getText() : null;
	}

	private static @NotNull GlobalSearchScope scope(@NotNull Project project)
	{
		return C3ProjectService.getInstance(project).getSearchScope();
	}

	/** Every feature declared with {@code $featdef}, sorted. */
	public static @NotNull Set<String> declaredFeatures(@NotNull Project project)
	{
		Set<String> result = new TreeSet<>();
		if (DumbService.isDumb(project)) return result;
		FileBasedIndex index = FileBasedIndex.getInstance();
		GlobalSearchScope scope = scope(project);
		for (String key : index.getAllKeys(C3FeatureIndex.KEY, project))
		{
			if (!index.getContainingFiles(C3FeatureIndex.KEY, key, scope).isEmpty()) result.add(key);
		}
		return result;
	}

	/** Built-in and declared features, sorted. */
	public static @NotNull Set<String> allFeatures(@NotNull Project project)
	{
		Set<String> result = new TreeSet<>(BUILTIN);
		result.addAll(declaredFeatures(project));
		return result;
	}

	public static boolean isDeclared(@NotNull String name, @NotNull Project project)
	{
		if (DumbService.isDumb(project)) return true;
		return !FileBasedIndex.getInstance().getContainingFiles(C3FeatureIndex.KEY, name, scope(project)).isEmpty();
	}

	/** The {@code $featdef} declarations of {@code name}, in file path then offset order. */
	public static @NotNull List<C3CtFeatdefDecl> findDeclarations(@NotNull String name, @NotNull Project project)
	{
		List<C3CtFeatdefDecl> result = new ArrayList<>();
		if (DumbService.isDumb(project)) return result;
		Collection<VirtualFile> files =
			FileBasedIndex.getInstance().getContainingFiles(C3FeatureIndex.KEY, name, scope(project));
		PsiManager manager = PsiManager.getInstance(project);
		for (VirtualFile file : files)
		{
			PsiFile psiFile = manager.findFile(file);
			if (psiFile == null) continue;
			for (C3CtFeatdefDecl decl : PsiTreeUtil.findChildrenOfType(psiFile, C3CtFeatdefDecl.class))
			{
				if (name.equals(nameOf(decl))) result.add(decl);
			}
		}
		result.sort(Comparator
			.comparing((C3CtFeatdefDecl decl) -> decl.getContainingFile().getVirtualFile() != null
				? decl.getContainingFile().getVirtualFile().getPath() : "")
			.thenComparingInt(PsiElement::getTextOffset));
		return result;
	}
}
