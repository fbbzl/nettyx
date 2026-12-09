package org.fz.nettyx.serializer.struct;

import com.google.common.reflect.TypeToken;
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
import org.fz.nettyx.serializer.struct.basic.c.signed.CChar;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;
import org.fz.nettyx.serializer.struct.basic.c.signed.CLong4;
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
                fieldCase("four nested boxes", new TypeToken<
                        GenericBox<GenericBox<GenericBox<GenericBox<CInt>>>>>() {}.getType(),
                          GenericBox.class, "value", new TypeToken<GenericBox<GenericBox<GenericBox<CInt>>>>() {}.getType()),
                fieldCase("pair first nested branch", new TypeToken<
                        GenericPair<GenericBox<GenericPair<CInt, CChar>>, GenericTriple<CChar, CInt, CLong4>>>() {}.getType(),
                          GenericPair.class, "first", new TypeToken<GenericBox<GenericPair<CInt, CChar>>>() {}.getType()),
                fieldCase("pair second nested branch", new TypeToken<
                        GenericPair<GenericBox<GenericPair<CInt, CChar>>, GenericTriple<CChar, CInt, CLong4>>>() {}.getType(),
                          GenericPair.class, "second", new TypeToken<GenericTriple<CChar, CInt, CLong4>>() {}.getType()),
                fieldCase("pair first swapped", new TypeToken<
                        GenericPair<GenericBox<CChar>, GenericBox<CInt>>>() {}.getType(),
                          GenericPair.class, "first", new TypeToken<GenericBox<CChar>>() {}.getType()),
                fieldCase("pair second swapped", new TypeToken<
                        GenericPair<GenericBox<CChar>, GenericBox<CInt>>>() {}.getType(),
                          GenericPair.class, "second", new TypeToken<GenericBox<CInt>>() {}.getType()),
                fieldCase("triple first", new TypeToken<
                        GenericTriple<GenericBox<CChar>, GenericPair<CInt, CChar>, GenericBox<GenericBox<CLong4>>>>()
                        {}.getType(), GenericTriple.class, "first", new TypeToken<GenericBox<CChar>>() {}.getType()),
                fieldCase("triple second", new TypeToken<
                        GenericTriple<GenericBox<CChar>, GenericPair<CInt, CChar>, GenericBox<GenericBox<CLong4>>>>()
                        {}.getType(), GenericTriple.class, "second", new TypeToken<GenericPair<CInt, CChar>>() {}.getType()),
                fieldCase("triple third", new TypeToken<
                        GenericTriple<GenericBox<CChar>, GenericPair<CInt, CChar>, GenericBox<GenericBox<CLong4>>>>()
                        {}.getType(), GenericTriple.class, "third", new TypeToken<GenericBox<GenericBox<CLong4>>>() {}.getType()),
                fieldCase("fixed generic array", new TypeToken<
                        GenericStructArrayBean<GenericBox<GenericPair<CInt, CChar>>>>() {}.getType(),
                          GenericStructArrayBean.class, "fixed",
                          new TypeToken<GenericBox<GenericPair<CInt, CChar>>[]>() {}.getType()),
                fieldCase("flexible generic array", new TypeToken<
                        GenericStructArrayBean<GenericBox<GenericPair<CInt, CChar>>>>() {}.getType(),
                          GenericStructArrayBean.class, "flexible",
                          new TypeToken<GenericBox<GenericPair<CInt, CChar>>[]>() {}.getType()),
                fieldCase("inherited nested first", new TypeToken<
                        Hierarchy<GenericBox<CChar>, GenericBox<CInt>>>() {}.getType(), Base.class, "first",
                          new TypeToken<GenericPair<GenericBox<GenericBox<CInt>>, GenericBox<CChar>>>() {}.getType()),
                fieldCase("inherited nested second", new TypeToken<
                        Hierarchy<GenericBox<CChar>, GenericBox<CInt>>>() {}.getType(), Base.class, "second",
                          new TypeToken<GenericBox<GenericBox<CInt>>>() {}.getType()),
                fieldCase("concrete inherited first", ConcreteHierarchy.class, Base.class, "first",
                          new TypeToken<GenericPair<GenericBox<CInt>, CChar>>() {}.getType()),
                fieldCase("concrete inherited second", ConcreteHierarchy.class, Base.class, "second",
                          new TypeToken<GenericBox<CInt>>() {}.getType()),
                fieldCase("inherited generic array", new TypeToken<WrappedArray<GenericPair<CInt, CChar>>>() {}.getType(),
                          FixedArray.class, "values", new TypeToken<GenericBox<GenericPair<CInt, CChar>>[]>() {}.getType()),
                fieldCase("array of generic arrays", new TypeToken<FixedArray<FixedArray<GenericBox<CInt>>>>()
                        {}.getType(), FixedArray.class, "values", new TypeToken<FixedArray<GenericBox<CInt>>[]>() {}.getType()),
                fieldCase("nested upper wildcard captured", new TypeToken<GenericBox<
                        GenericPair<? extends GenericBox<CInt>, CChar>>>() {}.getType(), GenericBox.class, "value",
                          new TypeToken<GenericPair<? extends GenericBox<CInt>, CChar>>() {}.getType()),
                fieldCase("nested lower wildcard preserved", new TypeToken<GenericBox<
                        GenericPair<CInt, ? super GenericBox<CChar>>>>() {}.getType(), GenericBox.class, "value",
                          new TypeToken<GenericPair<CInt, ? super GenericBox<CChar>>>() {}.getType()),
                fieldCase("upper capture and lower wildcard bounds", new TypeToken<GenericBox<
                        GenericPair<? extends GenericBox<CInt>, ? super GenericBox<CChar>>>>() {}.getType(),
                          GenericBox.class, "value", new TypeToken<
                        GenericPair<? extends GenericBox<CInt>, ? super GenericBox<CChar>>>() {}.getType()),
                fieldCase("array as nested argument preserved", new TypeToken<
                        GenericBox<GenericPair<CInt[], CChar>>>() {}.getType(), GenericBox.class, "value",
                          new TypeToken<GenericPair<CInt[], CChar>>() {}.getType()),
                fieldCase("array argument inside generic array", new TypeToken<
                        FixedArray<GenericBox<CInt[]>>>() {}.getType(), FixedArray.class, "values",
                          new TypeToken<GenericBox<CInt[]>[]>() {}.getType()),
                fieldCase("repeated inherited argument", new TypeToken<
                        Middle<GenericBox<CInt>, GenericBox<CChar>>>() {}.getType(), Base.class, "first",
                          new TypeToken<GenericPair<GenericBox<CInt>, GenericBox<CChar>>>() {}.getType()),
                fieldCase("type variables with same name stay scoped", new TypeToken<
                        Middle<GenericBox<CInt>, GenericBox<CChar>>>() {}.getType(), Base.class, "second",
                          new TypeToken<GenericBox<CInt>>() {}.getType()),
                fieldCase("inherited branch as type argument", new TypeToken<
                        Hierarchy<FixedArray<CChar>, GenericPair<CInt, CChar>>>() {}.getType(), Base.class, "second",
                          new TypeToken<GenericBox<GenericPair<CInt, CChar>>>() {}.getType())
        );
    }

    String name;
    Type root;
    Type declared;
    Type expected;

    public DeepGenericTypeResolutionTest(String name, Type root, Type declared, Type expected) {
        this.name = name;
        this.root = root;
        this.declared = declared;
        this.expected = expected;
    }

    @Test
    public void resolvesTheFullNestedTypeAndKeepsItStableOnRepeatedLookup() {
        assertResolvedType(StructContext.resolveType(root, declared));
        assertResolvedType(StructContext.resolveType(root, declared));
        if (expected instanceof GenericArrayType array) {
            assertEquals(name, array.getGenericComponentType(), ToArrayHandler.getComponentType(root, declared));
        }
    }

    private void assertResolvedType(Type actual) {
        if (expected instanceof ParameterizedType pair
            && pair.getActualTypeArguments()[0] instanceof WildcardType wildcard
            && wildcard.getLowerBounds().length == 0) {
            // Upper wildcards become capture variables; their generated names carry no type semantics.
            assertTrue(name, actual instanceof ParameterizedType);
            ParameterizedType resolved = (ParameterizedType) actual;
            assertEquals(name, pair.getRawType(), resolved.getRawType());
            assertEquals(name, pair.getOwnerType(), resolved.getOwnerType());
            Type[] arguments = resolved.getActualTypeArguments();
            assertEquals(name, pair.getActualTypeArguments().length, arguments.length);
            assertTrue(name, arguments[0] instanceof TypeVariable<?>);
            assertArrayEquals(name, wildcard.getUpperBounds(), ((TypeVariable<?>) arguments[0]).getBounds());
            assertEquals(name, pair.getActualTypeArguments()[1], arguments[1]);
        }
        else {
            assertEquals(name, expected, actual);
        }
    }

    private static Object[] fieldCase(String name, Type root, Class<?> owner, String field, Type expected)
            throws NoSuchFieldException {
        return new Object[]{name, root, owner.getDeclaredField(field).getGenericType(), expected};
    }
}