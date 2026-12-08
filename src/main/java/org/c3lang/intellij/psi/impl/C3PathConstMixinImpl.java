package org.c3lang.intellij.psi.impl;

import com.intellij.lang.ASTNode;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiReference;
import com.intellij.psi.impl.source.tree.LeafPsiElement;
import org.c3lang.intellij.index.NameIndexService;
import org.c3lang.intellij.psi.*;
import org.c3lang.intellij.psi.reference.C3ReferenceBase;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

public abstract class C3PathConstMixinImpl extends C3PsiNamedElementImpl implements C3PathConst
{
	public C3PathConstMixinImpl(@NotNull ASTNode node)
	{
		super(node);
	}

	@Override
	public @Nullable String getName()
	{
		return getNameIdent();
	}

	@Override
	public @Nullable PsiElement setName(@NotNull String name)
	{
		LeafPsiElement ident = getNameIdentElement();
		if (ident != null) ident.replaceWithText(name);
		return this;
	}

	@Override
	public @Nullable PsiElement getNameIdentifier()
	{
		return getNameIdentElement();
	}

	@Override
	public int getTextOffset()
	{
		LeafPsiElement ident = getNameIdentElement();
		return ident != null ? ident.getTextOffset() : super.getTextOffset();
	}

	@Override
	public @Nullable String getNameIdent()
	{
		LeafPsiElement ident = getNameIdentElement();
		return ident != null ? ident.getText() : null;
	}

	@Override
	public @Nullable LeafPsiElement getNameIdentElement()
	{
		PsiElement first = getFirstChild();
		if (first != null && first.getNode().getElementType() == C3Types.CONST_IDENT)
		{
			return (LeafPsiElement) first;
		}
		return null;
	}

	@Override
	public @Nullable PsiReference getReference()
	{
		// One reference with an explicit priority: a bare `INFO` resolves
		// to the enum member even when a same-named const exists (verified
		// against c3c, where `INFO + 1` infers as the enum's backing `int`,
		// not the const's `char`). A plain `PsiMultiReference` cannot
		// express this: its `resolve()` does not take the first hit.
		return new C3PathConstReference(this);
	}

	private static class C3PathConstReference extends C3ReferenceBase<C3PathConst>
	{
		C3PathConstReference(@NotNull C3PathConst element)
		{
			super(element);
		}

		@Override
		public @NotNull Collection<C3PsiElement> multiResolve()
		{
			C3ModuleDefinition moduleDefinition = myElement.getModuleDefinition();
			java.util.List<C3PsiElement> result = new java.util.ArrayList<>();
			if (moduleDefinition == null) return result;
			java.util.List<C3PsiElement> consts = new java.util.ArrayList<>();
			java.util.List<C3PsiElement> faults = new java.util.ArrayList<>();
			for (C3FullyQualifiedNamePsiElement el :
				NameIndexService.INSTANCE.findByNameEndsWith(myElement.getText(), myElement.getProject()))
			{
				if (!moduleDefinition.containsImportOrSameModule(el)) continue;
				// Enum and constset members both resolve from a bare name,
				// picked by the expected type when several match.
				if (el instanceof C3EnumConstant || el instanceof C3ConstdefConstant) result.add(el);
				else if (el instanceof C3ConstDeclarationStmt) consts.add(el);
				else if (el instanceof C3FaultDefinition) faults.add(el);
			}
			if (result.size() > 1 || (!result.isEmpty() && !consts.isEmpty()))
			{
				java.util.List<C3PsiElement> expected = constantsOfExpectedEnum(result);
				if (!expected.isEmpty()) return expected;
			}
			if (!result.isEmpty()) return result;
			if (!consts.isEmpty()) return consts;
			return faults;
		}

		/**
		 * A bare constant takes its enum from the type the context expects:
		 * in {@code decl.instr = AT} the enum of {@code decl.instr}. Returns
		 * the candidates of that enum, or nothing when the context has no
		 * type or none of the candidates belongs to it.
		 */
		private @NotNull java.util.List<C3PsiElement> constantsOfExpectedEnum(
				@NotNull java.util.List<C3PsiElement> candidates)
		{
			if (myElement.getPath() != null) return java.util.List.of();
			if (!(myElement.getParent() instanceof C3PathConstExpr expr)) return java.util.List.of();
			String expected = org.c3lang.intellij.types.TypeChecker.expectedTypeOf(expr);
			if (expected == null) return java.util.List.of();
			String expectedName = shortTypeName(expected);
			java.util.List<C3PsiElement> matching = new java.util.ArrayList<>();
			for (C3PsiElement candidate : candidates)
			{
				C3EnumDeclaration enumDecl =
					com.intellij.psi.util.PsiTreeUtil.getParentOfType(candidate, C3EnumDeclaration.class);
				C3ConstdefDeclaration constdefDecl =
					com.intellij.psi.util.PsiTreeUtil.getParentOfType(candidate, C3ConstdefDeclaration.class);
				C3TypeName owner = enumDecl != null ? enumDecl.getTypeName()
					: constdefDecl != null ? constdefDecl.getTypeName() : null;
				if (owner != null && expectedName.equals(owner.getText().strip()))
				{
					matching.add(candidate);
				}
			}
			return matching;
		}

		private static @NotNull String shortTypeName(@NotNull String type)
		{
			String name = type.strip();
			if (name.endsWith("?")) name = name.substring(0, name.length() - 1).strip();
			int generic = name.indexOf('{');
			if (generic > 0) name = name.substring(0, generic).strip();
			int separator = name.lastIndexOf("::");
			return separator >= 0 ? name.substring(separator + 2) : name;
		}

		@Override
		public @NotNull TextRange getRangeInElement()
		{
			C3Path path = myElement.getPath();
			return TextRange.create(path != null ? path.getTextLength() : 0, myElement.getTextLength());
		}
	}
}
