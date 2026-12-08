package org.c3lang.intellij.index;

import com.intellij.psi.PsiFile;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.util.indexing.DataIndexer;
import com.intellij.util.indexing.DefaultFileTypeSpecificInputFilter;
import com.intellij.util.indexing.FileBasedIndex;
import com.intellij.util.indexing.FileBasedIndexExtension;
import com.intellij.util.indexing.FileContent;
import com.intellij.util.indexing.ID;
import com.intellij.util.io.DataExternalizer;
import com.intellij.util.io.EnumeratorStringDescriptor;
import com.intellij.util.io.KeyDescriptor;
import org.c3lang.intellij.C3InterfaceFileType;
import org.c3lang.intellij.C3SourceFileType;
import org.c3lang.intellij.psi.C3GlobalDecl;
import org.c3lang.intellij.psi.C3ModuleDefinition;
import org.c3lang.intellij.psi.C3OptionalType;
import org.c3lang.intellij.psi.C3Type;
import org.c3lang.intellij.psi.C3Types;
import org.c3lang.intellij.psi.ModuleName;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

/**
 * Top-level global variables ({@code GfxContext _gfx;}), keyed by name.
 * The value is {@link GlobalEntry#encode}: the declaring module, the base
 * type text and the declaring file's imports, which is enough to resolve
 * the global's type from another file without loading its AST.
 */
public class C3GlobalIndex extends FileBasedIndexExtension<String, String>
{
	public static final ID<String, String> KEY = ID.create("org.c3lang.intellij.index.C3GlobalIndex");

	@Override
	public @NotNull ID<String, String> getName()
	{
		return KEY;
	}

	@Override
	public @NotNull DataIndexer<String, String, FileContent> getIndexer()
	{
		return inputData -> {
			Map<String, String> result = new HashMap<>();
			PsiFile file = inputData.getPsiFile();
			for (C3GlobalDecl decl : PsiTreeUtil.findChildrenOfType(file, C3GlobalDecl.class))
			{
				var ident = decl.getNode().findChildByType(C3Types.IDENT);
				C3OptionalType optionalType = decl.getOptionalType();
				C3Type type = optionalType != null ? optionalType.getType() : null;
				if (ident == null || type == null || type.getBaseType() == null) continue;
				ModuleName module = ModuleName.from(decl);
				C3ModuleDefinition definition = PsiTreeUtil.getParentOfType(decl, C3ModuleDefinition.class);
				StringBuilder imports = new StringBuilder();
				if (definition != null)
				{
					for (ModuleName imported : definition.getImports())
					{
						if (!imports.isEmpty()) imports.append(',');
						imports.append(imported.getValue());
					}
				}
				result.putIfAbsent(ident.getText(), GlobalEntry.encode(
					module != null ? module.getValue() : "",
					type.getBaseType().getText().replaceAll("\\s+", ""),
					imports.toString()));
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
	public @NotNull DataExternalizer<String> getValueExternalizer()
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

	/** One indexed global: declaring module, base type text, declaring file's imports. */
	public record GlobalEntry(@NotNull String module, @NotNull String baseType, @NotNull String[] imports)
	{
		static @NotNull String encode(@NotNull String module, @NotNull String baseType, @NotNull String imports)
		{
			return module + "\t" + baseType + "\t" + imports;
		}

		public static @NotNull GlobalEntry decode(@NotNull String value)
		{
			String[] parts = value.split("\t", -1);
			String imports = parts.length > 2 ? parts[2] : "";
			return new GlobalEntry(
				parts[0],
				parts.length > 1 ? parts[1] : "",
				imports.isEmpty() ? new String[0] : imports.split(","));
		}
	}
}
