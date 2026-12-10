/*
 * Copyright 2021 Alfresco Software, Ltd.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.alfresco.extension_inspector.analyser.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;

public class AsmDependencyVisitorTest
{
    @Test
    public void testAsmClassReader() throws IOException
    {
        final Set<String> expected = Set.of(
            "com/fasterxml/jackson/databind/JsonNode",
            "com/fasterxml/jackson/databind/ObjectMapper",
            "com/fasterxml/jackson/databind/node/ObjectNode",
            "com/fasterxml/jackson/databind/node/TextNode",
            "com/google/common/collect/Maps",
            "com/jayway/jsonpath/DocumentContext",
            "com/jayway/jsonpath/Predicate",
            "java/io/IOException",
            "java/lang/CharSequence",
            "java/lang/Class",
            "java/lang/Double",
            "java/lang/Object",
            "java/lang/String",
            "java/lang/invoke/CallSite",
            "java/lang/invoke/LambdaMetafactory",
            "java/lang/invoke/MethodHandle",
            "java/lang/invoke/MethodHandles$Lookup",
            "java/lang/invoke/MethodType",
            "java/util/ArrayList",
            "java/util/HashMap",
            "java/util/List",
            "java/util/Map",
            "java/util/Map$Entry",
            "java/util/Objects",
            "java/util/Set",
            "java/util/function/Consumer",
            "java/util/function/Function",
            "java/util/function/Predicate",
            "java/util/stream/Collector",
            "java/util/stream/Collectors",
            "java/util/stream/Stream",
            "org/alfresco/ai/rendition/strategy/textract/model/KeyValueSet",
            "org/alfresco/ai/rendition/textract/TextractParserUtils",
            "org/apache/commons/lang3/StringUtils",
            "org/slf4j/Logger",
            "org/slf4j/LoggerFactory"
        );

        try (final InputStream is = this.getClass().getResourceAsStream("/some-compiled.class.data"))
        {
            final ClassReader reader = new ClassReader(is);
            final DependencyVisitor visitor = new DependencyVisitor();

            reader.accept(visitor, ClassReader.EXPAND_FRAMES);
            visitor.visitEnd();

            final Set<String> result = visitor.getClasses();
            assertNotNull(result);
            assertEquals(expected.size(), result.size());
            expected.forEach(e -> assertTrue(result.contains(e), "Missing: " + e));
        }
    }

    @Test
    public void testRecordFieldHandlesInInvokeDynamic() throws IOException
    {
        final Set<String> expected = Set.of(
            "java/lang/Class",
            "java/lang/Integer",
            "java/lang/Object",
            "java/lang/Record",
            "java/lang/String",
            "java/lang/invoke/MethodHandle",
            "java/lang/invoke/MethodHandles$Lookup",
            "java/lang/invoke/TypeDescriptor",
            "java/lang/runtime/ObjectMethods",
            "java/util/List",
            "java/util/Map",
            "java/util/Set",
            "org/alfresco/extension_inspector/analyser/util/AsmDependencyVisitorTest$SampleRecord"
        );

        try (final InputStream is = this.getClass().getResourceAsStream("AsmDependencyVisitorTest$SampleRecord.class"))
        {
            final ClassReader reader = new ClassReader(is);
            final DependencyVisitor visitor = new DependencyVisitor();

            reader.accept(visitor, ClassReader.EXPAND_FRAMES);

            final Set<String> result = visitor.getClasses();
            assertNotNull(result);
            assertEquals(expected.size(), result.size());
            expected.forEach(e -> assertTrue(result.contains(e), "Missing: " + e));
        }
    }

    @Test
    public void testHandleDescriptorKindDependsOnTag()
    {
        for (int tag = Opcodes.H_GETFIELD; tag <= Opcodes.H_PUTSTATIC; tag++)
        {
            final DependencyVisitor visitor = newInitialisedVisitor();
            visitor.addConstant(new Handle(tag, "a/Owner", "f", "Lb/FieldType;", false));
            assertTrue(visitor.getClasses().containsAll(Set.of("a/Owner", "b/FieldType")), "field handle tag " + tag);
        }

        for (int tag = Opcodes.H_INVOKEVIRTUAL; tag <= Opcodes.H_INVOKEINTERFACE; tag++)
        {
            final DependencyVisitor visitor = newInitialisedVisitor();
            visitor.addConstant(new Handle(tag, "a/Owner", "m", "(Lc/Arg;)Ld/Ret;", tag == Opcodes.H_INVOKEINTERFACE));
            assertTrue(visitor.getClasses().containsAll(Set.of("a/Owner", "c/Arg", "d/Ret")), "method handle tag " + tag);
        }
    }

    @Test
    public void testSealedInterface() throws IOException
    {
        final Set<String> result = readClasses("AsmDependencyVisitorTest$SampleSealed.class");
        assertTrue(result.contains("org/alfresco/extension_inspector/analyser/util/AsmDependencyVisitorTest$SampleSealed"));
    }

    private DependencyVisitor newInitialisedVisitor()
    {
        final DependencyVisitor visitor = new DependencyVisitor();
        visitor.visit(Opcodes.V17, 0, "x/Self", null, null, null);
        return visitor;
    }

    private Set<String> readClasses(String resourceName) throws IOException
    {
        try (final InputStream is = this.getClass().getResourceAsStream(resourceName))
        {
            final DependencyVisitor visitor = new DependencyVisitor();
            new ClassReader(is).accept(visitor, ClassReader.EXPAND_FRAMES);
            return visitor.getClasses();
        }
    }

    // Record toString/equals/hashCode use invokedynamic with field (H_GETFIELD) handles as bootstrap args.
    record SampleRecord(String name, Map<String, Integer> values, List<Set<String>> sets)
    {
    }

    // Sealed types carry a PermittedSubclasses attribute, which needs a visitor on ASM9 or later.
    sealed interface SampleSealed permits SealedA, SealedB
    {
    }

    static final class SealedA implements SampleSealed
    {
    }

    static final class SealedB implements SampleSealed
    {
    }
}
