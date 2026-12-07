package org.c3lang.intellij.psi;

public interface C3ImportPathMixin extends C3PsiElement, C3ModuleNamePsiElement
{
	boolean endsWith(C3Path path);
	boolean isPublicImport();
	/**
	 * {@code import foo @norecurse;}: only {@code foo} itself is imported,
	 * not its submodules (imports are recursive by default).
	 */
	boolean isNoRecurseImport();
	boolean hasValidImportAttributes();
}
