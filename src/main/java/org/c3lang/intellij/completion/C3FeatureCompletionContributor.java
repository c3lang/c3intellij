package org.c3lang.intellij.completion;

import com.intellij.codeInsight.completion.CompletionParameters;
import com.intellij.codeInsight.completion.CompletionProvider;
import com.intellij.codeInsight.completion.CompletionResultSet;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.psi.PsiComment;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.util.ProcessingContext;
import org.c3lang.intellij.index.FeatureService;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Feature names inside {@code $feat(...)}, {@code @feat(...)} and the
 * default of a derived {@code $featdef NAME = ...}: the built-in features
 * plus every one declared with {@code $featdef}. Nothing else fits there,
 * so the other contributors are skipped.
 */
public final class C3FeatureCompletionContributor extends CompletionProvider<CompletionParameters>
{
	public static final C3FeatureCompletionContributor INSTANCE = new C3FeatureCompletionContributor();

	private static final Pattern FEATDEF_HEAD = Pattern.compile("\\$featdef\\s+([A-Z][A-Z0-9_]*)\\s*$");

	private C3FeatureCompletionContributor() {}

	@Override
	protected void addCompletions(
		@NotNull CompletionParameters parameters,
		@NotNull ProcessingContext context,
		@NotNull CompletionResultSet result)
	{
		if (PsiTreeUtil.getParentOfType(parameters.getPosition(), PsiComment.class, false) != null) return;
		CharSequence text = parameters.getEditor().getDocument().getCharsSequence();
		int offset = parameters.getOffset();
		int start = offset;
		while (start > 0 && isNameChar(text.charAt(start - 1))) start--;
		FeatureContext featureContext = featureContext(text, start);
		if (featureContext == null) return;

		CompletionResultSet names = result.withPrefixMatcher(text.subSequence(start, offset).toString());
		for (String feature : FeatureService.allFeatures(parameters.getPosition().getProject()))
		{
			if (feature.equals(featureContext.self())) continue;
			names.addElement(LookupElementBuilder.create(feature)
				.withTypeText(FeatureService.isBuiltin(feature) ? "built-in feature" : "feature")
				.withBoldness(!FeatureService.isBuiltin(feature)));
		}
		result.stopHere();
	}

	/** The feature being declared, when completing a {@code $featdef} default; empty otherwise. */
	private record FeatureContext(@Nullable String self) {}

	/**
	 * Walks back from the start of the word over what a feature list may
	 * hold (names, {@code ! & | ,}, parentheses, whitespace) to the
	 * {@code $feat(} / {@code @feat(} or {@code $featdef NAME =} it is in.
	 */
	static @Nullable FeatureContext featureContext(@NotNull CharSequence text, int start)
	{
		int depth = 0;
		for (int i = start - 1; i >= 0; i--)
		{
			char c = text.charAt(i);
			if (c == ')')
			{
				depth++;
				continue;
			}
			if (c == '(')
			{
				if (depth > 0)
				{
					depth--;
					continue;
				}
				String before = text.subSequence(Math.max(0, i - 5), i).toString();
				if (before.equals("$feat") || before.equals("@feat")) return new FeatureContext(null);
				// A grouping parenthesis inside the list.
				continue;
			}
			if (c == '=' && depth == 0)
			{
				if (i > 0 && "=!<>".indexOf(text.charAt(i - 1)) >= 0) return null;
				Matcher matcher = FEATDEF_HEAD.matcher(text.subSequence(Math.max(0, i - 200), i));
				return matcher.find() ? new FeatureContext(matcher.group(1)) : null;
			}
			if (isNameChar(c) || Character.isWhitespace(c) || c == '!' || c == '&' || c == '|' || c == ',') continue;
			return null;
		}
		return null;
	}

	private static boolean isNameChar(char c)
	{
		return Character.isLetterOrDigit(c) || c == '_';
	}
}
