package org.c3lang.intellij;

import com.intellij.openapi.util.SystemInfo;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class C3CompilerDetectorTest extends BasePlatformTestCase
{
    public void testConfiguredCompilerNameDoesNotFallBackToC3c()
    {
        String configuredName = "junie-custom-c3c-not-installed";
        assertEquals(configuredName, C3CompilerDetector.findCompilerExecutable(configuredName));
    }

    public void testMissingExplicitCompilerPathIsPreserved()
    {
        String configuredPath = "build/junie-missing-c3c";
        assertEquals(configuredPath, C3CompilerDetector.findCompilerExecutable(configuredPath));
    }

    public void testConfiguredCompilerNameIsResolvedFromPath()
    {
        File directory = new File(System.getProperty("java.home"), "bin");
        String executableName = SystemInfo.isWindows ? "java.exe" : "java";
        File executable = new File(directory, executableName);
        assertTrue(executable.isFile());

        assertEquals(executable.getAbsolutePath(),
            C3CompilerDetector.findCompilerExecutable("java", directory.getPath()));
    }

    public void testPathLookupSkipsNonExecutableFileOnUnix() throws Exception
    {
        if (File.separatorChar == '\\') return;

        File executableDirectory = new File(System.getProperty("java.home"), "bin");
        File executable = new File(executableDirectory, "java");
        assertTrue(executable.isFile());

        Path directory = Files.createTempDirectory(Path.of("build"), "non-executable-bin-");
        Path nonExecutable = directory.resolve("java");
        try
        {
            Files.createFile(nonExecutable);
            assertTrue(nonExecutable.toFile().setReadable(true, false));
            assertTrue(nonExecutable.toFile().setExecutable(false, false));
            assertFalse(Files.isExecutable(nonExecutable));

            String path = directory + File.pathSeparator + executableDirectory.getPath();
            assertEquals(executable.getAbsolutePath(), C3CompilerDetector.findOnPath("java", path));
        }
        finally
        {
            Files.deleteIfExists(nonExecutable);
            Files.deleteIfExists(directory);
        }
    }

    public void testNonExecutableLocalCandidateDoesNotMaskPathCandidate() throws Exception
    {
        if (File.separatorChar == '\\') return;

        File javaExecutable = new File(new File(System.getProperty("java.home"), "bin"), "java");
        assertTrue(javaExecutable.isFile());

        Path localCandidate = Files.createTempFile(Path.of("."), "junie-local-compiler-", "");
        Path directory = Files.createTempDirectory(Path.of("build"), "compiler-path-");
        Path pathCandidate = directory.resolve(localCandidate.getFileName());
        try
        {
            assertFalse("The local placeholder must not be executable", Files.isExecutable(localCandidate));
            Files.copy(javaExecutable.toPath(), pathCandidate, StandardCopyOption.COPY_ATTRIBUTES);
            if (!Files.isExecutable(pathCandidate)) assertTrue(pathCandidate.toFile().setExecutable(true));
            assertTrue("The PATH candidate must be executable", Files.isExecutable(pathCandidate));

            assertEquals(pathCandidate.toFile().getAbsolutePath(),
                C3CompilerDetector.findCompilerExecutable(localCandidate.getFileName().toString(), directory.toString()));
        }
        finally
        {
            Files.deleteIfExists(localCandidate);
            Files.deleteIfExists(pathCandidate);
            Files.deleteIfExists(directory);
        }
    }

    public void testBareCompilerNameUsesPathInsteadOfExecutableInWorkingDirectory() throws Exception
    {
        if (File.separatorChar == '\\') return;

        File javaExecutable = new File(new File(System.getProperty("java.home"), "bin"), "java");
        assertTrue(javaExecutable.isFile());

        Path localCandidate = Files.createTempFile(Path.of("."), "junie-local-compiler-", "");
        Path directory = Files.createTempDirectory(Path.of("build"), "compiler-path-");
        Path pathCandidate = directory.resolve(localCandidate.getFileName());
        try
        {
            Files.copy(javaExecutable.toPath(), localCandidate, StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.COPY_ATTRIBUTES);
            Files.copy(javaExecutable.toPath(), pathCandidate, StandardCopyOption.COPY_ATTRIBUTES);
            if (!Files.isExecutable(localCandidate)) assertTrue(localCandidate.toFile().setExecutable(true));
            if (!Files.isExecutable(pathCandidate)) assertTrue(pathCandidate.toFile().setExecutable(true));

            assertEquals(pathCandidate.toFile().getAbsolutePath(),
                C3CompilerDetector.findCompilerExecutable(localCandidate.getFileName().toString(), directory.toString()));
        }
        finally
        {
            Files.deleteIfExists(localCandidate);
            Files.deleteIfExists(pathCandidate);
            Files.deleteIfExists(directory);
        }
    }
}