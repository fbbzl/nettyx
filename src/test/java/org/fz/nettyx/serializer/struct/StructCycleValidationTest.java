package org.fz.nettyx.serializer.struct;

import cn.hutool.core.lang.TypeReference;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.codec.model.GenericPair;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.exception.StructFieldHandlerException;
import org.fz.nettyx.invalidmodel.cycle.CycleStructs;
import org.fz.nettyx.serializer.basic.c.signed.CChar;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.Assert.*;

/**
 * Checks struct references and layouts during registration.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-29
 */
public class StructCycleValidationTest {

    @BeforeClass
    public static void init() {
        new StructContext("package.that.does.not.exist");
    }

    @Test
    public void rejectsDirectSelfReference() {
        assertCycle("Self.value -> Self", CycleStructs.Self.class);
    }

    @Test
    public void rejectsMutualReference() {
        assertCycle("MutualA.b -> MutualB.a -> MutualA",
                    CycleStructs.MutualA.class, CycleStructs.MutualB.class);
    }

    @Test
    public void rejectsMultiLevelReference() {
        assertCycle("LevelA.b -> LevelB.c -> LevelC.a -> LevelA",
                    CycleStructs.LevelA.class, CycleStructs.LevelB.class, CycleStructs.LevelC.class);
    }

    @Test
    public void rejectsStructArrayReference() {
        assertCycle("ArraySelf.children -> ArraySelf", CycleStructs.ArraySelf.class);
    }

    @Test
    public void rejectsParameterizedSelfReference() {
        assertCycle("GenericSelf.next -> GenericSelf", CycleStructs.GenericSelf.class);
    }

    @Test
    public void rejectsExpandingGenericReference() {
        assertCycle("ExpandingGeneric.next -> ExpandingGeneric", CycleStructs.ExpandingGeneric.class);
    }

    @Test
    public void acceptsFiniteNestedGenericField() {
        scan(CycleStructs.NestedGenericBox.class, CycleStructs.GenericBox.class);
        CycleStructs.NestedGenericBox decoded = roundTrip(CycleStructs.NestedGenericBox.class, (byte) 0, (byte) 0, (byte) 0, (byte) 42);

        assertEquals(Integer.valueOf(42), decoded.getBox().getValue().getValue().value());

        scan(CycleStructs.NestedGenericBridge.class, CycleStructs.GenericBridge.class);
        CycleStructs.NestedGenericBridge bridge = roundTrip(CycleStructs.NestedGenericBridge.class, (byte) 0, (byte) 0, (byte) 0, (byte) 42);

        assertEquals(Integer.valueOf(42), bridge.getBox().getValue().getValue().getValue().value());
    }

    @Test
    public void acceptsUnusedGenericArgumentThatReferencesOwner() {
        scan(CycleStructs.PhantomOwner.class, CycleStructs.Phantom.class);
        CycleStructs.PhantomOwner decoded = roundTrip(CycleStructs.PhantomOwner.class, (byte) 0, (byte) 0, (byte) 0, (byte) 42);

        assertEquals(Integer.valueOf(42), decoded.getPhantom().getValue().value());
    }

    @Test
    public void rejectsReferenceResolvedFromGenericArgument() {
        assertCycle("GenericOwner.box -> GenericBox.value -> GenericOwner",
                    CycleStructs.GenericOwner.class, CycleStructs.GenericBox.class);
    }

    @Test
    public void rejectsArrayReferenceResolvedFromGenericArgument() {
        assertCycle("GenericArrayOwner.box -> GenericArrayBox.values -> GenericArrayOwner",
                    CycleStructs.GenericArrayOwner.class, CycleStructs.GenericArrayBox.class);
    }

    @Test
    public void rejectsInheritedCycleThroughGenericAliases() {
        scan(CycleStructs.AcyclicLeaf.class);

        assertCycle("AliasSubclass.child -> AliasSubclass",
                    CycleStructs.AliasCycleRoot.class, CycleStructs.AliasParent.class, CycleStructs.AliasSubclass.class);
    }

