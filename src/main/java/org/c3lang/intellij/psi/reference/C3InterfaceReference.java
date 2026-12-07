package org.c3lang.intellij.psi.reference;

import com.intellij.psi.PsiElement;
import org.c3lang.intellij.index.InterfaceService;
import org.c3lang.intellij.psi.C3InterfaceDefinition;
import org.c3lang.intellij.psi.C3InterfaceImpl;
import org.c3lang.intellij.psi.C3Path;
import org.c3lang.intellij.psi.C3PsiElement;
import org.c3lang.intellij.psi.C3TypeName;
import org.c3lang.intellij.psi.FullyQualifiedName;
import org.c3lang.intellij.psi.ModuleName;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Reference from an interface name in a struct contract, e.g. {@code MyName}
 * in {@code struct Baz (MyName)}, to the {@link C3InterfaceDefinition}.
 */
public class C3InterfaceReference extends C3ReferenceBase<C3TypeName>
{
    public C3InterfaceReference(@NotNull C3TypeName element)
    {
        super(element);
    }

    /**
     * The full text of the first contract of {@code impl}, including any
     * module path: {@code aa::x::Iface} in {@code struct Ss (aa::x::Iface)}.
     */
    public static @NotNull String firstContractText(@NotNull C3InterfaceImpl impl)
    {
        C3Path path = impl.getPath();
        String name = impl.getTypeName().getText().strip();
        return path == null ? name : path.getText().replaceAll("\\s+", "") + name;
    }

    /** The contract text a type name stands for, with its module path when it has one. */
    public static @NotNull String contractTextOf(@NotNull C3TypeName element)
    {
        if (element.getParent() instanceof C3InterfaceImpl impl && impl.getTypeName() == element)
        {
            return firstContractText(impl);
        }
        return element.getText().strip();
    }

    public static @NotNull FullyQualifiedName interfaceNameOf(@NotNull C3TypeName element)
    {
        String text = contractTextOf(element);
        if (text.contains("::")) return FullyQualifiedName.parse(text);
        return new FullyQualifiedName(ModuleName.from(element), text);
    }

    @Override
    public @NotNull Collection<C3PsiElement> multiResolve()
    {
        String text = contractTextOf(myElement);
        if (text.isBlank()) return Collections.emptyList();
        ModuleName contextModule = ModuleName.from(myElement);
        // Same resolution as the annotator: the one interface it names, or
        // every candidate when the name is ambiguous.
        InterfaceService.ContractResolution resolution = InterfaceService.INSTANCE.resolveContract(
            text, contextModule, myElement, myElement.getProject());
        List<FullyQualifiedName> targets = resolution.resolved() != null
            ? List.of(resolution.resolved())
            : resolution.ambiguous();
        List<C3PsiElement> result = new ArrayList<>();
        for (FullyQualifiedName candidate : targets)
        {
            for (C3InterfaceDefinition definition :
                InterfaceService.INSTANCE.findInterfaceDefinitions(candidate, myElement.getProject()))
            {
                if (!result.contains(definition)) result.add(definition);
            }
        }
        return result;
    }

    @Override
    public boolean isReferenceTo(@NotNull PsiElement element)
    {
        if (element instanceof C3InterfaceDefinition definition)
        {
            String wanted = contractTextOf(myElement);
            String defName = definition.getTypeName().getText().strip();
            if (!wanted.endsWith(defName) && !wanted.equals(defName)) return false;
            ModuleName contextModule = ModuleName.from(myElement);
            InterfaceService.ContractResolution resolution = InterfaceService.INSTANCE.resolveContract(
                wanted, contextModule, myElement, myElement.getProject());
            List<FullyQualifiedName> targets = resolution.resolved() != null
                ? List.of(resolution.resolved())
                : resolution.ambiguous().isEmpty() ? resolution.textual() : resolution.ambiguous();
            FullyQualifiedName target = new FullyQualifiedName(ModuleName.from(definition), defName);
            return targets.contains(target);
        }
        return super.isReferenceTo(element);
    }
}
