/**
 * Readers for JSON, YAML, and XML schema definitions.
 *
 * <p>{@link SchemaParser} defines the parsing contract and shares tree traversal for {@link JsonSchemaParser}
 * and {@link YamlSchemaParser}. {@link XmlSchemaParser} reads the XML tree and keeps element and attribute names
 * in its internal {@code Tag} and {@code Attributes} classes.
 *
 * <p>{@link SchemaFieldParser} validates field options and turns them into schema fields for all formats.
 * Its {@link SchemaFieldParser.FieldSource} record carries the schema name and input location for diagnostics.
 */
package org.fz.nettyx.serializer.schema.parser;