    @Test
    public void rejectsCycleCompletedByLaterScan() {
        StructScannerTestSupport.invoke("scanStruct", Set.class, types(CycleStructs.CrossBatchA.class));

        assertCycle("CrossBatchA.b -> CrossBatchB.a -> CrossBatchA", CycleStructs.CrossBatchB.class);
    }

    @Test
    public void acceptsReferenceToStructWithoutDefinition() {
        StructScannerTestSupport.invoke("scanStruct", Set.class, types(CycleStructs.MissingDefinitionRoot.class));

        assertNotNull(StructContext.getStructDefinition(CycleStructs.MissingDefinitionRoot.class));
        assertNull(StructContext.getStructDefinition(CycleStructs.MissingDefinitionLeaf.class));
    }

    @Test
    public void rejectsToArrayOnNonArrayFieldBeforeCycleAnalysis() {
        assertThrows(SerializeException.class,
                     () -> StructScannerTestSupport.invoke("scanStruct", Set.class,
                                                          types(CycleStructs.NonArrayAnnotation.class)));
        assertNull(StructContext.getStructDefinition(CycleStructs.NonArrayAnnotation.class));
    }

    @Test
    public void acceptsAcyclicStructGraph() {
        StructScannerTestSupport.invoke("scanStruct", Set.class,
                                        types(CycleStructs.AcyclicRoot.class,
                                              CycleStructs.AcyclicBranch.class,
                                              CycleStructs.AcyclicLeaf.class));

        assertNotNull(StructContext.getStructDefinition(CycleStructs.AcyclicRoot.class));
    }

    @Test
    public void acceptsInheritedFlexibleTail() {
        scan(CycleStructs.HeaderBeforeInheritedTail.class, CycleStructs.FlexibleTail.class);
        CycleStructs.HeaderBeforeInheritedTail decoded = roundTrip(CycleStructs.HeaderBeforeInheritedTail.class, (byte) 1, (byte) 2, (byte) 3);

        assertEquals(Byte.valueOf((byte) 1), decoded.getHeader().value());
        assertEquals(2, decoded.getPayload().length);
    }

    @Test
    public void rejectsFlexibleArrayDeclaredAgainInGrandchild() {
        SerializeException exception = assertThrows(SerializeException.class,
                                                    () -> scan(CycleStructs.FlexibleGrandchild.class));

        assertTrue(exception.getCause() instanceof StructFieldHandlerException);
        assertTrue(exception.getCause().getMessage().contains("flexible array field must be the last field"));
        assertNull(StructContext.getStructDefinition(CycleStructs.FlexibleGrandchild.class));
    }

    @Test
    public void acceptsFlexibleArraysInSeparateSiblings() {
        scan(CycleStructs.EmptyStructParent.class,
             CycleStructs.FirstFlexibleSibling.class,
             CycleStructs.SecondFlexibleSibling.class);

        assertNotNull(StructContext.getStructDefinition(CycleStructs.FirstFlexibleSibling.class));
        assertNotNull(StructContext.getStructDefinition(CycleStructs.SecondFlexibleSibling.class));
    }

    @Test
    public void acceptsZeroAndSingleVariableStructElements() {
        scan(CycleStructs.FixedArrayOfVariableStruct.class, CycleStructs.FlexibleTail.class);
        CycleStructs.FixedArrayOfVariableStruct decoded = roundTrip(CycleStructs.FixedArrayOfVariableStruct.class, (byte) 1, (byte) 2, (byte) 3);

        assertEquals(0, decoded.getSkipped().length);
        assertEquals(Byte.valueOf((byte) 1), decoded.getHeader().value());
        assertEquals(1, decoded.getTail().length);
        assertEquals(2, decoded.getTail()[0].getPayload().length);
    }

    @Test
    public void rejectsNestedFlexibleTailBeforeInheritedField() {
        assertInvalidLayout("variable-length field must be the last field: [NestedTailBeforeInheritedChecksum.child]",
                            CycleStructs.NestedTailBeforeInheritedChecksum.class);
    }

    @Test
    public void rejectsArraysOfVariableStructsWithoutElementBoundaries() {
        assertInvalidLayout("array of variable-length structs", CycleStructs.RepeatedVariableStructs.class);
        assertInvalidLayout("array of variable-length structs", CycleStructs.FlexibleArrayOfVariableStructs.class);
    }

