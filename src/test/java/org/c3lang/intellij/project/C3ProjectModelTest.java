package org.c3lang.intellij.project;

import org.c3lang.intellij.C3SettingsState;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class C3ProjectModelTest
{
	@Test
	public void bareDirectoryMatchesNonRecursiveC3Files()
	{
		assertTrue(C3ProjectModel.matchesSource("src", "src/main.c3"));
		assertTrue(C3ProjectModel.matchesSource("src", "src/types.c3i"));
		assertFalse(C3ProjectModel.matchesSource("src", "src/nested/main.c3"));
		assertFalse(C3ProjectModel.matchesSource("src", "test/main.c3"));
	}

	@Test
	public void singleStarDirectoryMatchesNonRecursiveC3Files()
	{
		assertTrue(C3ProjectModel.matchesSource("src/*", "src/main.c3"));
		assertTrue(C3ProjectModel.matchesSource("src/*", "src/types.c3i"));
		assertFalse(C3ProjectModel.matchesSource("src/*", "src/nested/main.c3"));
		assertFalse(C3ProjectModel.matchesSource("src/*", "test/main.c3"));
	}

	@Test
	public void doubleStarDirectoryMatchesRecursiveC3Files()
	{
		assertTrue(C3ProjectModel.matchesSource("src/**", "src/main.c3"));
		assertTrue(C3ProjectModel.matchesSource("src/**", "src/nested/main.c3"));
		assertFalse(C3ProjectModel.matchesSource("src/**", "test/main.c3"));
	}

	@Test
	public void fileSourceMatchesOnlyExactFile()
	{
		assertTrue(C3ProjectModel.matchesSource("src/foo.c3", "src/foo.c3"));
		assertFalse(C3ProjectModel.matchesSource("src/foo.c3", "src/bar.c3"));
		assertFalse(C3ProjectModel.matchesSource("src/foo.c3", "src/foo.c3i"));
	}

	@Test
	public void normalizesRelativeSyntax()
	{
		assertTrue(C3ProjectModel.matchesSource("./src\\**", "src/nested/main.c3"));
		assertTrue(C3ProjectModel.matchesSource("/src/*", "./src/main.c3"));
	}

	@Test
	public void validatesSourcePatterns()
	{
		assertTrue(C3ProjectModel.isValidSourcePattern("src"));
		assertTrue(C3ProjectModel.isValidSourcePattern("src/*"));
		assertTrue(C3ProjectModel.isValidSourcePattern("src/**"));
		assertTrue(C3ProjectModel.isValidSourcePattern("src/foo.c3"));

		assertFalse(C3ProjectModel.isValidSourcePattern(""));
		assertFalse(C3ProjectModel.isValidSourcePattern("*"));
		assertFalse(C3ProjectModel.isValidSourcePattern("src*"));
		assertFalse(C3ProjectModel.isValidSourcePattern("src/**/foo.c3"));
	}

	@Test
	public void detectedStdlibUpdatesDefaultProfileWithoutDeletingOthers()
	{
		C3SettingsState settings = new C3SettingsState();
		settings.setCompilerProfiles(List.of(
			new C3SettingsState.CompilerProfile(C3SettingsState.DEFAULT_COMPILER_NAME, "c3c", "1", ""),
			new C3SettingsState.CompilerProfile("Custom", "custom-c3c", "2", "")
		));

		C3ProjectService.updateDefaultProfileStdlibPath(settings, "/opt/c3/lib");

		List<C3SettingsState.CompilerProfile> profiles = settings.getCompilerProfiles();
		assertEquals(2, profiles.size());
		assertEquals("/opt/c3/lib", profiles.get(0).stdlibPath);
		assertEquals("c3c", profiles.get(0).binaryPath);
		assertEquals("Custom", profiles.get(1).name);
		assertEquals("custom-c3c", profiles.get(1).binaryPath);
	}
}
