/**
 * Reads XML schema definitions.
 *
 * <p>{@link XmlSchemaParser} collects integer definitions from {@code <types>} documents first,
 * then reads named structure tags under {@code <structs>}. Field types come from element names,
 * and nested structure references use {@code <ref>}. The parser validates length and charset attributes.
 */
package org.fz.nettyx.serializer.schema.parser;
