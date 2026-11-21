package org.fz.nettyx.serializer.struct;

import cn.hutool.core.lang.TypeReference;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.beanmodel.generic.GenericStructArrayBean;
import org.fz.nettyx.beanmodel.generic.deep.NestedGenericFixtures.Base;
import org.fz.nettyx.beanmodel.generic.deep.NestedGenericFixtures.ConcreteHierarchy;
import org.fz.nettyx.beanmodel.generic.deep.NestedGenericFixtures.FixedArray;
import org.fz.nettyx.beanmodel.generic.deep.NestedGenericFixtures.Hierarchy;
import org.fz.nettyx.beanmodel.generic.deep.NestedGenericFixtures.Middle;
import org.fz.nettyx.beanmodel.generic.deep.NestedGenericFixtures.WrappedArray;
import org.fz.nettyx.codec.model.GenericBox;
import org.fz.nettyx.codec.model.GenericPair;
import org.fz.nettyx.codec.model.GenericTriple;
import org.fz.nettyx.serializer.basic.c.signed.CChar;
import org.fz.nettyx.serializer.basic.c.signed.CInt;
import org.fz.nettyx.serializer.basic.c.signed.CLong4;
import org.fz.nettyx.serializer.struct.annotation.ToArray.ToArrayHandler;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Checks that repeated resolution returns the complete type of a deeply nested generic field.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-11-11
 */
