package org.c3lang.intellij.annotation;

import com.intellij.codeInsight.daemon.impl.HighlightInfo;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.psi.PsiErrorElement;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.c3lang.intellij.psi.C3CtFeatdefDecl;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class FeatdefTest extends BasePlatformTestCase
{
    public void testFeatdefParses()
    {
        myFixture.configureByText("main.c3", """
            module test;
            $featdef ON;
            $featdef PLAIN;
            $featdef BOTH = !ON & !PLAIN;
            $featdef D = (MACOS | !MACOS) & (ON | BOTH);

            fn void test()
            {
            \t$assert !$feat(ON);
            }
            """);
        assertNull(PsiTreeUtil.findChildOfType(myFixture.getFile(), PsiErrorElement.class));
        assertEquals(4, PsiTreeUtil.findChildrenOfType(myFixture.getFile(), C3CtFeatdefDecl.class).size());
        assertEmpty(errors(myFixture.doHighlighting()));
    }

    public void testLowercaseFeatdefNameIsParseError()
    {
        myFixture.configureByText("main.c3", """
            module test;
            $featdef foo;
            """);
        assertNotNull(PsiTreeUtil.findChildOfType(myFixture.getFile(), PsiErrorElement.class));
    }

    public void testUndeclaredFeatureIsError()
    {
        myFixture.configureByText("main.c3", """
            module test;
            $featdef DECLARED;

            fn void test() @feat(NOPE_ATTR)
            {
            \t$assert !$feat(DECLARED);
            \t$assert !$feat(UNDECLARED);
            \t$assert $feat(LINUX) || !$feat(LINUX);
            }
            fn void other() @feat(DECLARED | WIN32) {}
            """);
        List<HighlightInfo> errors = errorsWithText(myFixture.doHighlighting(), "This feature has not been defined");
        assertEquals(describe(errors), 2, errors.size());
        assertTrue(describe(errors), errors.stream().anyMatch(e -> e.getText().equals("UNDECLARED")));
        assertTrue(describe(errors), errors.stream().anyMatch(e -> e.getText().equals("NOPE_ATTR")));
    }

    public void testFeatureDeclaredInAnotherFileIsKnown()
    {
        myFixture.addFileToProject("features.c3", """
            module features;
            $featdef ELSEWHERE;
            """);
        myFixture.configureByText("main.c3", """
            module test;
            fn void test()
            {
            \t$assert !$feat(ELSEWHERE);
            }
            """);
        assertEmpty(errors(myFixture.doHighlighting()));
    }

    public void testFeatdefRedeclarationErrors()
    {
        myFixture.configureByText("main.c3", """
            module test;
            $featdef MACOS;
            $featdef A;
            $featdef A = WIN32;
            $featdef B = WIN32;
            $featdef B = WIN32;
            $featdef P;
            $featdef P;
            """);
        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertEquals(1, errorsWithText(highlights, "'MACOS' is a built-in feature and cannot be redeclared.").size());
        assertEquals(1, errorsWithText(highlights, "'A' was already declared").size());
        assertEquals(1, errorsWithText(highlights, "'B' was already declared").size());
        assertEmpty(errorsWithText(highlights, "'P' was already declared"));
    }

    public void testDerivedFeatureErrors()
    {
        myFixture.configureByText("main.c3", """
            module test;
            $featdef A;
            $featdef B;
            $featdef UNKNOWN = A | NOPE;
            $featdef CONST = A | true;
            $featdef PLUS = A + B;
            $featdef LOGIC = A && B;
            $featdef PATH = test::A;
            $featdef SELF = !SELF;
            $featdef CYC1 = A & CYC2;
            $featdef CYC2 = B | CYC1;
            """);
        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertEquals(1, errorsWithText(highlights, "'NOPE' is not a defined feature.").size());
        assertEquals(1, errorsWithText(highlights, "A derived feature may only refer to other features.").size());
        assertEquals(describe(errors(highlights)), 3,
            errorsWithText(highlights, "Only feature names, '!', '&', '|' and '( )' are allowed").size());
        assertEquals(1, errorsWithText(highlights, "The default of feature 'SELF' depends on itself.").size());
        assertEquals(1, errorsWithText(highlights, "The default of feature 'CYC1' depends on itself.").size());
    }

    public void testCompletionInFeat()
    {
        myFixture.addFileToProject("features.c3", """
            module features;
            $featdef MY_FEATURE;
            """);
        myFixture.configureByText("main.c3", """
            module test;
            fn void test()
            {
            \t$if $feat(<caret>):
            \t$endif
            }
            """);
        myFixture.completeBasic();
        List<String> items = myFixture.getLookupElementStrings();
        assertNotNull(items);
        assertTrue(items.toString(), items.contains("MY_FEATURE"));
        assertTrue(items.toString(), items.contains("LINUX"));
        assertFalse("Only features, no other symbols: " + items, items.contains("test"));
    }

    public void testCompletionInFeatAttributeAfterOperator()
    {
        myFixture.configureByText("main.c3", """
            module test;
            $featdef MY_FEATURE;
            $featdef MY_OTHER;
            fn void test() @feat(MY_FEATURE | MY_O<caret>) {}
            """);
        myFixture.completeBasic();
        // Single match: completed in place.
        assertTrue(myFixture.getFile().getText(), myFixture.getFile().getText().contains("@feat(MY_FEATURE | MY_OTHER)"));
    }

    public void testCompletionInFeatdefDefaultSkipsItself()
    {
        myFixture.configureByText("main.c3", """
            module test;
            $featdef MY_FEATURE;
            $featdef MY_DERIVED = !MY_<caret>
            """);
        myFixture.completeBasic();
        List<String> items = myFixture.getLookupElementStrings();
        if (items == null)
        {
            assertTrue(myFixture.getFile().getText().contains("= !MY_FEATURE"));
            return;
        }
        assertTrue(items.toString(), items.contains("MY_FEATURE"));
        assertFalse(items.toString(), items.contains("MY_DERIVED"));
    }

    private static @NotNull List<HighlightInfo> errors(@NotNull List<HighlightInfo> highlights)
    {
        return errorsWithText(highlights, "");
    }

    private static @NotNull List<HighlightInfo> errorsWithText(@NotNull List<HighlightInfo> highlights, @NotNull String textPart)
    {
        List<HighlightInfo> result = new ArrayList<>();
        for (HighlightInfo info : highlights)
        {
            if (info.getSeverity() == HighlightSeverity.ERROR
                && info.getDescription() != null
                && info.getDescription().contains(textPart))
            {
                result.add(info);
            }
        }
        return result;
    }

    private static @NotNull String describe(@NotNull List<HighlightInfo> infos)
    {
        List<String> result = new ArrayList<>();
        for (HighlightInfo info : infos) result.add(info.getText() + ": " + info.getDescription());
        return String.join("\n", result);
    }
}
