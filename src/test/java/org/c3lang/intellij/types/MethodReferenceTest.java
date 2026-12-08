package org.c3lang.intellij.types;

import com.intellij.codeInsight.daemon.impl.HighlightInfo;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiReference;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.c3lang.intellij.psi.C3FuncDef;

import java.util.ArrayList;
import java.util.List;

public class MethodReferenceTest extends BasePlatformTestCase
{
    private static final String CODE = """
        module test;
        interface Logger
        {
        \tfn void log(int priority, String fmt);
        }
        struct NullLogger (Logger)
        {
        \tvoid* dummy;
        }
        fn void NullLogger.log(&self, int priority, String fmt) @dynamic {}
        struct StderrLogger (Logger) @feat(LIBC)
        {
        \tvoid* dummy;
        }
        fn void StderrLogger.log(&self, int priority, String fmt) @dynamic @feat(LIBC) {}
        alias LogFn = fn void(void*, int priority, String fmt);
        LogFn current_logfn = env::LIBC ??? (LogFn)&StderrLogger.%s : (LogFn)&NullLogger.log;
        fn void main()
        {
        \tLogFn c = (LogFn)&NullLogger.log;
        \tStderrLogger s;
        \ts.log(1, "x");
        }
        """;

    public void testTypeMethodReferenceHasNoCastError()
    {
        myFixture.configureByText("main.c3", CODE.formatted("log"));
        List<String> errors = new ArrayList<>();
        for (HighlightInfo info : myFixture.doHighlighting())
        {
            if (info.getSeverity() == HighlightSeverity.ERROR) errors.add(info.getText() + ": " + info.getDescription());
        }
        assertEmpty(errors);
    }

    public void testTypeMethodReferenceResolvesToTheMethod()
    {
        myFixture.configureByText("main.c3", CODE.formatted("l<caret>og"));
        PsiReference reference = myFixture.getReferenceAtCaretPositionWithAssertion();
        PsiElement resolved = reference.resolve();
        assertTrue("Expected the method, got: " + resolved, resolved instanceof C3FuncDef);
        assertEquals("test::StderrLogger.log", ((C3FuncDef) resolved).getFqName().getFullName());
    }
}
