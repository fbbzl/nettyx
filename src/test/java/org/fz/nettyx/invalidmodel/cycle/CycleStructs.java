package org.fz.nettyx.invalidmodel.cycle;

import lombok.Data;
import lombok.EqualsAndHashCode;
import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.fz.nettyx.serializer.struct.annotation.ToArray;
import org.fz.nettyx.serializer.struct.basic.c.signed.CChar;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;

/**
 * Groups struct dependency graphs for cycle and registration validation.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-29
 */
public final class CycleStructs {

    private CycleStructs() {}

    /**
     * Creates a direct cycle through a field of its own type.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class Self {
        private Self value;
    }

    /**
     * References {@code MutualB} in a two-type cycle.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class MutualA {
        private MutualB b;
    }

    /**
     * Closes the two-type cycle by referencing {@code MutualA}.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class MutualB {
        private MutualA a;
    }

    /**
     * Starts the three-type cycle with a reference to {@code LevelB}.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class LevelA {
        private LevelB b;
    }

    /**
     * Connects {@code LevelA} to {@code LevelC} in the three-type cycle.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class LevelB {
        private LevelC c;
    }

    /**
     * Closes the three-type cycle with a reference to {@code LevelA}.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class LevelC {
        private LevelA a;
    }

    /**
     * Creates a self-reference through a fixed array element.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class ArraySelf {
        @ToArray(length = 1)
        private ArraySelf[] children;
    }

    /**
     * Creates a direct cycle through the same parameterized struct type.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class GenericSelf<T> {
        private GenericSelf<T> next;
    }

    /**
     * Creates an indirect cycle by passing itself as the value type of a generic box.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class GenericOwner {
        private GenericBox<GenericOwner> box;
    }

    /**
     * Provides the generic value field that resolves back to {@code GenericOwner}.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class GenericBox<T> {
        private T value;
    }

    /**
     * Creates an indirect cycle by passing itself as the element type of a boxed array.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class GenericArrayOwner {
        private GenericArrayBox<GenericArrayOwner> box;
    }

    /**
     * Provides the generic array field whose element type resolves back to {@code GenericArrayOwner}.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class GenericArrayBox<T> {
        @ToArray(length = 1)
        private T[] values;
    }

    /**
     * References a struct registered in a separate scan to exercise cross-scan cycle detection.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class CrossBatchA {
        private CrossBatchB b;
    }

    /**
     * Closes the cycle across scan batches by referencing {@code CrossBatchA}.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class CrossBatchB {
        private CrossBatchA a;
    }

    /**
     * References a struct that is deliberately omitted from the registration batch.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class MissingDefinitionRoot {
        private MissingDefinitionLeaf leaf;
    }

    /**
     * Provides the referenced struct left unregistered in the missing-definition test.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class MissingDefinitionLeaf {
        private CInt value;
    }

    /**
     * Applies the array annotation to a scalar string to exercise scan validation.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class NonArrayAnnotation {
        @ToArray(length = 1)
        private String value;
    }

    /**
     * References the same leaf directly through an array and indirectly through a branch.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class AcyclicRoot {
        private AcyclicBranch branch;

        @ToArray(length = 1)
        private AcyclicLeaf[] leaves;
    }

    /**
     * Provides the indirect path from the acyclic root to the shared leaf.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class AcyclicBranch {
        private AcyclicLeaf leaf;
    }

    /**
     * Provides the integer leaf shared by two paths in the acyclic graph.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class AcyclicLeaf {
        private CInt value;
    }

    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class NestedGenericBox {
        private GenericBox<GenericBox<CInt>> box;
    }

    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class NestedGenericBridge {
        private GenericBox<GenericBridge<CInt>> box;
    }

    @Struct(endian = Struct.Endian.BE)
    public static class GenericBridge<T> extends GenericBox<GenericBox<T>> {}

    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class PhantomOwner {
        private Phantom<PhantomOwner> phantom;
    }

    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class Phantom<T> {
        private CInt value;
    }

    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class ExpandingGeneric<T> {
        private ExpandingGeneric<GenericBox<T>> next;
    }

    // Sorts before AliasParent and AliasSubclass so validation follows the concrete binding first.
    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class AliasCycleRoot {
        private AliasParent<AcyclicLeaf> parent;
    }

    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class AliasParent<T> {
        private AliasSubclass<T> child;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Struct(endian = Struct.Endian.BE)
    public static class AliasSubclass<U> extends AliasParent<U> {
        private U value;
    }

    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class FlexibleTail {
        @ToArray(flexible = true)
        private CChar[] payload;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Struct(endian = Struct.Endian.BE)
    public static class FlexibleMiddle extends FlexibleTail {
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Struct(endian = Struct.Endian.BE)
    public static class FlexibleGrandchild extends FlexibleMiddle {
        @ToArray(flexible = true)
        private CChar[] extraPayload;
    }

    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class EmptyStructParent {
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Struct(endian = Struct.Endian.BE)
    public static class FirstFlexibleSibling extends EmptyStructParent {
        @ToArray(flexible = true)
        private CChar[] firstPayload;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Struct(endian = Struct.Endian.BE)
    public static class SecondFlexibleSibling extends EmptyStructParent {
        @ToArray(flexible = true)
        private CChar[] secondPayload;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Struct(endian = Struct.Endian.BE)
    public static class HeaderBeforeInheritedTail extends FlexibleTail {
        private CChar header;
    }

    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class Checksum {
        private CChar checksum;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @Struct(endian = Struct.Endian.BE)
    public static class NestedTailBeforeInheritedChecksum extends Checksum {
        private FlexibleTail child;
    }

    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class FixedArrayOfVariableStruct {
        @ToArray(length = 0)
        private FlexibleTail[] skipped;
        private CChar header;
        @ToArray(length = 1)
        private FlexibleTail[] tail;
    }

    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class RepeatedVariableStructs {
        @ToArray(length = 2)
        private FlexibleTail[] tail;
    }

    @Data
    @Struct(endian = Struct.Endian.BE)
    public static class FlexibleArrayOfVariableStructs {
        @ToArray(flexible = true)
        private FlexibleTail[] tail;
    }
}
