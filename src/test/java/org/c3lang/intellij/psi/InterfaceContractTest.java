package org.c3lang.intellij.psi;

import com.intellij.codeInsight.daemon.impl.HighlightInfo;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiPolyVariantReference;
import com.intellij.psi.PsiReference;
import com.intellij.psi.ResolveResult;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class InterfaceContractTest extends BasePlatformTestCase
{
    private static final String INTERFACE = """
        module test;

        interface MyName
        {
        \tfn String myname();
        \tfn void greet(String greeting);
        }
        """;

    public void testContractNavigatesToInterface()
    {
        myFixture.configureByText("main.c3", INTERFACE + """
            
            struct Baz (My<caret>Name)
            {
            \tint x;
            }
            """);

        PsiReference reference = myFixture.getReferenceAtCaretPositionWithAssertion();
        assertTrue("Expected a poly-variant reference, got: " + reference.getClass(), reference instanceof PsiPolyVariantReference);
        List<PsiElement> resolved = new ArrayList<>();
        for (ResolveResult result : ((PsiPolyVariantReference) reference).multiResolve(false))
        {
            if (result.getElement() != null) resolved.add(result.getElement());
        }
        assertEquals(describe(resolved), 1, resolved.size());
        assertTrue(resolved.get(0) instanceof C3InterfaceDefinition);
        assertEquals("MyName", ((C3InterfaceDefinition) resolved.get(0)).getTypeName().getText());
    }

    private void addSubmoduleInterface()
    {
        myFixture.addFileToProject("zz.c3", """
            module zz;
            fn void top() {}
            """);
        myFixture.addFileToProject("zz_sub.c3", """
            module zz::sub;
            interface Iface
            {
            \tfn void im();
            }
            """);
    }

    public void testRecursiveImportResolvesSubmoduleInterface()
    {
        addSubmoduleInterface();
        myFixture.configureByText("main.c3", """
            module main;
            import zz;

            struct Ss (If<caret>ace)
            {
            \tint q;
            }

            fn void Ss.im(&self) @dynamic {}
            """);

        assertEmpty("`import zz` covers zz::sub, so Iface resolves",
            errorsWithText(myFixture.doHighlighting(), "Unresolved interface"));

        PsiReference reference = myFixture.getReferenceAtCaretPositionWithAssertion();
        List<PsiElement> resolved = new ArrayList<>();
        for (ResolveResult result : ((PsiPolyVariantReference) reference).multiResolve(false))
        {
            if (result.getElement() != null) resolved.add(result.getElement());
        }
        assertEquals(describe(resolved), 1, resolved.size());
        assertTrue(resolved.get(0) instanceof C3InterfaceDefinition);
    }

    public void testRecursiveImportChecksSubmoduleInterfaceMethods()
    {
        addSubmoduleInterface();
        myFixture.configureByText("main.c3", """
            module main;
            import zz;

            struct Ss (Iface)
            {
            \tint q;
            }
            """);

        assertFalse("The missing method of zz::sub::Iface must be reported",
            errorsWithText(myFixture.doHighlighting(), "does not implement interface method 'zz::sub::Iface.im'").isEmpty());
    }

    public void testNoRecurseImportDoesNotResolveSubmoduleInterface()
    {
        addSubmoduleInterface();
        myFixture.configureByText("main.c3", """
            module main;
            import zz @norecurse;

            struct Ss (Iface)
            {
            \tint q;
            }
            """);

        assertEquals("`import zz @norecurse` does not import zz::sub", 1,
            errorsWithText(myFixture.doHighlighting(), "Unresolved interface 'Iface'").size());
    }

    public void testOwnModuleInterfaceWinsOverImportedSubmodule()
    {
        addSubmoduleInterface();
        myFixture.configureByText("main.c3", """
            module main;
            import zz;

            interface Iface
            {
            \tfn void own();
            }

            struct Ss (If<caret>ace)
            {
            \tint q;
            }
            """);

        PsiReference reference = myFixture.getReferenceAtCaretPositionWithAssertion();
        List<PsiElement> resolved = new ArrayList<>();
        for (ResolveResult result : ((PsiPolyVariantReference) reference).multiResolve(false))
        {
            if (result.getElement() != null) resolved.add(result.getElement());
        }
        assertEquals(describe(resolved), 1, resolved.size());
        assertEquals("main", ModuleName.from(((C3InterfaceDefinition) resolved.get(0)).getTypeName()).getValue());
    }

    public void testOwnModuleInterfaceIsTheOneChecked()
    {
        addSubmoduleInterface();
        myFixture.configureByText("main.c3", """
            module o1;
            import zz;

            interface Iface
            {
            \tfn void own();
            }

            struct Ss (Iface)
            {
            \tint q;
            }

            fn void Ss.own(&self) @dynamic {}
            """);

        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertEmpty("Only o1::Iface applies; zz::sub::Iface's method must not be demanded",
            errorsWithText(highlights, "does not implement interface method"));
        assertEmpty("The own module's interface shadows imported ones: not ambiguous",
            errorsWithText(highlights, "Ambiguous interface"));
    }

    public void testDirectAndCoveredSubmoduleInterfaceIsAmbiguous()
    {
        myFixture.addFileToProject("dd.c3", """
            module dd;
            interface Iface
            {
            \tfn void d();
            }
            """);
        myFixture.addFileToProject("dd_deep.c3", """
            module dd::deep;
            interface Iface
            {
            \tfn void e();
            }
            """);
        myFixture.configureByText("main.c3", """
            module main;
            import dd;

            struct Ss (Iface)
            {
            \tint q;
            }

            fn void Ss.d(&self) @dynamic {}
            """);

        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertEquals("`import dd` makes dd::Iface and dd::deep::Iface both visible", 1,
            errorsWithText(highlights, "Ambiguous interface 'Iface'").size());
        assertEmpty("No guessed interface may report missing methods",
            errorsWithText(highlights, "does not implement interface method"));
    }

    public void testSameInterfaceNameInTwoSubmodulesGivesNoFalseMethodError()
    {
        myFixture.addFileToProject("aa_x.c3", """
            module aa::x;
            interface Iface
            {
            \tfn void xm();
            }
            """);
        myFixture.addFileToProject("aa_y.c3", """
            module aa::y;
            interface Iface
            {
            \tfn void ym();
            }
            """);
        myFixture.configureByText("main.c3", """
            module main;
            import aa;

            struct Ss (Iface)
            {
            \tint q;
            }

            fn void Ss.xm(&self) @dynamic {}
            """);

        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertEmpty("An ambiguous contract must not report the other interface's method as missing",
            errorsWithText(highlights, "does not implement interface method"));
        assertEmpty("Both interfaces are visible, so the name is not unresolved",
            errorsWithText(highlights, "Unresolved interface"));
        List<HighlightInfo> ambiguous = errorsWithText(highlights, "Ambiguous interface 'Iface'");
        assertEquals("The ambiguity must be reported once: " + ambiguous, 1, ambiguous.size());
        String message = ambiguous.get(0).getDescription();
        assertTrue("The message should list both candidates: " + message,
            message.contains("aa::x::Iface") && message.contains("aa::y::Iface"));
    }

    public void testTwoDirectImportsWithSameInterfaceAreAmbiguous()
    {
        myFixture.addFileToProject("aa_x.c3", """
            module aa::x;
            interface Iface
            {
            \tfn void xm();
            }
            """);
        myFixture.addFileToProject("aa_y.c3", """
            module aa::y;
            interface Iface
            {
            \tfn void ym();
            }
            """);
        myFixture.configureByText("main.c3", """
            module main;
            import aa::x, aa::y;

            struct Ss (Iface)
            {
            \tint q;
            }
            """);

        assertEquals("Two direct imports declaring Iface are ambiguous", 1,
            errorsWithText(myFixture.doHighlighting(), "Ambiguous interface 'Iface'").size());
    }

    private void addUnrelatedQqInterface()
    {
        myFixture.addFileToProject("qq.c3", """
            module qq;
            interface Iface
            {
            \tfn void qm();
            }
            """);
    }

    public void testModuleLessFileUsesImportedInterfaceNotAnUnimportedOne()
    {
        addSubmoduleInterface();
        addUnrelatedQqInterface();
        myFixture.configureByText("main.c3", """
            import zz;

            struct Ss (Iface)
            {
            \tint q;
            }

            fn void Ss.im(&self) @dynamic {}
            """);

        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertEmpty("The unimported qq::Iface must not be demanded",
            errorsWithText(highlights, "does not implement interface method"));
        assertEmpty("zz::sub::Iface is visible through `import zz`",
            errorsWithText(highlights, "Unresolved interface"));
    }

    public void testModuleLessFileWithoutImportDoesNotPickAnUnimportedInterface()
    {
        addUnrelatedQqInterface();
        myFixture.configureByText("main.c3", """
            struct Ss (Iface)
            {
            \tint q;
            }
            """);

        assertEmpty("The unimported qq::Iface must not be demanded",
            errorsWithText(myFixture.doHighlighting(), "does not implement interface method"));
    }

    public void testUnresolvedContractIsError()
    {
        myFixture.configureByText("main.c3", """
            module test;

            struct Baz (Nope)
            {
            \tint x;
            }
            """);

        List<HighlightInfo> errors = errorsWithText(myFixture.doHighlighting(), "Unresolved interface 'Nope'");
        assertEquals("Expected one unresolved-interface error, got: " + errors, 1, errors.size());
    }

    public void testNonInterfaceContractIsError()
    {
        myFixture.configureByText("main.c3", """
            module test;

            struct Other
            {
            \tint y;
            }

            struct Baz (Other)
            {
            \tint x;
            }
            """);

        List<HighlightInfo> errors = errorsWithText(myFixture.doHighlighting(), "'Other' is not an interface.");
        assertEquals("Expected one not-an-interface error, got: " + errors, 1, errors.size());
    }

    public void testExistingContractHasNoErrors()
    {
        myFixture.configureByText("main.c3", INTERFACE + """
            
            struct Baz (MyName)
            {
            \tint x;
            }

            fn String Baz.myname(Baz* self) @dynamic
            {
            \treturn "Baz";
            }

            fn void Baz.greet(Baz* self, String greeting) @dynamic
            {
            }
            """);

        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertTrue("Unexpected unresolved-interface error, got: " + highlights,
            errorsWithText(highlights, "Unresolved interface").isEmpty());
        assertTrue("Unexpected not-an-interface error, got: " + highlights,
            errorsWithText(highlights, "is not an interface").isEmpty());
    }

    public void testImplementInterfaceMethodsFix()
    {
        myFixture.configureByText("main.c3", INTERFACE + """
            
            struct Ba<caret>z (MyName)
            {
            \tint x;
            }
            """);

        List<HighlightInfo> errors = errorsWithText(myFixture.doHighlighting(), "does not implement interface method");
        assertEquals("Expected two missing-impl errors, got: " + errors, 2, errors.size());

        myFixture.launchAction(myFixture.findSingleIntention("Implement methods of 'MyName'"));
        myFixture.checkResult(INTERFACE + """
            
            struct Baz (MyName)
            {
            \tint x;
            }

            fn String Baz.myname(&self) @dynamic
            {
            \t
            }

            fn void Baz.greet(&self, String greeting) @dynamic
            {
            \t
            }
            """);
    }

    public void testAmpSelfImplHasNoErrors()
    {
        myFixture.configureByText("main.c3", INTERFACE + """
            
            struct Baz (MyName)
            {
            \tint x;
            }

            fn String Baz.myname(&self) @dynamic
            {
            \treturn "Baz";
            }

            fn void Baz.greet(&self, String greeting) @dynamic
            {
            }
            """);

        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertTrue("Unexpected @dynamic error, got: " + highlights,
            errorsWithText(highlights, "@dynamic").isEmpty());
        assertTrue("Unexpected missing-self error, got: " + highlights,
            errorsWithText(highlights, "must start with an argument").isEmpty());
        assertTrue("Unexpected missing-impl error, got: " + highlights,
            errorsWithText(highlights, "does not implement").isEmpty());
    }

    public void testImplementInterfaceMethodsFixPreview()
    {
        myFixture.configureByText("main.c3", INTERFACE + """
            
            struct Baz (MyName)
            {
            \tint x;
            }
            """);

        C3StructDeclaration structDecl = null;
        for (C3StructDeclaration candidate : com.intellij.psi.util.PsiTreeUtil.findChildrenOfType(myFixture.getFile(), C3StructDeclaration.class))
        {
            if ("Baz".equals(candidate.getTypeName().getText())) structDecl = candidate;
        }
        assertNotNull(structDecl);
        org.c3lang.intellij.annotation.fix.ImplementInterfaceMethodsFix fix =
            new org.c3lang.intellij.annotation.fix.ImplementInterfaceMethodsFix(
                structDecl,
                FullyQualifiedName.parse("test::MyName"));
        com.intellij.codeInsight.intention.preview.IntentionPreviewInfo preview =
            fix.generatePreview(myFixture.getProject(), myFixture.getEditor(), myFixture.getFile());
        assertTrue("Expected a diff preview, got: " + preview,
            preview instanceof com.intellij.codeInsight.intention.preview.IntentionPreviewInfo.CustomDiff);
        String modified = ((com.intellij.codeInsight.intention.preview.IntentionPreviewInfo.CustomDiff) preview).modifiedText();
        assertTrue("Preview must contain generated myname impl, got:\n" + modified,
            modified.contains("fn String Baz.myname(&self) @dynamic"));
        assertTrue("Preview must contain generated greet impl, got:\n" + modified,
            modified.contains("fn void Baz.greet(&self, String greeting) @dynamic"));
    }

    private void addTwoIfaces()
    {
        myFixture.addFileToProject("aa_x.c3", """
            module aa::x;
            interface Iface
            {
            \tfn void xm();
            }
            """);
        myFixture.addFileToProject("aa_y.c3", """
            module aa::y;
            interface Iface
            {
            \tfn void ym();
            }
            """);
    }

    public void testQualifiedFirstContractParsesAndResolves()
    {
        addTwoIfaces();
        myFixture.configureByText("main.c3", """
            module main;
            import aa;

            struct Ss (aa::x::If<caret>ace)
            {
            \tint q;
            }

            fn void Ss.xm(&self) @dynamic {}
            """);

        assertNull("A qualified first contract must parse",
            com.intellij.psi.util.PsiTreeUtil.findChildOfType(myFixture.getFile(), com.intellij.psi.PsiErrorElement.class));
        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertEmpty(errorsWithText(highlights, "Ambiguous interface"));
        assertEmpty(errorsWithText(highlights, "Unresolved interface"));
        assertEmpty(errorsWithText(highlights, "does not implement interface method"));

        PsiReference reference = myFixture.getReferenceAtCaretPositionWithAssertion();
        List<PsiElement> resolved = new ArrayList<>();
        for (ResolveResult result : ((PsiPolyVariantReference) reference).multiResolve(false))
        {
            if (result.getElement() != null) resolved.add(result.getElement());
        }
        assertEquals(describe(resolved), 1, resolved.size());
        assertEquals("aa::x", ModuleName.from((C3PsiElement) resolved.get(0)).getValue());
    }

    public void testQualifiedFirstContractChecksThatInterface()
    {
        addTwoIfaces();
        myFixture.configureByText("main.c3", """
            module main;
            import aa;

            struct Ss (aa::y::Iface)
            {
            \tint q;
            }

            fn void Ss.xm(&self) @dynamic {}
            """);

        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertFalse(errorsWithText(highlights, "does not implement interface method 'aa::y::Iface.ym'").isEmpty());
        assertEmpty(errorsWithText(highlights, "aa::x::Iface"));
    }

    public void testShortenedQualifiedFirstContractResolves()
    {
        addTwoIfaces();
        myFixture.configureByText("main.c3", """
            module main;
            import aa;

            struct Ss (x::Iface)
            {
            \tint q;
            }

            fn void Ss.xm(&self) @dynamic {}
            """);

        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertEmpty(errorsWithText(highlights, "Unresolved interface"));
        assertEmpty(errorsWithText(highlights, "does not implement interface method"));
    }

    public void testQualifiedUnknownFirstContractIsUnresolved()
    {
        addTwoIfaces();
        myFixture.configureByText("main.c3", """
            module main;
            import aa;

            struct Ss (aa::z::Iface)
            {
            \tint q;
            }
            """);

        assertEquals(1, errorsWithText(myFixture.doHighlighting(), "Unresolved interface 'aa::z::Iface'").size());
    }

    public void testQualifiedSecondContractStillWorks()
    {
        addTwoIfaces();
        myFixture.configureByText("main.c3", """
            module main;
            import aa;

            struct Ss (aa::x::Iface, aa::y::Iface)
            {
            \tint q;
            }

            fn void Ss.xm(&self) @dynamic {}
            """);

        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertFalse(errorsWithText(highlights, "does not implement interface method 'aa::y::Iface.ym'").isEmpty());
        assertEmpty(errorsWithText(highlights, "'aa::x::Iface.xm'"));
    }

    public void testParentModuleInterfaceIsVisibleWithoutImport()
    {
        addSubmoduleInterface();
        myFixture.configureByText("inner.c3", """
            module zz::sub::inner;

            struct Ss (Iface)
            {
            \tint q;
            }
            """);

        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertEmpty(errorsWithText(highlights, "Unresolved interface"));
        assertFalse("zz::sub::Iface is checked as if imported",
            errorsWithText(highlights, "does not implement interface method 'zz::sub::Iface.im'").isEmpty());
    }

    public void testParentImportIsRecursive()
    {
        myFixture.addFileToProject("zz_sub_other.c3", """
            module zz::sub::other;
            interface Other
            {
            \tfn void om();
            }
            """);
        myFixture.configureByText("inner.c3", """
            module zz::sub::inner;

            struct Ss (Other)
            {
            \tint q;
            }

            fn void Ss.om(&self) @dynamic {}
            """);

        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertEmpty(errorsWithText(highlights, "Unresolved interface"));
        assertEmpty(errorsWithText(highlights, "does not implement interface method"));
    }

    public void testUnrelatedModuleInterfaceStillNeedsImport()
    {
        addSubmoduleInterface();
        myFixture.configureByText("other.c3", """
            module yy::inner;

            struct Ss (Iface)
            {
            \tint q;
            }
            """);

        assertEquals(1, errorsWithText(myFixture.doHighlighting(), "Unresolved interface 'Iface'").size());
    }

    public void testShortQualifierPrefersVisibleOverUnimportedExactModule()
    {
        addTwoIfaces();
        myFixture.addFileToProject("x.c3", """
            module x;
            interface Iface
            {
            \tfn void topm();
            }
            """);
        myFixture.configureByText("main.c3", """
            module main;
            import aa;

            struct Ss (x::Iface)
            {
            \tint q;
            }

            fn void Ss.xm(&self) @dynamic {}
            """);

        List<HighlightInfo> highlights = myFixture.doHighlighting();
        assertEmpty("`x::Iface` is aa::x::Iface via `import aa`, not the unimported module x",
            errorsWithText(highlights, "does not implement interface method"));
        assertEmpty(errorsWithText(highlights, "Unresolved interface"));
    }

    public void testQualifiedContractToUnimportedModuleIsError()
    {
        addTwoIfaces();
        myFixture.configureByText("main.c3", """
            module main;

            struct Ss (aa::x::Iface)
            {
            \tint q;
            }
            """);

        assertEquals(1, errorsWithText(myFixture.doHighlighting(),
            "Interface 'aa::x::Iface' is not visible, module 'aa::x' is not imported.").size());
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

    private static @NotNull String describe(@NotNull List<PsiElement> elements)
    {
        List<String> descriptions = new ArrayList<>();
        for (PsiElement element : elements)
        {
            descriptions.add(element.getClass().getSimpleName() + ": " + element.getText());
        }
        return String.join("\n", descriptions);
    }
}
