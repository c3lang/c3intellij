package org.c3lang.intellij.psi.impl;

import com.intellij.lang.ASTNode;
import com.intellij.psi.PsiReference;
import org.c3lang.intellij.psi.C3PathAtIdent;
import org.c3lang.intellij.psi.reference.C3AtMacroReference;
import org.jetbrains.annotations.NotNull;

/**
 * References for {@code @macro} names in calls. A PsiReferenceContributor
 * was tried first, but the platform never invokes it for this element.
 */
public abstract class C3PathAtIdentMixinImpl extends C3PsiElementImpl implements C3PathAtIdent
{
	public C3PathAtIdentMixinImpl(@NotNull ASTNode node)
	{
		super(node);
	}

	@Override
	public @NotNull PsiReference getReference()
	{
		return new C3AtMacroReference(this);
	}
}
