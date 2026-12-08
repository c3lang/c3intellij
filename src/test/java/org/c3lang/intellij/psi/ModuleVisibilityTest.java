package org.c3lang.intellij.psi;

import com.intellij.codeInspection.LocalInspectionTool;
import com.intellij.codeInsight.daemon.impl.HighlightInfo;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiPolyVariantReference;
import com.intellij.psi.PsiReference;
import com.intellij.psi.ResolveResult;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.c3lang.intellij.intention.ImportModuleInspection;

import java.util.List;

public class ModuleVisibilityTest extends BasePlatformTestCase
{
	public void testSubmoduleCanReferenceParentModuleFunctionWithoutImport()
	{
		myFixture.configureByText("main.c3", """
			module gfx;
			fn void x()
			{
			}

			module gfx::foo;
			fn void test()
			{
				gfx::<caret>x();
			}
			""");

		PsiReference reference = myFixture.getReferenceAtCaretPositionWithAssertion();
		assertTrue(reference instanceof PsiPolyVariantReference);

		ResolveResult[] resolved = ((PsiPolyVariantReference) reference).multiResolve(false);
		assertEquals(1, resolved.length);
		PsiElement element = resolved[0].getElement();
		assertInstanceOf(element, C3CallablePsiElement.class);
		assertEquals("gfx::x", ((C3CallablePsiElement) element).getFqName().getFullName());
	}

	public void testSubmoduleParentReferenceDoesNotRequestImport()
	{
		myFixture.configureByText("main.c3", """
			module gfx;
			fn void x()
			{
			}

			module gfx::foo;
			fn void test()
			{
				gfx::x();
			}
			""");
		myFixture.enableInspections(new LocalInspectionTool[]{new ImportModuleInspection()});

		List<HighlightInfo> errors = myFixture.doHighlighting(HighlightSeverity.ERROR);
		assertEmpty(errors);
	}

	public void testSubmoduleCanUseQualifiedParentVariableWithoutImportProblem()
	{
		myFixture.configureByText("main.c3", """
			module gfx;
			int x;

			module gfx::foo;
			fn void test()
			{
				int y = gfx::x;
			}
			""");
		myFixture.enableInspections(new LocalInspectionTool[]{new ImportModuleInspection()});

		List<HighlightInfo> errors = myFixture.doHighlighting(HighlightSeverity.ERROR);
		assertEmpty(errors);
	}

	public void testPublicImportOfSubmoduleExposesAncestorPrivates()
	{
		// gfx_macos.c3: `import std::gfx::egl @public;` makes the private
		// `std::gfx::_window_set_flags` visible (c3c's module_inclusion_match
		// matches in both directions).
		myFixture.configureByText("main.c3", """
			module gfx;
			fn void set_flags(int a) @private {}

			module gfx::egl;
			fn void load() {}

			module gfx::macos;
			import gfx::egl @public;
			fn void test()
			{
				gfx::set_flags(1);
			}
			""");
		myFixture.enableInspections(new LocalInspectionTool[]{new ImportModuleInspection()});

		List<HighlightInfo> errors = myFixture.doHighlighting(HighlightSeverity.ERROR);
		assertEmpty(errors);
	}

	public void testSiblingModuleCannotResolvePrivateFunction()
	{
		myFixture.configureByText("main.c3", """
			module gfx::a;
			fn void hidden() @private {}

			module gfx::b;
			fn void test()
			{
				a::hid<caret>den();
			}
			""");

		PsiReference reference = myFixture.getReferenceAtCaretPositionWithAssertion();
		assertTrue(reference instanceof PsiPolyVariantReference);
		assertEquals(0, ((PsiPolyVariantReference) reference).multiResolve(false).length);
	}

	public void testQualifiedGenericTypeCanSuggestAndApplyImport()
	{
		myFixture.addFileToProject("other.c3", """
			module other <Type>;
			struct Foo { Type value; }
			""");
		myFixture.configureByText("main.c3", """
			module main;
			fn void run()
			{
				other::<caret>Foo(<int>) value;
			}
			""");
		myFixture.enableInspections(new LocalInspectionTool[]{new ImportModuleInspection()});

		myFixture.doHighlighting(HighlightSeverity.ERROR);
		myFixture.launchAction(myFixture.findSingleIntention("Add import other"));

		String result = myFixture.getEditor().getDocument().getText();
		assertTrue("The quick-fix should add the module import: " + result, result.contains("import other;"));
		assertTrue("The quick-fix should shorten the qualified generic type: " + result,
			result.contains("Foo(<int>) value;"));
	}

	public void testQualifiedGenericTypeDoesNotSuggestAnUnrelatedImport()
	{
		myFixture.addFileToProject("other.c3", """
			module other <Type>;
			struct Foo { Type value; }
			""");
		myFixture.configureByText("main.c3", """
			module main;
			fn void run()
			{
				missing::Foo(<int>) value;
			}
			""");
		myFixture.enableInspections(new LocalInspectionTool[]{new ImportModuleInspection()});

		List<HighlightInfo> errors = myFixture.doHighlighting(HighlightSeverity.ERROR);
		assertFalse("An unrelated type must not produce an import suggestion: " + errors,
			errors.stream().anyMatch(error -> error.getDescription() != null
				&& error.getDescription().contains("Import other")));
	}

