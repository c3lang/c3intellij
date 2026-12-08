package org.c3lang.intellij.annotation;

import com.intellij.lang.ASTNode;
import com.intellij.lang.annotation.AnnotationHolder;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiComment;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiWhiteSpace;
import com.intellij.psi.util.PsiTreeUtil;
import org.c3lang.intellij.index.FeatureService;
import org.c3lang.intellij.psi.*;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Checks for {@code $featdef} declarations and the feature names used in
 * {@code $feat(...)} and {@code @feat(...)}, following c3c: a feature must
 * be built in or declared with {@code $featdef}.
 */
public final class FeatureChecks
{
	private FeatureChecks() {}

	public static void annotate(@NotNull PsiElement element, @NotNull AnnotationHolder holder)
	{
		if (element instanceof C3CtFeatdefDecl decl)
		{
			checkFeatdef(decl, holder);
		}
		else if (element instanceof C3CtFeatureExpr featureExpr)
		{
			if (featureExpr.getExpressionList() != null) checkFeatureUses(featureExpr.getExpressionList(), holder);
		}
		else if (element instanceof C3Attribute attribute && isFeatAttribute(attribute))
		{
			if (attribute.getAttributeParamList() != null) checkFeatureUses(attribute.getAttributeParamList(), holder);
		}
	}

	public static boolean isFeatAttribute(@NotNull C3Attribute attribute)
	{
		C3AttributeName name = attribute.getAttributeName();
		return name.getPath() == null && "@feat".equals(name.getText().strip());
	}

	/** Feature names in {@code $feat(...)} / {@code @feat(...)}. */
	private static void checkFeatureUses(@NotNull PsiElement container, @NotNull AnnotationHolder holder)
	{
		Project project = container.getProject();
		if (DumbService.isDumb(project)) return;
		C3CtFeatureExpr owner = container.getParent() instanceof C3CtFeatureExpr feature ? feature : null;
		for (C3PathConst name : PsiTreeUtil.findChildrenOfType(container, C3PathConst.class))
		{
			// A `$feat(...)` nested in the container is checked on its own.
			C3CtFeatureExpr nearest = PsiTreeUtil.getParentOfType(name, C3CtFeatureExpr.class);
			boolean nested = owner != null
				? nearest != owner
				: nearest != null && PsiTreeUtil.isAncestor(container, nearest, true);
			if (nested) continue;
			if (name.getPath() != null)
			{
				holder.newAnnotation(HighlightSeverity.ERROR,
						"A feature name cannot have a path, did you want to use `@if` instead?")
					.range(name)
					.create();
				continue;
			}
			String text = name.getText().strip();
			if (FeatureService.isBuiltin(text) || FeatureService.isDeclared(text, project)) continue;
			holder.newAnnotation(HighlightSeverity.ERROR,
					"This feature has not been defined, use $featdef to define it.")
				.range(name)
				.create();
		}
	}

	private static void checkFeatdef(@NotNull C3CtFeatdefDecl decl, @NotNull AnnotationHolder holder)
	{
		PsiElement nameElement = FeatureService.nameElement(decl);
		String name = FeatureService.nameOf(decl);
		if (nameElement == null || name == null) return;
		Project project = decl.getProject();
		if (FeatureService.isBuiltin(name))
		{
			holder.newAnnotation(HighlightSeverity.ERROR,
					"'" + name + "' is a built-in feature and cannot be redeclared.")
				.range(nameElement)
				.create();
			return;
		}
		if (DumbService.isDumb(project)) return;

		// Plain `$featdef A;` may repeat; a derived one may only be declared once.
		List<C3CtFeatdefDecl> declarations = FeatureService.findDeclarations(name, project);
		if (declarations.size() > 1 && declarations.get(0) != decl
			&& declarations.stream().anyMatch(other -> other.getExpr() != null))
		{
			holder.newAnnotation(HighlightSeverity.ERROR,
					"'" + name + "' was already declared, and derived $featdefs may only be declared once.")
				.range(nameElement)
				.create();
		}

		C3Expr expr = decl.getExpr();
		if (expr == null) return;
		if (!checkDerivedExpression(expr, holder)) return;
		for (C3PathConst used : PsiTreeUtil.findChildrenOfType(expr, C3PathConst.class))
		{
			String usedName = used.getText().strip();
			if (FeatureService.isBuiltin(usedName) || FeatureService.isDeclared(usedName, project)) continue;
			holder.newAnnotation(HighlightSeverity.ERROR, "'" + usedName + "' is not a defined feature.")
				.range(used)
				.create();
		}
		if (dependsOn(name, name, new HashSet<>(), project))
		{
			holder.newAnnotation(HighlightSeverity.ERROR,
					"The default of feature '" + name + "' depends on itself.")
				.range(nameElement)
				.create();
		}
	}

	/**
	 * A derived feature allows only feature names, {@code !}, {@code &},
	 * {@code |} and parentheses. Reports the first offending part.
	 */
	private static boolean checkDerivedExpression(@NotNull C3Expr expr, @NotNull AnnotationHolder holder)
	{
		C3Expr bad = firstInvalidPart(expr);
		if (bad == null) return true;
		String text = bad.getText().strip();
		String message = text.equals("true") || text.equals("false")
			? "A derived feature may only refer to other features."
			: "Only feature names, '!', '&', '|' and '( )' are allowed in a derived feature.";
		holder.newAnnotation(HighlightSeverity.ERROR, message).range(bad).create();
		return false;
	}

	private static @Nullable C3Expr firstInvalidPart(@NotNull C3Expr expr)
	{
		if (expr instanceof C3GroupedExpr grouped)
		{
			return grouped.getExpr() == null ? grouped : firstInvalidPart(grouped.getExpr());
		}
		if (expr instanceof C3PathConstExpr pathConst)
		{
			return pathConst.getPathConst().getPath() == null ? null : expr;
		}
		if (expr instanceof C3UnaryExpr unary)
		{
			if (!"!".equals(unary.getUnaryOp().getText().strip()) || unary.getExpr() == null) return expr;
			return firstInvalidPart(unary.getExpr());
		}
		if (expr instanceof C3BinaryExpr binary)
		{
			String op = operatorText(binary);
			if (!"&".equals(op) && !"|".equals(op) || binary.getLeft() == null || binary.getRight() == null) return expr;
			C3Expr left = firstInvalidPart(binary.getLeft());
			return left != null ? left : firstInvalidPart(binary.getRight());
		}
		return expr;
	}

	private static @Nullable String operatorText(@NotNull C3BinaryExpr binary)
	{
		for (PsiElement child = binary.getFirstChild(); child != null; child = child.getNextSibling())
		{
			if (child instanceof C3Expr || child instanceof PsiWhiteSpace || child instanceof PsiComment) continue;
			return child.getText().strip();
		}
		return null;
	}

	/** Whether {@code current}'s derived defaults reach {@code target}. */
	private static boolean dependsOn(
			@NotNull String target,
			@NotNull String current,
			@NotNull Set<String> visited,
			@NotNull Project project)
	{
		if (!visited.add(current)) return false;
		for (C3CtFeatdefDecl decl : FeatureService.findDeclarations(current, project))
		{
			if (decl.getExpr() == null) continue;
			for (C3PathConst used : PsiTreeUtil.findChildrenOfType(decl.getExpr(), C3PathConst.class))
			{
				String usedName = used.getText().strip();
				if (usedName.equals(target)) return true;
				if (dependsOn(target, usedName, visited, project)) return true;
			}
		}
		return false;
	}
}
