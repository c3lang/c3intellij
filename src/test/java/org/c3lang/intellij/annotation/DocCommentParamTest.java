package org.c3lang.intellij.annotation;

import com.intellij.codeInsight.daemon.impl.HighlightInfo;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class DocCommentParamTest extends BasePlatformTestCase
{
    public void testInterfaceMethodParamsAreKnown()
    {
        myFixture.configureByText("main.c3", """
            module test;
            interface Logger
            {
            \t<*
            \t Handle a message.

            \t @param priority : "The severity"
            \t @param fmt : "The format string"
            \t @param args : "The arguments"
            \t*>
            \tfn void log(int priority, String fmt, any[] args);
            }
            """);
        assertEmpty(describe(paramErrors()), paramErrors());
    }

    public void testInterfaceMethodUnknownParamIsError()
    {
        myFixture.configureByText("main.c3", """
            module test;
            interface Logger
            {
            \t<*
            \t @param nope : "Not a parameter"
            \t*>
            \tfn void log(int priority);
            }
            """);
        assertEquals(describe(paramErrors()), 1, paramErrors().size());
    }

    public void testFunctionAndMacroParams()
    {
        myFixture.configureByText("main.c3", """
            module test;
            <*
             @param a : "first"
             @param missing : "not there"
            *>
            fn void f(int a) {}

            <*
             @param fmt : "format"
             @param category : "category"
            *>
            macro void verbose(String fmt, ..., int category = 0) {}

            <*
             @param x : "value"
            *>
            extern fn void ext(int x);
            """);
        List<HighlightInfo> errors = paramErrors();
        assertEquals(describe(errors), 1, errors.size());
        assertTrue(describe(errors), errors.get(0).getDescription().contains("'missing'"));
    }

    private @NotNull List<HighlightInfo> paramErrors()
    {
        List<HighlightInfo> result = new ArrayList<>();
        for (HighlightInfo info : myFixture.doHighlighting())
        {
            if (info.getSeverity() == HighlightSeverity.ERROR
                && info.getDescription() != null
                && info.getDescription().contains("There is no argument named"))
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