@RunWith(Parameterized.class)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DeepGenericTypeResolutionTest {

    @Parameterized.Parameters(name = "{0}")
    public static List<Object[]> cases() throws Exception {
        return List.of(
                fieldCase("four nested boxes", new TypeReference<
                        GenericBox<GenericBox<GenericBox<GenericBox<CInt>>>>>() {},
                          GenericBox.class, "value", new TypeReference<GenericBox<GenericBox<GenericBox<CInt>>>>() {}),
                fieldCase("pair first nested branch", new TypeReference<
                        GenericPair<GenericBox<GenericPair<CInt, CChar>>, GenericTriple<CChar, CInt, CLong4>>>() {},
                          GenericPair.class, "first", new TypeReference<GenericBox<GenericPair<CInt, CChar>>>() {}),
                fieldCase("pair second nested branch", new TypeReference<
                        GenericPair<GenericBox<GenericPair<CInt, CChar>>, GenericTriple<CChar, CInt, CLong4>>>() {},
                          GenericPair.class, "second", new TypeReference<GenericTriple<CChar, CInt, CLong4>>() {}),
                fieldCase("pair first swapped", new TypeReference<
                        GenericPair<GenericBox<CChar>, GenericBox<CInt>>>() {},
                          GenericPair.class, "first", new TypeReference<GenericBox<CChar>>() {}),
                fieldCase("pair second swapped", new TypeReference<
                        GenericPair<GenericBox<CChar>, GenericBox<CInt>>>() {},
                          GenericPair.class, "second", new TypeReference<GenericBox<CInt>>() {}),
                fieldCase("triple first", new TypeReference<
                        GenericTriple<GenericBox<CChar>, GenericPair<CInt, CChar>, GenericBox<GenericBox<CLong4>>>>()
                        {}, GenericTriple.class, "first", new TypeReference<GenericBox<CChar>>() {}),
                fieldCase("triple second", new TypeReference<
                        GenericTriple<GenericBox<CChar>, GenericPair<CInt, CChar>, GenericBox<GenericBox<CLong4>>>>()
                        {}, GenericTriple.class, "second", new TypeReference<GenericPair<CInt, CChar>>() {}),
                fieldCase("triple third", new TypeReference<
                        GenericTriple<GenericBox<CChar>, GenericPair<CInt, CChar>, GenericBox<GenericBox<CLong4>>>>()
                        {}, GenericTriple.class, "third", new TypeReference<GenericBox<GenericBox<CLong4>>>() {}),
                fieldCase("fixed generic array", new TypeReference<
                        GenericStructArrayBean<GenericBox<GenericPair<CInt, CChar>>>>() {},
                          GenericStructArrayBean.class, "fixed",
                          new TypeReference<GenericBox<GenericPair<CInt, CChar>>[]>() {}),
                fieldCase("flexible generic array", new TypeReference<
                        GenericStructArrayBean<GenericBox<GenericPair<CInt, CChar>>>>() {},
                          GenericStructArrayBean.class, "flexible",
                          new TypeReference<GenericBox<GenericPair<CInt, CChar>>[]>() {}),
                fieldCase("inherited nested first", new TypeReference<
                        Hierarchy<GenericBox<CChar>, GenericBox<CInt>>>() {}, Base.class, "first",
                          new TypeReference<GenericPair<GenericBox<GenericBox<CInt>>, GenericBox<CChar>>>() {}),
                fieldCase("inherited nested second", new TypeReference<
                        Hierarchy<GenericBox<CChar>, GenericBox<CInt>>>() {}, Base.class, "second",
                          new TypeReference<GenericBox<GenericBox<CInt>>>() {}),
                fieldCase("concrete inherited first", ConcreteHierarchy.class, Base.class, "first",
                          new TypeReference<GenericPair<GenericBox<CInt>, CChar>>() {}),
                fieldCase("concrete inherited second", ConcreteHierarchy.class, Base.class, "second",
                          new TypeReference<GenericBox<CInt>>() {}),
                fieldCase("inherited generic array", new TypeReference<WrappedArray<GenericPair<CInt, CChar>>>() {},
                          FixedArray.class, "values", new TypeReference<GenericBox<GenericPair<CInt, CChar>>[]>() {}),
                fieldCase("array of generic arrays", new TypeReference<FixedArray<FixedArray<GenericBox<CInt>>>>()
                        {}, FixedArray.class, "values", new TypeReference<FixedArray<GenericBox<CInt>>[]>() {}),
                fieldCase("nested upper wildcard captured", new TypeReference<GenericBox<
                        GenericPair<? extends GenericBox<CInt>, CChar>>>() {}, GenericBox.class, "value",
                          new TypeReference<GenericPair<? extends GenericBox<CInt>, CChar>>() {}),
                fieldCase("nested lower wildcard preserved", new TypeReference<GenericBox<
                        GenericPair<CInt, ? super GenericBox<CChar>>>>() {}, GenericBox.class, "value",
                          new TypeReference<GenericPair<CInt, ? super GenericBox<CChar>>>() {}),
                fieldCase("upper capture and lower wildcard bounds", new TypeReference<GenericBox<
                        GenericPair<? extends GenericBox<CInt>, ? super GenericBox<CChar>>>>() {},
                          GenericBox.class, "value", new TypeReference<
                        GenericPair<? extends GenericBox<CInt>, ? super GenericBox<CChar>>>() {}),
                fieldCase("array as nested argument preserved", new TypeReference<
                        GenericBox<GenericPair<CInt[], CChar>>>() {}, GenericBox.class, "value",
                          new TypeReference<GenericPair<CInt[], CChar>>() {}),
                fieldCase("array argument inside generic array", new TypeReference<
                        FixedArray<GenericBox<CInt[]>>>() {}, FixedArray.class, "values",
                          new TypeReference<GenericBox<CInt[]>[]>() {}),
                fieldCase("repeated inherited argument", new TypeReference<
                        Middle<GenericBox<CInt>, GenericBox<CChar>>>() {}, Base.class, "first",
                          new TypeReference<GenericPair<GenericBox<CInt>, GenericBox<CChar>>>() {}),
                fieldCase("type variables with same name stay scoped", new TypeReference<
                        Middle<GenericBox<CInt>, GenericBox<CChar>>>() {}, Base.class, "second",
                          new TypeReference<GenericBox<CInt>>() {}),
                fieldCase("inherited branch as type argument", new TypeReference<
                        Hierarchy<FixedArray<CChar>, GenericPair<CInt, CChar>>>() {}, Base.class, "second",
                          new TypeReference<GenericBox<GenericPair<CInt, CChar>>>() {})
        );
    }

    Type root;
    Type declared;
    Type expected;

    public DeepGenericTypeResolutionTest(String name, Type root, Type declared, Type expected) {
        this.root = root;
        this.declared = declared;
        this.expected = expected;
    }

    @Test
    public void resolvesTheFullNestedTypeAndKeepsItStableOnRepeatedLookup() {
        assertResolvedType(StructContext.resolveType(root, declared));
        assertResolvedType(StructContext.resolveType(root, declared));
        if (expected instanceof GenericArrayType array) {
            assertEquals(array.getGenericComponentType(), ToArrayHandler.getComponentType(root, declared));
        }
    }

    private void assertResolvedType(Type actual) {
        if (expected instanceof ParameterizedType pair
            && pair.getActualTypeArguments()[0] instanceof WildcardType wildcard
            && wildcard.getLowerBounds().length == 0) {
            // Upper wildcards become capture variables; their generated names carry no type semantics.
            assertTrue(actual instanceof ParameterizedType);
            ParameterizedType resolved = (ParameterizedType) actual;
            assertEquals(pair.getRawType(), resolved.getRawType());
            assertEquals(pair.getOwnerType(), resolved.getOwnerType());
            Type[] arguments = resolved.getActualTypeArguments();
            assertEquals(pair.getActualTypeArguments().length, arguments.length);
            assertTrue(arguments[0] instanceof TypeVariable<?>);
            assertArrayEquals(wildcard.getUpperBounds(), ((TypeVariable<?>) arguments[0]).getBounds());
            assertEquals(pair.getActualTypeArguments()[1], arguments[1]);
        }
        else {
            assertEquals(expected, actual);
        }
    }

    private static Object[] fieldCase(String name, Type root, Class<?> owner, String field, Type expected)
            throws NoSuchFieldException {
        return new Object[]{name, unwrap(root), owner.getDeclaredField(field).getGenericType(), unwrap(expected)};
    }

    private static Type unwrap(Type type) {
        return type instanceof TypeReference<?> reference ? reference.getType() : type;
    }
}