    @Test
    public void rejectsFlexibleGenericArgumentBeforeAnotherFieldWithoutConsumingBytes()
    {
        scan(GenericPair.class, CycleStructs.FlexibleTail.class);
        TypeReference<GenericPair<CycleStructs.FlexibleTail, CChar>> type = new TypeReference<>() {};
        GenericPair<CycleStructs.FlexibleTail, CChar> value = new GenericPair<>();
        value.setFirst(new CycleStructs.FlexibleTail());
        value.setSecond(new CChar(2));
        ByteBuf buffer = Unpooled.buffer().writeByte(1);
        try {
            assertThrows(StructDefinitionException.class, () -> StructSerializer.toByteBuf(type, value, buffer));
            assertEquals(1, buffer.writerIndex());
            assertThrows(StructDefinitionException.class, () -> StructSerializer.toStruct(type.getType(), buffer));
            assertEquals(0, buffer.readerIndex());
        }
        finally {
            buffer.release();
        }
    }

    @Test
    public void rejectsInvalidGenericArrayLayoutBeforeWritingDefaultElement()
    {
        scan(GenericPair.class, CycleStructs.FlexibleTail.class);
        TypeReference<GenericPair<CycleStructs.FlexibleTail, CChar>> type = new TypeReference<>() {};
        StructSerializer serializer = new StructSerializer(type);
        GenericPair<?, ?>[] values = {null};
        ByteBuf output = Unpooled.buffer();
        try {
            assertThrows(StructDefinitionException.class,
                         () -> serializer.writeStructArray(values, type.getType(), 1, output, false));
            assertEquals(0, output.writerIndex());
        }
        finally {
            output.release();
        }
    }

    @Test
    public void acceptsFlexibleGenericArgumentInLastField()
    {
        scan(GenericPair.class, CycleStructs.FlexibleTail.class);
        TypeReference<GenericPair<CChar, CycleStructs.FlexibleTail>> type = new TypeReference<>() {};
        ByteBuf input = Unpooled.wrappedBuffer(new byte[]{1, 2, 3});
        ByteBuf output = Unpooled.buffer();
        try {
            GenericPair<CChar, CycleStructs.FlexibleTail> value = StructSerializer.toStruct(type, input);
            assertEquals(Byte.valueOf((byte) 1), value.getFirst().value());
            assertEquals(2, value.getSecond().getPayload().length);
            StructSerializer.toByteBuf(type.getType(), value, output);
            assertEquals(0x010203, output.readUnsignedMedium());
            assertFalse(output.isReadable());
        }
        finally {
            input.release();
            output.release();
        }
    }

    private static <T> T roundTrip(Class<T> type, byte... bytes) {
        ByteBuf input = Unpooled.wrappedBuffer(bytes);
        ByteBuf output = Unpooled.buffer();
        try {
            T value = StructSerializer.toStruct(type, input);
            StructSerializer.toByteBuf(value, output);
            byte[] actual = new byte[output.readableBytes()];
            output.readBytes(actual);
            assertArrayEquals(bytes, actual);
            return value;
        }
        finally {
            input.release();
            output.release();
        }
    }

    private static void assertInvalidLayout(String message, Class<?> type) {
        StructDefinitionException exception = assertThrows(StructDefinitionException.class,
                                                            () -> scan(type, CycleStructs.FlexibleTail.class));
        assertTrue(exception.getMessage(), exception.getMessage().contains(message));
        assertNull(StructContext.getStructDefinition(type));
    }

    private static void assertCycle(String expectedPath, Class<?>... types) {
        StructDefinitionException exception = assertThrows(StructDefinitionException.class,
                                                            () -> StructScannerTestSupport.invoke("scanStruct", Set.class,
                                                                                                 types(types)));
        assertTrue(exception.getMessage(), exception.getMessage().contains(expectedPath));
        for (Class<?> type : types) assertNull(StructContext.getStructDefinition(type));
    }

    private static Set<Class<?>> types(Class<?>... types) {
        return new LinkedHashSet<>(Set.of(types));
    }

    private static void scan(Class<?>... types) {
        StructScannerTestSupport.invoke("scanStruct", Set.class, types(types));
    }
}