	public void testGenericImportFixPreservesQualifierWhenSuffixIsAmbiguous()
	{
		myFixture.addFileToProject("first.c3", """
			module first::sub <Type>;
			struct Foo { Type value; }
			""");
		myFixture.addFileToProject("second.c3", """
			module second::sub <Type>;
			struct Foo { Type value; }
			""");
		myFixture.configureByText("main.c3", """
			module main;
			import first::sub;
			fn void run()
			{
				second::sub::<caret>Foo(<int>) value;
			}
			""");
		myFixture.enableInspections(new LocalInspectionTool[]{new ImportModuleInspection()});

		myFixture.doHighlighting(HighlightSeverity.ERROR);
		myFixture.launchAction(myFixture.findSingleIntention("Add import second::sub"));

		String result = myFixture.getEditor().getDocument().getText();
		assertTrue("The quick-fix should keep the reference fully qualified: " + result,
			result.contains("second::sub::Foo(<int>) value;"));
	}

	public void testGenericImportFixShortensWhenOtherImportsAreUnrelated()
	{
		myFixture.addFileToProject("util.c3", """
			module util;
			fn void helper() {}
			""");
		myFixture.addFileToProject("second.c3", """
			module second::sub <Type>;
			struct Foo { Type value; }
			""");
		myFixture.configureByText("main.c3", """
			module main;
			import util;
			fn void run()
			{
				second::sub::<caret>Foo(<int>) value;
			}
			""");
		myFixture.enableInspections(new LocalInspectionTool[]{new ImportModuleInspection()});

		myFixture.doHighlighting(HighlightSeverity.ERROR);
		myFixture.launchAction(myFixture.findSingleIntention("Add import second::sub"));

		String result = myFixture.getEditor().getDocument().getText();
		assertTrue("The quick-fix should add the module import: " + result,
			result.contains("import util, second::sub;"));
		assertTrue("An unrelated import must not block shortening: " + result,
			result.contains("sub::Foo(<int>) value;"));
		assertFalse("The qualifier should be shortened: " + result,
			result.contains("second::sub::Foo"));
	}

	public void testGenericImportFixPreservesQualifierWhenImportCoversSameSuffix()
	{
		myFixture.addFileToProject("first.c3", """
			module first;
			fn void helper() {}
			""");
		myFixture.addFileToProject("first_sub.c3", """
			module first::sub <Type>;
			struct Foo { Type value; }
			""");
		myFixture.addFileToProject("second.c3", """
			module second::sub <Type>;
			struct Foo { Type value; }
			""");
		myFixture.configureByText("main.c3", """
			module main;
			import first;
			fn void run()
			{
				second::sub::<caret>Foo(<int>) value;
			}
			""");
		myFixture.enableInspections(new LocalInspectionTool[]{new ImportModuleInspection()});

		myFixture.doHighlighting(HighlightSeverity.ERROR);
		myFixture.launchAction(myFixture.findSingleIntention("Add import second::sub"));

		String result = myFixture.getEditor().getDocument().getText();
		assertTrue("The quick-fix should add the module import: " + result,
			result.contains("import first, second::sub;"));
		assertTrue("`import first` covers first::sub, so `sub::` would be ambiguous: " + result,
			result.contains("second::sub::Foo(<int>) value;"));
	}

	public void testGenericImportFixShortensWhenClashingSubmoduleIsNotImported()
	{
		myFixture.addFileToProject("first.c3", """
			module first;
			fn void helper() {}
			""");
		myFixture.addFileToProject("first_sub.c3", """
			module first::sub <Type>;
			struct Foo { Type value; }
			""");
		myFixture.addFileToProject("second.c3", """
			module second::sub <Type>;
			struct Foo { Type value; }
			""");
		myFixture.configureByText("main.c3", """
			module main;
			import first @norecurse;
			fn void run()
			{
				second::sub::<caret>Foo(<int>) value;
			}
			""");
		myFixture.enableInspections(new LocalInspectionTool[]{new ImportModuleInspection()});

		myFixture.doHighlighting(HighlightSeverity.ERROR);
		myFixture.launchAction(myFixture.findSingleIntention("Add import second::sub"));

		String result = myFixture.getEditor().getDocument().getText();
		assertTrue("The quick-fix should add the module import: " + result,
			result.contains("second::sub;"));
		assertFalse("`import first @norecurse` does not import first::sub, so `sub::` is unambiguous: " + result,
			result.contains("second::sub::Foo"));
	}

	public void testGenericImportFixPreservesQualifierWhenCurrentModuleSuffixClashes()
	{
		myFixture.addFileToProject("second.c3", """
			module second::sub <Type>;
			struct Foo { Type value; }
			""");
		myFixture.configureByText("main.c3", """
			module app::sub;
			fn void run()
			{
				second::sub::<caret>Foo(<int>) value;
			}
			""");
		myFixture.enableInspections(new LocalInspectionTool[]{new ImportModuleInspection()});

		myFixture.doHighlighting(HighlightSeverity.ERROR);
		myFixture.launchAction(myFixture.findSingleIntention("Add import second::sub"));

		String result = myFixture.getEditor().getDocument().getText();
		assertTrue("The quick-fix should still add the module import: " + result,
			result.contains("import second::sub;"));
		assertTrue("A clash with the current module's suffix should keep the full path: " + result,
			result.contains("second::sub::Foo(<int>) value;"));
	}
}
