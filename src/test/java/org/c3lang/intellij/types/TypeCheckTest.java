package org.c3lang.intellij.types;

import com.intellij.codeInsight.daemon.impl.HighlightInfo;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class TypeCheckTest extends BasePlatformTestCase
{
    public void testStringIntoUintIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                uint x = "s";
            }
            """), "Cannot assign 'String' to 'uint'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testNegativeIntoUintIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                uint x = -1;
            }
            """), "does not fit in type 'uint'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testIntLiteralIntoUintOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                uint x = 5;
                uint y = 300 + 200;
            }
            """);
    }

    public void testFloatIntoIntIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                int x = 2.0;
            }
            """), "Cannot assign");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testIntIntoFloatOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                double d = 5;
                float f = 1.5;
            }
            """);
    }

    public void testHexadecimalIntegerWithEIsNotFloat()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                uint value = 0xE0;
            }
            """);
    }

    public void testFloatArithmeticWithIntegerOperandStaysFloat()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                float p = 1.0f;
                float s = p / 4;
            }
            """);
    }

    public void testFloatTimesDoubleLiteralNarrowsToFloat()
    {
        // math.c3: `_frexpf(x * 0x1p64, e)` with a float `x`. The literal
        // converts to float, so the whole expression may narrow to float.
        assertNoTypeErrors("""
            module test;
            fn float _frexpf(float x, int* e) => x;
            fn float frexp(float x, int* e)
            {
                x = _frexpf(x * 0x1p64, e);
                float y = 2.5 * x + 1.0;
                return x * 0.5;
            }
            """);
    }

    public void testFloatTimesDoubleVariableStaysDouble()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo(float x, double d)
            {
                float r = x * d;
            }
            """), "Cannot assign 'double' to 'float'.");
        assertEquals("A double variable operand cannot narrow, got: " + errors, 1, errors.size());
    }

    public void testFloat128ArithmeticKeepsWidestOperandPrecision()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo(float128 wide)
            {
                double narrowed = wide + 1;
                float128 preserved = wide + 1;
            }
            """), "Cannot assign 'float128' to 'double'.");
        assertEquals("Expected one narrowing error, got: " + errors, 1, errors.size());
    }

    public void testMixed16BitFloatArithmeticPromotesToCommonType()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo(float16 narrow, bfloat16 brain)
            {
                float common = narrow + brain;
                int invalid = narrow + brain;
            }
            """), "Cannot assign 'float' to 'int'.");
        assertEquals("Expected one error for the floating result assigned to int, got: " + errors,
            1, errors.size());
    }

    public void testNarrowFloatArithmeticPromotesToFloat()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo(float16 narrow, int count)
            {
                float same = narrow + narrow;
                float mixed = narrow + count;
                float16 invalid = narrow + narrow;
            }
            """), "Cannot assign 'float' to 'float16'.");
        assertEquals("Expected one narrowing error, got: " + errors, 1, errors.size());
    }

    public void testStringLiteralIntoStringOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                String s = "hi";
            }
            """);
    }

    public void testAssignmentIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                uint x;
                x = "s";
            }
            """), "Cannot assign 'String' to 'uint'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testCompoundAssignmentOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                uint x = 5;
                x += 1;
            }
            """);
    }

    public void testReturnWrongTypeIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn uint foo()
            {
                return "s";
            }
            """), "Cannot return 'String' from function returning 'uint'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testBareReturnIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn uint foo()
            {
                return;
            }
            """), "Expected to return a value of type 'uint'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testReturnValueInVoidIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                return 1;
            }
            """), "Cannot return a value from a void function.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testReturnVoidCallInVoidOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void inner(int x)
            {
            }
            fn void outer()
            {
                return inner(1);
            }
            """);
    }

    public void testReturnOptionalInVoidIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn int? maybe();
            fn void foo()
            {
                return maybe();
            }
            """), "Cannot return a value from a void function.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testMissingReturnIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn uint foo()
            {
                int x = 1;
            }
            """), "Missing return of type 'uint' in function 'foo'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testCorrectReturnsOk()
    {
        assertNoTypeErrors("""
            module test;
            fn uint foo(uint x)
            {
                if (x == 1)
                {
                    return 1;
                }
                return x;
            }
            fn void bar()
            {
                return;
            }
            """);
    }

    public void testInfiniteLoopSkipsMissingReturn()
    {
        assertNoTypeErrors("""
            module test;
            fn uint foo()
            {
                while (true) {}
            }
            """);
    }

    public void testNoreturnCallSkipsMissingReturn()
    {
        assertNoTypeErrors("""
            module test;
            struct JmpBuf { int x; }
            macro void unreachable(String message) @noreturn
            {
            }
            fn int setjmp(JmpBuf* buffer)
            {
                unreachable("setjmp unavailable");
            }
            """);
    }

    public void testNoreturnFunctionNeedsNoReturn()
    {
        assertNoTypeErrors("""
            module test;
            fn int fatal(int code) @noreturn
            {
                int x = code;
            }
            """);
    }

    public void testIfElseNoreturnSkipsMissingReturn()
    {
        assertNoTypeErrors("""
            module test;
            macro void unreachable(String message) @noreturn
            {
            }
            fn int foo(int x)
            {
                if (x > 0)
                {
                    unreachable("positive");
                }
                else
                {
                    unreachable("negative");
                }
            }
            """);
    }

    public void testIfWithoutElseStillNeedsReturn()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            macro void unreachable(String message) @noreturn
            {
            }
            fn int foo(int x)
            {
                if (x > 0)
                {
                    unreachable("positive");
                }
            }
            """), "Missing return of type 'int' in function 'foo'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testCastSuppressesError()
    {
        assertNoTypeErrors("""
            module test;
            fn uint foo(String s)
            {
                uint y = (uint)s;
                return y;
            }
            """);
    }

    public void testWideningOkNarrowingError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo(int a, long b)
            {
                long x = a;
                int y = b;
            }
            """), "Cannot assign 'long' to 'int'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testIntToUszWideningOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void take(usz elements) {}
            fn void foo(int len)
            {
                take(len);
                usz u = len;
            }
            """);
    }

    public void testUszToSzSameWidthError()
    {
        // C3 0.8 removed implicit signed <-> unsigned conversions (`isz` was
        // renamed to `sz`): same-width `usz` -> `sz` needs an explicit cast.
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo(usz u, sz s)
            {
                sz a = u;
                usz b = s;
            }
            """), "Cannot assign");
        assertEquals("Expected two errors, got: " + errors, 2, errors.size());
    }

    public void testSzLongSameTypeOk()
    {
        // `sz` is `long`: assignments between them are fine.
        assertNoTypeErrors("""
            module test;
            fn void foo(sz s, long l)
            {
                long a = s;
                sz b = l;
            }
            """);
    }

    public void testUintMemberToUszOk()
    {
        assertNoTypeErrors("""
            module test;
            struct Entry
            {
                uint count;
            }
            fn void take(usz elements) {}
            fn void foo(Entry* e)
            {
                take(e.count);
                usz u = e.count;
            }
            """);
    }

    public void testCharToIntWideningOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo(char c)
            {
                int x = c;
                uint u = c;
            }
            """);
    }

    public void testNarrowingStillError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo(usz u, int i)
            {
                uint x = u;
                char c = i;
            }
            """), "Cannot assign");
        assertEquals("Expected two errors, got: " + errors, 2, errors.size());
    }

    public void testCallReturnTypeOk()
    {
        assertNoTypeErrors("""
            module test;
            fn uint get();
            fn void foo()
            {
                uint x = get();
            }
            """);
    }

    public void testCallReturnTypeMismatchIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn String name();
            fn void foo()
            {
                uint x = name();
            }
            """), "Cannot assign 'String' to 'uint'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testNullPointerOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                int* p = null;
            }
            """);
    }

    public void testNullIntoIntIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                int x = null;
            }
            """), "Cannot assign");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testBoolCompareReturnOk()
    {
        assertNoTypeErrors("""
            module test;
            fn bool foo(uint x)
            {
                return x == 1;
            }
            """);
    }

    public void testBoolIntoIntIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                int x = true;
            }
            """), "Cannot assign");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testStructFieldAssignmentIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            struct Person
            {
                uint age;
            }
            fn void foo()
            {
                Person p;
                p.age = "s";
            }
            """), "Cannot assign 'String' to 'uint'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testStructValueAssignmentOk()
    {
        assertNoTypeErrors("""
            module test;
            struct Baz
            {
                int x;
            }
            fn void foo()
            {
                Baz b;
                Baz b2 = b;
            }
            """);
    }

    public void testShortEnumConstantDoesNotMatchLongerNameSuffix()
    {
        // `AT` must not resolve to std::core::types::TypeKind.FLOAT.
        assertNoTypeErrors("""
            module test;
            enum Instruction { AT, OFFSET }
            struct Decl { Instruction instr; }
            fn void f(Decl* decl)
            {
                switch (decl.instr)
                {
                    case AT:
                        decl.instr = OFFSET;
                    case OFFSET:
                        decl.instr = AT;
                }
                Instruction i = AT;
            }
            """);
    }

    public void testSharedEnumConstantNameUsesExpectedType()
    {
        // Both enums have AT: the left side / switch value picks the enum.
        assertNoTypeErrors("""
            module test;
            enum Instruction { AT, OFFSET }
            enum Place { HOME, AT }
            struct Decl { Instruction instr; Place place; }
            fn void f(Decl* decl)
            {
                switch (decl.instr)
                {
                    case AT:
                        decl.instr = OFFSET;
                    case OFFSET:
                        decl.instr = AT;
                }
                switch (decl.place)
                {
                    case AT:
                        decl.place = HOME;
                    default:
                        decl.place = AT;
                }
                Instruction i = AT;
                Place p = AT;
                bool b = decl.instr == AT;
                bool c = decl.place != AT;
            }
            """);
    }

    public void testConstsetConstantUsesExpectedType()
    {
        // gfx.c3: `return NULL;` in a function returning a constset, while an
        // enum elsewhere also has NULL. Arguments pick the parameter's type.
        assertNoErrors("""
            module test;
            enum TokenType { NULL, NUMBER }
            constset Key : inline char { NULL = 0, ESCAPE = 27 }
            enum Cursor { NORMAL, HAND }
            enum Mode { NORMAL, FAST }
            fn Key key_from(uint code)
            {
                if (code > 10) return NULL;
                return ESCAPE;
            }
            fn void set_cursor(Cursor c) {}
            fn void main()
            {
                set_cursor(NORMAL);
                Key k = NULL;
                TokenType t = NULL;
            }
            """);
    }

    public void testNamedParameterAfterTypedVaarg()
    {
        // os::dlopen_any(ZString... names, DylibOpenOptions opts = {}):
        // positional arguments all go to the vaarg; `opts` is named-only.
        assertNoErrors("""
            module test;
            bitstruct Opts : int { bool global_symbols; bool safe_search; }
            typedef Handle = void*;
            fn Handle? dlopen_any(ZString... names, Opts opts = {}) => null;
            fn void main()
            {
                Handle? h = dlopen_any("a", "b", "c", opts: { .global_symbols, .safe_search });
                Handle? h2 = dlopen_any("a", "b");
            }
            """);
    }

    public void testWeakAliasOk()
    {
        assertNoErrors("""
            module test;
            alias Vec2 @weak = float[<2>];
            typedef Id @weak = int;
            enum Mode @weak { ON, OFF }
            """);
    }

    public void testZStringCastsToCharAliasPointer()
    {
        // os.c3: `(Win32_LPCSTR)name` with Win32_LPCSTR = CChar*, where CChar
        // is a compile-time ternary alias.
        assertNoErrors("""
            module test;
            alias CCh = $$C_CHAR_IS_SIGNED ??? ichar : char;
            alias Win_Cchar = CCh;
            alias Win_Lpcstr = Win_Cchar*;
            fn void* get(void* h, Win_Lpcstr name) => null;
            fn void* sym(ZString name)
            {
                return get(null, (Win_Lpcstr)name);
            }
            """);
    }

    public void testTernaryFloatAliasCastsToInt()
    {
        // gfx_macos.c3: `(int)point.x` with CGFloat = ARCH_64_BIT ??? double : float.
        assertNoErrors("""
            module test;
            alias CGFloat = env::ARCH_64_BIT ??? double : float;
            struct CGPoint { CGFloat x; CGFloat y; }
            fn int[<2>] mouse(CGPoint point)
            {
                return { (int)point.x, (int)point.y };
            }
            """);
    }

    public void testFixedLengthSplatFillsSlots()
    {
        // gfx_macos.c3: `...size` with GfxSize = int[<2>] fills `w` and `h`.
        assertNoErrors("""
            module test;
            alias Size = int[<2>];
            enum Format { RGBA8, BGRA8 }
            fn void copy(char* dst, int w, int h, Format dst_format, char* src, Format src_format, void* func) {}
            fn void* image(int w, int h, void* rep = null) => null;
            fn void main(Size size, char* data, Format format)
            {
                int[2] arr = { 1, 2 };
                copy(data, ...size, RGBA8, data, format, null);
                void* img = image(...size, data);
                void* img2 = image(...arr);
            }
            """);
    }

    public void testFunctionPointerAliasAcceptsNullAndVoidPointerCast()
    {
        // gfx_macos.c3: `null` for a fn-alias parameter, `(Proc)void_ptr`.
        assertNoErrors("""
            module test;
            alias ConvertFn = fn void(char* dst, char* src, sz count);
            alias CreateProc = fn int(void* instance, void* info);
            fn void copy(char* dst, ConvertFn func) {}
            fn void main(char* data, void* sym)
            {
                copy(data, null);
                ConvertFn f = null;
                CreateProc proc = (CreateProc)sym;
            }
            """);
    }

    public void testInlineConstsetOverTernaryAliasPassesToBacking()
    {
        // gfx_macos.c3: NSOpenGLContextParameter is `inline NSInteger`, and
        // NSInteger is `ARCH_64_BIT ??? long : int`.
        assertNoErrors("""
            module test;
            alias NSInteger = env::ARCH_64_BIT ??? long : int;
            constset ContextParameter : inline NSInteger { SWAP_INTERVAL = 222, SURFACE_OPACITY = 236 }
            fn void set_values(void* context, int* vals, NSInteger param) {}
            fn void main(int interval)
            {
                set_values(null, &interval, ContextParameter.SWAP_INTERVAL);
            }
            """);
    }

    public void testTypedIntegerConstantNarrowsWhenItFits()
    {
        // gfx_macos.c3: `const uint UC_KEY_ACTION_DOWN = 0;` to a `ushort`.
        assertNoErrors("""
            module test;
            const uint ACTION_DOWN = 0;
            const uint NO_DEAD_KEYS_BIT = 0;
            const uint NO_DEAD_KEYS_MASK = 1 << NO_DEAD_KEYS_BIT;
            fn int translate(ushort action, uint opts) => 0;
            fn void main()
            {
                int s = translate(ACTION_DOWN, NO_DEAD_KEYS_MASK);
                ushort u = ACTION_DOWN;
            }
            """);
    }

    public void testCatchNarrowedArgumentKeepsCallPlain()
    {
        // gfx_macos.c3: `win` is narrowed by `if (catch win) return false;`,
        // so `drop(win, ...)` returns a plain bool.
        assertNoErrors("""
            module test;
            struct Win { int x; }
            fn Win*? fetch() => null;
            fn bool drop(Win* win, int t) => true;
            fn bool perform()
            {
                Win*? win = fetch();
                if (catch win) return false;
                if (win.x > 0) return drop(win, 1);
                return drop(win, 2);
            }
            """);
    }

    public void testGenericModuleParamTypeIsNotCheckedAgainstOtherType()
    {
        // gfx_macos.c3: `stack.push_all({...})` on FixedList{int, 40}, with
        // `fn void FixedList.push_all(&self, Type[] array)`. A type that is
        // also named `Type` elsewhere must not be used for the check.
        myFixture.addFileToProject("other.c3", """
            module other;
            struct Type { int a; }
            """);
        myFixture.addFileToProject("fixedlist.c3", """
            module test::fixedlist <Type, MAX_SIZE>;
            struct FixedList { Type[MAX_SIZE] entries; sz size; }
            fn void FixedList.push_all(&self, Type[] array) {}
            fn void FixedList.push(&self, Type value) {}
            """);
        assertNoErrors("""
            module test;
            import test::fixedlist, other;
            constset Attr : inline int { COLOR_SIZE = 8, ALPHA_SIZE = 11 }
            fn void main(int bits)
            {
                FixedList{int, 40} stack;
                stack.push_all({ Attr.COLOR_SIZE, bits, Attr.ALPHA_SIZE, 8 });
                stack.push(bits);
            }
            """);
    }

    public void testScalarCastToVectorOk()
    {
        assertNoErrors("""
            module test;
            struct Settings { int[<4>] rgba_size; }
            fn void main()
            {
                Settings s = { .rgba_size = (int[<4>])8 };
                float[<2>] f = (float[<2>])1.5;
            }
            """);
    }

    public void testGlobalFromOtherFileHasFieldTypes()
    {
        // gfx.c3: `_gfx.root = null;` with `_gfx` declared in another file.
        myFixture.addFileToProject("state.c3", """
            module test;
            struct Node { int x; }
            struct Context { Node* root; }
            Context _ctx;
            """);
        assertNoErrors("""
            module test;
            fn void reset()
            {
                _ctx.root = null;
            }
            """);
    }

    public void testTypelessMethodReceiverFieldChain()
    {
        // gfx.c3: `win.internal.flags` where `win` is the typeless `&win`
        // receiver and several structs have `internal` and `flags` fields.
        assertNoErrors("""
            module test;
            struct WindowFlags { bool resizable; }
            struct OtherFlags { int bits; }
            struct WindowInternal { WindowFlags flags; }
            struct OtherInternal { OtherFlags flags; }
            struct Window { WindowInternal internal; }
            struct Other { OtherInternal internal; }
            fn void set_flags(Window* w, WindowFlags flags, WindowFlags old) {}
            fn void Window.apply(&win, WindowFlags flags)
            {
                set_flags(win, flags, win.internal.flags);
            }
            """);
    }

    public void testEnumAccessOk()
    {
        assertNoTypeErrors("""
            module test;
            enum Color
            {
                RED,
                GREEN,
            }
            fn void foo()
            {
                Color c = Color.RED;
            }
            """);
    }

    public void testEnumIntoUintIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            enum Color
            {
                RED,
                GREEN,
            }
            fn void foo()
            {
                uint u = Color.RED;
            }
            """), "Cannot assign");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testCharLiteralOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                char c = 'a';
                uint u = 'a';
            }
            """);
    }

    public void testAnyAcceptsAnything()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                any x = 5;
                any y = "s";
                any z = x;
            }
            """);
    }

    public void testAddressOfTemporaryOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void va_variants_explicit(any... args) {}
            fn void foo()
            {
                int x = 1;
                any v = &x;
                va_variants_explicit(&&1, &x, v);
            }
            """);
    }

    public void testArrowOperatorIsError()
    {
        myFixture.configureByText("main.c3", """
            module test;
            struct Foo { int x; }
            fn void f()
            {
                Foo* fp;
                fp->x = 1;
            }
            """);

        List<HighlightInfo> infos = myFixture.doHighlighting();
        boolean found = infos.stream().anyMatch(info ->
            info.getSeverity() == HighlightSeverity.ERROR
                && info.getDescription() != null
                && info.getDescription().contains("->"));
        assertTrue("Expected a parse error mentioning '->', got: " + infos, found);

        // The dot syntax must work for both values and pointers.
        assertNoTypeErrors("""
            module test;
            struct Foo { int x; }
            fn void f()
            {
                Foo f2;
                f2.x = 1;
                Foo* fp = &f2;
                fp.x = 2;
                int y = fp.x;
            }
            """);
    }

    public void testMacroWithoutAtPrefixIsWarning()
    {
        myFixture.configureByText("main.c3", """
            module test;
            macro void badswap(a, b)
            {
                var temp = a;
            }
            macro void swap2(#x)
            {
            }
            struct Map { int x; }
            macro Map* Map.init_with(&self, int a, ..., int capacity = 16)
            {
                return self;
            }
            macro void typed_expr(int #x)
            {
            }
            """);

        List<HighlightInfo> infos = myFixture.doHighlighting();
        List<String> warnings = new ArrayList<>();
        for (HighlightInfo info : infos)
        {
            if (info.getSeverity() == HighlightSeverity.WARNING && info.getDescription() != null
                && info.getDescription().contains("should have a name starting with '@'"))
            {
                warnings.add(info.getDescription());
            }
        }
        assertEquals("Only the #expr macros warn, not the &self method macro, got: " + warnings, 2, warnings.size());
        assertTrue(warnings.stream().anyMatch(w -> w.contains("'swap2'")));
        assertTrue(warnings.stream().anyMatch(w -> w.contains("'typed_expr'")));
    }

    public void testAliasOk()
    {
        assertNoTypeErrors("""
            module test;
            alias CharPtr = char*;
            fn void foo()
            {
                CharPtr p = null;
                char* q = p;
                CharPtr r = q;
            }
            """);
    }

    public void testAliasMismatchReportsUnderlyingType()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            alias Numbers = int[10];
            fn void foo()
            {
                Numbers n = "s";
            }
            """), "Cannot assign 'String' to 'int[10]'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testTypedefLiteralOk()
    {
        assertNoTypeErrors("""
            module test;
            typedef Foo = int;
            fn void foo()
            {
                Foo f = 0;
            }
            """);
    }

    public void testTypedefNonLiteralIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            typedef Foo = int;
            fn void foo(int i)
            {
                Foo f = i;
            }
            """), "Cannot assign 'int' to 'Foo'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testInlineTypedefConvertsToBase()
    {
        assertNoTypeErrors("""
            module test;
            typedef ZString = inline char*;
            fn void foo(ZString z)
            {
                char* p = z;
            }
            """);
    }

    public void testVectorInitOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                int[<2>] c = { 23, 11 };
            }
            """);
    }

    public void testVectorInitElementMismatchIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                int[<2>] c = { 1, "s" };
            }
            """), "Cannot assign 'String' to 'int[<2>]'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testVectorInitCountMismatchIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                int[<2>] c = { 1, 2, 3 };
            }
            """), "Expected 2 elements for type 'int[<2>]' but got 3.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testVectorScalarWideningOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                int[<2>] d = { 21, 14 };
                int[<2>] e = d / 7;
                int[<2>] f = 4;
            }
            """);
    }

    public void testVectorArithmeticOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                int[<2>] a = { 23, 11 };
                int[<2>] b = { 2, 1 };
                int[<2>] c = a * b;
            }
            """);
    }

    public void testVectorIntoScalarIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                int[<2>] v = { 1, 2 };
                int x = v;
            }
            """), "Cannot assign");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testSliceConversionsOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void test()
            {
                int[4] arr = { 1, 2, 3, 4 };
                int[4]* ptr = &arr;
                int[] slice1 = &arr;
                int[] slice2 = ptr;
                int[] slice3 = slice1;
                int* int_ptr = slice1;
            }
            """);
    }

    public void testArrayDoesNotDecayOk()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void test()
            {
                int[3] x = { 1, 2, 3 };
                int[] s = x;
            }
            """), "Cannot assign");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testArrayPointerNeedsCastIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void test()
            {
                int* p;
                int[4]* ap = p;
            }
            """), "Cannot assign");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testWildcardArrayInitOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                int[*] b = { 4, 5, 6 };
            }
            """);
    }

    public void testVoidPointerWildcardOk()
    {
        assertNoTypeErrors("""
            module test;
            fn void take(void* ptr) {}
            fn void foo()
            {
                int x = 1;
                int* p = &x;
                int[4] arr = { 1, 2, 3, 4 };
                int[4]* ap = &arr;
                int[] s = &arr;
                take(p);
                take(ap);
                take(s);
                take(&arr);
                take(&x);
                take(null);
            }
            """);
    }

    public void testVoidPointerMemberSliceOk()
    {
        assertNoTypeErrors("""
            module test;
            struct Tf
            {
                int[] a;
            }
            fn void methodTest(void* ptr) {}
            fn void foo()
            {
                Tf tf;
                methodTest(tf.a);
                int[] s = tf.a;
            }
            """);
    }

    public void testVoidPointerRejectsValues()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void take(void* ptr) {}
            fn void foo()
            {
                int x = 1;
                int[4] arr = { 1, 2, 3, 4 };
                take(x);
                take(arr);
            }
            """), "Cannot pass");
        assertEquals("Expected two errors, got: " + errors, 2, errors.size());
    }

    public void testVoidPointerThroughTypedefOk()
    {
        assertNoTypeErrors("""
            module test;
            alias Vp = void*;
            typedef Vp2 = void*;
            fn void foo()
            {
                void* pr;
                int* pr_i = pr;
                char* pr_c = (void*)pr_i;
                Vp v;
                int* a = v;
                Vp2 w;
                int* b = w;
                Vp2 back = pr_i;
                Vp2 n = null;
            }
            """);
    }

    public void testPointerToPointerNeedsCast()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                void* pr;
                int* pr_i = pr;
                char* pr_c = pr_i;
            }
            """), "Cannot assign 'int*' to 'char*'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testIntIntoTypedefVoidPointerIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            typedef Vp2 = void*;
            fn void foo()
            {
                Vp2 x = 5;
            }
            """), "Cannot assign");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testStructPointerToInterfaceOk()
    {
        assertNoTypeErrors("""
            module test;
            interface OutStream
            {
            }
            struct File (OutStream)
            {
                int x;
            }
            fn File* stderr();
            fn void foo()
            {
                OutStream stream = stderr();
                File f;
                OutStream s2 = &f;
            }
            """);
    }

    public void testUnrelatedPointerToInterfaceIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            interface OutStream
            {
            }
            struct Other
            {
                int x;
            }
            fn Other* make();
            fn void foo()
            {
                OutStream s = make();
            }
            """), "Cannot assign 'Other*' to 'OutStream'.");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testOptionalCastLiftsToOptional()
    {
        assertNoTypeErrors("""
            module test;
            faultdef SEEK_FAIL;
            fn long? native_ftell(int file)
            {
                return -1;
            }
            fn usz? seeker(int file)
            {
                return (usz)native_ftell(file);
            }
            """);
    }

    public void testOptionalCastToPlainIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn long? maybe();
            fn void foo()
            {
                usz x = (usz)maybe();
            }
            """), "Cannot assign 'usz?' to 'usz'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testLiftedCastResultIsOptional()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn long? maybe();
            fn void foo()
            {
                usz x = (usz)maybe();
            }
            """), "Cannot assign 'usz?' to 'usz'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    private @NotNull List<HighlightInfo> check(@NotNull String code)
    {
        myFixture.configureByText("main.c3", code);
        return myFixture.doHighlighting();
    }

    public void testOptionalNarrowedAfterCatchAndFalsyGuardOk()
    {
        // Mirrors copy_through_buffer: `if (catch err = len)` with an
        // exhaustive early-exit body narrows `len` to plain `usz` afterwards.
        // (`if (!len)` on an Optional is rejected by c3c itself, so the only
        // narrowing guard here is the catch.)
        assertNoTypeErrors("""
            module test;
            fn usz? read_it();
            fn void foo()
            {
                usz total;
                usz? len = read_it();
                if (catch err = len)
                {
                    return;
                }
                total += len;
            }
            """);
    }

    public void testCatchFallthroughDoesNotNarrow()
    {
        // The catch body falls through: `len` may still be faulty afterwards.
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn usz? read_it();
            fn void foo()
            {
                usz total;
                usz? len = read_it();
                if (catch err = len)
                {
                }
                total += len;
            }
            """), "Cannot assign 'usz?' to 'usz'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testCatchConditionalReturnDoesNotNarrow()
    {
        // Only one path leaves: the fault may still flow past the if.
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn usz? read_it();
            fn void foo()
            {
                usz total;
                usz? len = read_it();
                bool cond = true;
                if (catch err = len)
                {
                    if (cond) return;
                }
                total += len;
            }
            """), "Cannot assign 'usz?' to 'usz'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testCatchExhaustiveBranchesNarrow()
    {
        // Every path through nested if/else and switch leaves the scope.
        assertNoTypeErrors("""
            module test;
            faultdef MYERR;
            fn usz? read_it();
            fn void foo()
            {
                usz total;
                usz? len = read_it();
                bool cond = true;
                if (catch err = len)
                {
                    if (cond)
                    {
                        return;
                    }
                    else
                    {
                        return;
                    }
                }
                total += len;
                usz? len2 = read_it();
                if (catch err2 = len2)
                {
                    switch (err2)
                    {
                        default:
                            return;
                    }
                }
                total += len2;
            }
            """);
    }

    public void testCatchInnerLoopBreakDoesNotNarrow()
    {
        // The break targets the inner loop: control rejoins the catch body.
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn usz? read_it();
            fn void foo()
            {
                usz total;
                usz? len = read_it();
                while (true)
                {
                    if (catch err = len)
                    {
                        while (true)
                        {
                            break;
                        }
                    }
                    total += len;
                }
            }
            """), "Cannot assign 'usz?' to 'usz'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testCatchBindingHasFaultType()
    {
        // The bound name is a `fault` visible in the body: comparisons and
        // `~`-rewrap behave, and faults flow into fault parameters.
        assertNoTypeErrors("""
            module test;
            faultdef MYERR;
            fn usz? read_it();
            fn void take_fault(fault e)
            {
            }
            fn usz? foo()
            {
                usz? len = read_it();
                if (catch err = len)
                {
                    take_fault(err);
                    if (err == MYERR) return err~;
                    return err~;
                }
                return 0;
            }
            """);
    }

    public void testCatchOnNonOptionalIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                usz len = 1;
                if (catch err = len)
                {
                    return;
                }
            }
            """), "not optional");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testTryOnNonOptionalIsError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void take(usz x)
            {
            }
            fn void foo()
            {
                usz len = 1;
                if (try t = len)
                {
                    take(t);
                }
            }
            """), "optional");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testTryBindingNarrowsInsideOk()
    {
        assertNoTypeErrors("""
            module test;
            fn usz? read_it();
            fn void take(usz x)
            {
            }
            fn void foo()
            {
                usz? len = read_it();
                if (try t = len)
                {
                    take(t);
                }
            }
            """);
    }

    public void testTryTestedStaysOptionalInside()
    {
        // With a binding, only the bound copy narrows: `len` itself stays
        // `usz?` inside the block (verified against c3c). Assignment (unlike
        // cascading calls) observes the wrapped type directly.
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn usz? read_it();
            fn void foo()
            {
                usz? len = read_it();
                if (try t = len)
                {
                    usz x = len;
                }
            }
            """), "Cannot assign 'usz?' to 'usz'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testTryWithoutBindingNarrowsInsideOk()
    {
        assertNoTypeErrors("""
            module test;
            fn usz? read_it();
            fn void take(usz x)
            {
            }
            fn void foo()
            {
                usz? len = read_it();
                if (try len)
                {
                    take(len);
                }
            }
            """);
    }

    public void testNoreturnCallNarrowsAfterCatch()
    {
        assertNoTypeErrors("""
            module test;
            fn usz? read_it();
            fn void die() @noreturn
            {
            }
            fn void foo()
            {
                usz total;
                usz? len = read_it();
                if (catch err = len)
                {
                    die();
                }
                total += len;
            }
            """);
    }

    public void testUnreachableNarrowsAfterCatch()
    {
        assertNoTypeErrors("""
            module test;
            fn usz? read_it();
            fn void foo()
            {
                usz total;
                usz? len = read_it();
                if (catch err = len)
                {
                    unreachable();
                }
                total += len;
            }
            """);
    }

    public void testUnnarrowedOptionalAssignIsStillError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn usz? read_it();
            fn void foo()
            {
                usz total;
                usz? len = read_it();
                total += len;
            }
            """), "Cannot assign 'usz?' to 'usz'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testIntToFloatReturnOk()
    {
        // Mirrors float_from_any: any integer converts to a float implicitly.
        assertNoTypeErrors("""
            module test;
            alias FloatType = double;
            fn FloatType f()
            {
                uint128 u = 1;
                ushort s = 2;
                return u;
            }
            fn FloatType g()
            {
                ushort s = 2;
                return s;
            }
            """);
    }

    public void testIntToAliasedFloatAcrossFilesOk()
    {
        // Mirrors float_from_any: the alias lives in another file of the
        // same module (formatter.c3 vs formatter_private.c3).
        myFixture.addFileToProject("fmt.c3", """
            module test;
            alias FloatType = double;
            """);
        assertNoTypeErrors("""
            module test;
            fn FloatType f()
            {
                int i = 1;
                short s = 2;
                ichar c = 3;
                return i;
            }
            fn FloatType? g(any arg)
            {
                return *(int*)arg;
            }
            """);
    }

    public void testTypeidCastsOk()
    {
        // Verified against c3c: `typeid` explicitly casts to pointers,
        // `bool` and pointer-sized integers only.
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            struct Type { int x; }
            fn void foo()
            {
                typeid id = int::typeid;
                uptr a = (uptr)id;
                iptr b = (iptr)id;
                usz c = (usz)id;
                sz d = (sz)id;
                ulong e = (ulong)id;
                void* f = (void*)id;
                Type* g = (Type*)id;
                bool h = (bool)id;
            }
            """), "Cannot cast");
        assertTrue("Unexpected cast errors, got: " + errors, errors.isEmpty());
        errors = errorsWithText(check("""
            module test;
            struct Type { int x; }
            fn void foo()
            {
                typeid id = int::typeid;
                uptr a = (uptr)id;
                iptr b = (iptr)id;
                usz c = (usz)id;
                sz d = (sz)id;
                ulong e = (ulong)id;
                void* f = (void*)id;
                Type* g = (Type*)id;
                bool h = (bool)id;
            }
            """), "You cannot cast");
        assertTrue("Unexpected cast errors, got: " + errors, errors.isEmpty());
    }

    public void testTypeidCastErrors()
    {
        // Sub-word integers need a lossy chain; the reverse direction and
        // `any`/float/String targets are rejected, like c3c does.
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                typeid id = int::typeid;
                int a = (int)id;
            }
            """), "smaller than a pointer");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
        errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                typeid id = int::typeid;
                String s = (String)id;
            }
            """), "You cannot cast 'typeid' to 'String'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
        errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                uptr val = 1;
                typeid id = (typeid)val;
            }
            """), "You cannot cast 'uptr' to 'typeid'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
        errors = errorsWithText(check("""
            module test;
            fn void foo(any arg)
            {
                typeid id = (typeid)arg;
            }
            """), "You cannot cast 'any' to 'typeid'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testTypeidImplicitConversionsStillError()
    {
        // c3c demands explicit casts everywhere involving `typeid`.
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                typeid id = int::typeid;
                uptr x = id;
                void* p = id;
            }
            """), "Cannot assign 'typeid'");
        assertEquals("Expected two errors, got: " + errors, 2, errors.size());
        errors = errorsWithText(check("""
            module test;
            fn void foo(any arg)
            {
                any x = arg.type;
            }
            """), "Cannot assign");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testWrongReturnThroughOptionalAliasStillError()
    {
        myFixture.addFileToProject("fmt.c3", """
            module test;
            alias FloatType = double;
            """);
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn FloatType? g()
            {
                return "s";
            }
            """), "Cannot return 'String' from function returning 'double'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testVoidPointerArithmeticOk()
    {
        // Mirrors formatter_out_collection: `void* += usz` steps bytes.
        assertNoTypeErrors("""
            module test;
            fn void foo()
            {
                void* data_ptr;
                usz size = 4;
                data_ptr += size;
            }
            """);
    }

    public void testAnyFieldsAndTypeidReflectionOk()
    {
        // Mirrors formatter_out_collection: `any` has builtin `.ptr`/`.type`
        // fields and `typeid` values expose reflection properties.
        assertNoTypeErrors("""
            module test;
            fn void foo(any arg)
            {
                typeid inner = arg.type.inner;
                sz size = inner.size;
                void* data_ptr = arg.ptr;
                String* temp = arg.ptr;
                if (arg.type.kind == arg.type.kind) return;
                if (arg.type.has_equals) return;
            }
            """);
    }

    public void testVoidPointerToTypedPointerOk()
    {
        // Mirrors formatter_out_collection: `String* temp = arg.ptr`.
        assertNoTypeErrors("""
            module test;
            struct Any { void* ptr; }
            fn void foo(Any arg)
            {
                String* temp = arg.ptr;
                void* back = temp;
            }
            """);
    }

    public void testSymbolicArrayPointerToPointerOk()
    {
        // Array sizes are often symbolic constants (`uint[BUF_SIZE]*`):
        // they convert to plain pointers and slices like numeric ones.
        assertNoTypeErrors("""
            module test;
            const usz BUF_SIZE = 8;
            fn void take_ptr(uint* p)
            {
            }
            fn void take_slice(uint[] s)
            {
            }
            fn void foo()
            {
                uint[BUF_SIZE]* ap;
                uint[8]* np;
                take_ptr(ap);
                take_ptr(np);
                take_slice(ap);
            }
            """);
    }

    public void testSymbolicArrayPointerSameSizeCastOk()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            const usz BUF_SIZE = 8;
            fn void foo()
            {
                uint[BUF_SIZE]* a;
                uint[8]* b = (uint[8]*)a;
            }
            """), "Cannot cast");
        assertTrue("Unexpected cast errors, got: " + errors, errors.isEmpty());
    }

    public void testAddressOfSymbolicArrayToPointerOk()
    {
        // `&big` is `uint[BUF_SIZE]*`, which converts to `uint*`.
        assertNoTypeErrors("""
            module test;
            const usz BUF_SIZE = 8;
            fn void foo()
            {
                uint[BUF_SIZE] big;
                uint* a;
                a = &big;
            }
            """);
    }

    public void testEnumTernaryBranchesOk()
    {
        // Ternary with two `uint*` branches is `uint*`, not `bool`;
        // unqualified enum constants resolve to the enum type.
        assertNoTypeErrors("""
            module test;
            enum FloatFormatting
            {
                FLOAT,
                EXPONENTIAL,
                ADAPTIVE,
                HEX
            }
            fn void foo(FloatFormatting formatting, uint* r, uint* a)
            {
                uint* b;
                b = formatting == FLOAT ? r : a;
            }
            """);
    }

    public void testArrayPointerSizeMismatchStillError()
    {
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            fn void foo()
            {
                uint[4]* a;
                uint[8]* b = a;
            }
            """), "Cannot assign 'uint[4]*' to 'uint[8]*'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testTypePropertySizeofOk()
    {
        // `Header::size` on the struct name (not a value) is a comptime
        // constant: narrowing follows its value like c3c does.
        assertNoTypeErrors("""
            module test;
            struct Header
            {
                uint flags;
            }
            struct Outer
            {
                char tag;
                Header header;
                uint[4] words;
            }
            fn void foo()
            {
                uint pos = Header::size;
                sz a = Header::alignment;
                int m = int::max;
                typeid t = Header::typeid;
                uint s = Outer::size;
            }
            """);
    }

    public void testInlineTypedefDirectionOk()
    {
        // Verified against c3c: `typedef Wrapper = inline char[]` converts
        // implicitly towards the underlying type only (like struct-inline),
        // including through Optional wrappers.
        assertNoTypeErrors("""
            module test;
            typedef Wrapper = inline char[];
            fn void take_chars(char[] c)
            {
            }
            fn void take_opt(char[]? c)
            {
            }
            fn void foo(Wrapper w, Wrapper? ow)
            {
                take_chars(w);
                take_opt(ow);
            }
            """);
    }

    public void testInlineTypedefReverseIsError()
    {
        // The reverse direction needs an explicit cast, like c3c demands.
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            typedef Wrapper = inline char[];
            fn void take_wrap(Wrapper w)
            {
            }
            fn void foo()
            {
                char[] c;
                take_wrap(c);
            }
            """), "Cannot pass 'char[]' for parameter 'w' of type 'Wrapper'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    public void testOversizedStructSizeofStillError()
    {
        // A struct that does not fit still errors on narrowing, like c3c.
        List<HighlightInfo> errors = errorsWithText(check("""
            module test;
            struct Big
            {
                uint[2000000000] data;
            }
            fn void foo()
            {
                uint pos = Big::size;
            }
            """), "does not fit in type 'uint'");
        assertEquals("Expected one error, got: " + errors, 1, errors.size());
    }

    private void assertNoTypeErrors(@NotNull String code)
    {
        List<HighlightInfo> typeErrors = new ArrayList<>();
        for (HighlightInfo info : check(code))
        {
            if (info.getSeverity() == HighlightSeverity.ERROR && info.getDescription() != null)
            {
                String description = info.getDescription();
                if (description.contains("Cannot assign")
                    || description.contains("Cannot return")
                    || description.contains("does not fit in type")
                    || description.contains("Expected to return")
                    || description.contains("Missing return"))
                {
                    typeErrors.add(info);
                }
            }
        }
        assertTrue("Unexpected type errors, got: " + typeErrors, typeErrors.isEmpty());
    }

    private void assertNoErrors(@NotNull String code)
    {
        List<HighlightInfo> errors = new ArrayList<>();
        for (HighlightInfo info : check(code))
        {
            if (info.getSeverity() == HighlightSeverity.ERROR) errors.add(info);
        }
        assertTrue("Unexpected errors, got: " + errors, errors.isEmpty());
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
}
