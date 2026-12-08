package org.c3lang.intellij.index;

import com.intellij.psi.PsiFile;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.util.indexing.DataIndexer;
import com.intellij.util.indexing.DefaultFileTypeSpecificInputFilter;
import com.intellij.util.indexing.FileBasedIndex;
import com.intellij.util.indexing.FileContent;
import com.intellij.util.indexing.ID;
import com.intellij.util.indexing.ScalarIndexExtension;
import com.intellij.util.io.EnumeratorStringDescriptor;
import com.intellij.util.io.KeyDescriptor;
import org.c3lang.intellij.C3InterfaceFileType;
import org.c3lang.intellij.C3SourceFileType;
import org.c3lang.intellij.psi.C3CtFeatdefDecl;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

/**
 * Feature names declared with {@code $featdef}, keyed by name. Features
 * are global to a build, so the key is the bare name.
 */
public class C3FeatureIndex extends ScalarIndexExtension<String>
{
	public static final ID<String, Void> KEY = ID.create("org.c3lang.intellij.index.C3FeatureIndex");

	@Override
	public @NotNull ID<String, Void> getName()
	{
		return KEY;
	}

	@Override
	public @NotNull DataIndexer<String, Void, FileContent> getIndexer()
	{
		return inputData -> {
			if (!inputData.getContentAsText().toString().contains("$featdef")) return Map.of();
			Map<String, Void> result = new HashMap<>();
			PsiFile file = inputData.getPsiFile();
			for (C3CtFeatdefDecl decl : PsiTreeUtil.findChildrenOfType(file, C3CtFeatdefDecl.class))
			{
				String name = FeatureService.nameOf(decl);
				if (name != null) result.put(name, null);
			}
			return result;
		};
	}

	@Override
	public @NotNull KeyDescriptor<String> getKeyDescriptor()
	{
		return EnumeratorStringDescriptor.INSTANCE;
	}

	@Override
	public int getVersion()
	{
		return 1;
	}

	@Override
	public @NotNull FileBasedIndex.InputFilter getInputFilter()
	{
		return new DefaultFileTypeSpecificInputFilter(C3SourceFileType.INSTANCE, C3InterfaceFileType.INSTANCE);
	}

	@Override
	public boolean dependsOnFileContent()
	{
		return true;
	}
}
