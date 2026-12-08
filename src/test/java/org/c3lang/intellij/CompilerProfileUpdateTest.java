package org.c3lang.intellij;

import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.c3lang.intellij.actions.StartupAction;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlin.coroutines.EmptyCoroutineContext;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.List;

public class CompilerProfileUpdateTest extends BasePlatformTestCase
{
    private List<C3SettingsState.CompilerProfile> originalProfiles;

    private static final Continuation<Unit> CONTINUATION = new Continuation<>()
    {
        @Override
        public @NotNull CoroutineContext getContext()
        {
            return EmptyCoroutineContext.INSTANCE;
        }

        @Override
        public void resumeWith(@NotNull Object result)
        {
        }
    };

    @Override
    protected void setUp() throws Exception
    {
        super.setUp();
        originalProfiles = C3SettingsState.getInstance().getCompilerProfiles();
    }

    @Override
    protected void tearDown() throws Exception
    {
        try
        {
            C3SettingsState.getInstance().setCompilerProfiles(originalProfiles);
        }
        finally
        {
            super.tearDown();
        }
    }

    public void testCompilerSettingsApplyPreservesOtherProfiles()
    {
        C3SettingsState settings = C3SettingsState.getInstance();
        settings.setCompilerProfiles(List.of(
            new C3SettingsState.CompilerProfile(C3SettingsState.DEFAULT_COMPILER_NAME, "c3c", "1", ""),
            new C3SettingsState.CompilerProfile("Custom", "custom-c3c", "2", "/custom/lib")
        ));

        C3CompilerConfigurable configurable = new C3CompilerConfigurable();
        JComponent panel = configurable.createComponent();
        TextFieldWithBrowseButton pathField = findPathField(panel);
        assertNotNull(pathField);
        pathField.setText("junie-missing-configured-c3c");
        configurable.apply();

        List<C3SettingsState.CompilerProfile> profiles = settings.getCompilerProfiles();
        assertEquals(2, profiles.size());
        assertEquals("junie-missing-configured-c3c", profiles.get(0).binaryPath);
        assertEquals("Custom", profiles.get(1).name);
        assertEquals("custom-c3c", profiles.get(1).binaryPath);
    }

    public void testStartupStdlibNormalizationPreservesOtherProfiles()
    {
        C3SettingsState settings = C3SettingsState.getInstance();
        settings.setCompilerProfiles(List.of(
            new C3SettingsState.CompilerProfile(C3SettingsState.DEFAULT_COMPILER_NAME, "c3c", "1", "/opt/c3/lib/"),
            new C3SettingsState.CompilerProfile("Custom", "custom-c3c", "2", "/custom/lib")
        ));

        new StartupAction().execute(myFixture.getProject(), CONTINUATION);

        List<C3SettingsState.CompilerProfile> profiles = settings.getCompilerProfiles();
        assertEquals(2, profiles.size());
        assertEquals("/opt/c3/lib", profiles.get(0).stdlibPath);
        assertEquals("Custom", profiles.get(1).name);
        assertEquals("custom-c3c", profiles.get(1).binaryPath);
    }

    public void testStartupCompilerDetectionPreservesOtherProfiles()
    {
        String javaName = SystemInfo.isWindows ? "java.exe" : "java";
        String javaPath = new File(new File(System.getProperty("java.home"), "bin"), javaName).getAbsolutePath();
        String detectedVersion = C3CompilerDetector.detectVersion(javaPath);
        assertFalse("The test JDK should report a version", detectedVersion.isBlank());

        C3SettingsState settings = C3SettingsState.getInstance();
        settings.setCompilerProfiles(List.of(
            new C3SettingsState.CompilerProfile(C3SettingsState.DEFAULT_COMPILER_NAME, javaPath, "", ""),
            new C3SettingsState.CompilerProfile("Custom", "custom-c3c", "2", "/custom/lib")
        ));

        new StartupAction().execute(myFixture.getProject(), CONTINUATION);

        List<C3SettingsState.CompilerProfile> profiles = settings.getCompilerProfiles();
        assertEquals(2, profiles.size());
        assertEquals(detectedVersion, profiles.get(0).version);
        assertEquals("Custom", profiles.get(1).name);
        assertEquals("custom-c3c", profiles.get(1).binaryPath);
    }

    private static TextFieldWithBrowseButton findPathField(Component component)
    {
        if (component instanceof TextFieldWithBrowseButton pathField) return pathField;
        if (component instanceof Container container)
        {
            for (Component child : container.getComponents())
            {
                TextFieldWithBrowseButton pathField = findPathField(child);
                if (pathField != null) return pathField;
            }
        }
        return null;
    }
}