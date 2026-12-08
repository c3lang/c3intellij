package org.c3lang.intellij.project;

import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

public class C3ProjectServiceTest extends BasePlatformTestCase
{
	public void testStdlibPathRequiresDirectoryBoundary()
	{
		myFixture.addFileToProject("lib/core.c3", "module core;");
		myFixture.addFileToProject("library/extra.c3", "module extra;");
		VirtualFile root = myFixture.findFileInTempDir("lib");
		assertNotNull(root);
		C3ProjectService service = C3ProjectService.getInstance(getProject());
		service.saveCompilerSettings("", root.getPath());

		VirtualFile descendant = myFixture.findFileInTempDir("lib/core.c3");
		VirtualFile similarlyPrefixed = myFixture.findFileInTempDir("library/extra.c3");
		assertNotNull(root);
		assertNotNull(descendant);
		assertNotNull(similarlyPrefixed);
		assertTrue(service.isStdlibFile(root));
		assertTrue(service.isStdlibFile(descendant));
		assertFalse(service.isStdlibFile(similarlyPrefixed));
	}
}