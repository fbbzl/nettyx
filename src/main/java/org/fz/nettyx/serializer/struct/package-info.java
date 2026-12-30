/**
 * Binary serialization driven by annotated Java class layouts.
 *
 * <p>{@link StructScanner} discovers annotated classes, {@link StructTypeResolver} resolves generic field types
 * and checks layout dependencies, and {@link StructContext} builds and caches the layouts.
 * A {@link StructContext.StructDefinition} holds the struct type and its ordered fields.
 * Each {@link StructContext.StructDefinition.StructField} describes field access and encoding, including byte order.
 * {@link StructContext.StructDefinition.Category} distinguishes direct basic and struct access from runtime dispatch.
 *
 * <p>{@link StructSerializer} reads and writes objects using those layouts. {@link StructAccessorFactory} generates
 * and caches implementations of {@link StructAccessor} to construct objects and access their fields.
 * {@link StructAccessor.FieldAccessor} handles resolved field types and delegates custom encoding to
 * {@link StructFieldHandler}. The scanner binds {@link AnnotatedStructFieldHandler} implementations by annotation.
 *
 * <p>The type resolver uses {@code ResolutionKey} to cache resolved types and {@code LayoutUse} to track
 * the layout validation path. The accessor factory's {@code Primitive} record describes the wrapper
 * and unboxing method used by generated accessors.
 */
package org.fz.nettyx.serializer.struct;
