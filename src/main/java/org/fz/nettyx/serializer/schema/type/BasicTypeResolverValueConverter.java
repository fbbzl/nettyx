package org.fz.nettyx.serializer.schema.type;

import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.introspect.AnnotatedField;
import com.fasterxml.jackson.databind.introspect.AnnotatedMember;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.google.common.base.CaseFormat;
import com.google.common.base.CharMatcher;
import com.google.common.base.Defaults;
import com.google.common.base.Splitter;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Maps;
import com.google.common.primitives.Doubles;
import com.google.common.primitives.Floats;
import com.google.common.primitives.Ints;
import com.google.common.primitives.Longs;
import com.google.common.primitives.Primitives;
import com.google.common.primitives.Shorts;

import java.lang.reflect.Array;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.text.ParseException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

final class BasicTypeResolverValueConverter
{
    private static final ImmutableSet<Class<?>> NUMERIC_TYPES = ImmutableSet.of(
            Byte.class, Short.class, Integer.class, Long.class, Float.class, Double.class,
            BigInteger.class, BigDecimal.class, Number.class);
    private static final ImmutableSet<String> TRUE_WORDS = ImmutableSet.of(
            "true", "yes", "y", "t", "ok", "correct", "success", "on", "1",
            "是", "对", "真", "對", "正确", "开", "开启", "√", "☑");
    private static final CharMatcher BLANK = CharMatcher.forPredicate(c -> Character.isWhitespace(c) || Character.isSpaceChar(c))
            .or(CharMatcher.anyOf("\ufeff\u202a\u0000\u3164\u2800\u200c\u180e"));
    private static final CharMatcher EXPONENT = CharMatcher.anyOf("eE");
    private static final CharMatcher WIDE_SPACES = CharMatcher.anyOf("\u3000\u00a0\u2007\u202f");
    private static final CharMatcher WIDE_TEXT = CharMatcher.inRange('\uff01', '\uff5e').or(WIDE_SPACES);
    private static final Splitter COLLECTION_ITEMS = Splitter.on(',').trimResults(BLANK).omitEmptyStrings();

    private BasicTypeResolverValueConverter()
    {
    }

    @SuppressWarnings("unchecked")
    static <T> T convert(Class<T> target, Object value)
    {
        Object source = value instanceof Optional<?> optional ? optional.orElse(null) : value;
        if (source == null || source.equals(null)) return null;

        Class<T> boxed = Primitives.wrap(target);
        if (boxed == String.class || boxed == CharSequence.class) return boxed.cast(asText(source));
        if (boxed.isInstance(source)) return boxed.cast(source);
        if (NUMERIC_TYPES.contains(boxed)) {
            // Reflection receives Integer zero for a blank primitive number and applies JDK widening rules.
            boolean primitive = target.isPrimitive();
            Number converted = convertNumber(boxed, source, primitive);
            return primitive ? (T) converted : boxed.cast(converted);
        }
        if (boxed == Boolean.class) {
            boolean flag = source instanceof Number number
                           ? number.doubleValue() != 0
                           : TRUE_WORDS.contains(asText(source).trim().toLowerCase(Locale.getDefault()));
            return boxed.cast(flag);
        }
        if (boxed == Character.class) {
            if (source instanceof Boolean flag) return boxed.cast((char) (flag ? 1 : 0));
            String text = asText(source);
            return BLANK.matchesAllOf(text) ? null : boxed.cast(text.charAt(0));
        }

        if (source instanceof Map<?, ?> properties) {
            T bean = mapToBean(boxed, properties);
            if (bean != null) return bean;
        }
        return CustomTypes.MAPPER.convertValue(source, boxed);
    }

    static <T> T convertQuietly(Class<T> target, Object value)
    {
        try {
            return convert(target, value);
        }
        catch (RuntimeException ignored) {
            return null;
        }
    }

    private static <T> T mapToBean(Class<T> target, Map<?, ?> properties)
    {
        JavaType type = CustomTypes.MAPPER.constructType(target);
        if (type.isAbstract() || type.isContainerType() || type.isEnumType()) return null;

        BeanDescription bean = CustomTypes.MAPPER.getDeserializationConfig().introspect(type);
        if (bean.findDefaultConstructor() == null
            || bean.findProperties().stream().noneMatch(BeanPropertyDefinition::couldDeserialize)) return null;

        Map<String, BeanPropertyDefinition> writable = new HashMap<>();
        for (BeanPropertyDefinition property : bean.findProperties()) {
            if (property.getNonConstructorMutator() != null) writable.put(property.getInternalName(), property);
        }

        Map<String, AnnotatedField> fields = new HashMap<>();
        for (AnnotatedField field : bean.getClassInfo().fields()) {
            if (!Modifier.isTransient(field.getModifiers())) fields.put(field.getName(), field);
        }

        Object instance = bean.instantiateBean(true);
        properties.forEach((key, value) -> {
            if (key == null) return;

            String name = key.toString();
            if (!fields.containsKey(name) && name.indexOf('_') >= 0) {
                name = CaseFormat.LOWER_UNDERSCORE.to(CaseFormat.LOWER_CAMEL, name);
            }

            AnnotatedField field = fields.get(name);
            BeanPropertyDefinition property = writable.get(name);
            if (field != null && property != null
                && (property.hasSetter() || Modifier.isPublic(field.getModifiers()))) {
                setBeanProperty(instance, property.getNonConstructorMutator(), field.getType(), value);
            }
        });
        return target.cast(instance);
    }

    private static void setBeanProperty(Object instance, AnnotatedMember mutator, JavaType target, Object value)
    {
        try {
            mutator.fixAccess(false);
            mutator.setValue(instance, convertBeanProperty(target, value));
        }
        catch (RuntimeException ignored) {
            // A rejected property must not prevent the remaining properties from being written.
        }
    }

    private static Object convertBeanProperty(JavaType target, Object value)
    {
        Class<?> raw = target.getRawClass();
        if (!target.hasGenericTypes()) {
            Object converted = convertQuietly(Primitives.wrap(raw), value);
            return converted == null ? Defaults.defaultValue(raw) : converted;
        }
        try {
            return convertTypedProperty(target, value);
        }
        catch (RuntimeException ignored) {
            return null;
        }
    }

    private static Object convertTypedProperty(JavaType target, Object value)
    {
        if (value == null) return null;

        if (!target.hasGenericTypes()) return convert(target.getRawClass(), value);
        if (target.isMapLikeType() && value instanceof Map<?, ?> entries) {
            return convertTypedMap(target, entries);
        }
        if (!target.isCollectionLikeType()) return CustomTypes.MAPPER.convertValue(value, target);

        JavaType elementType = target.getContentType();
        List<Object> elements = new ArrayList<>();
        if (value instanceof Iterable<?> items) {
            for (Object item : items) elements.add(convertTypedProperty(elementType, item));
        }
        else if (value.getClass().isArray()) {
            for (int i = 0; i < Array.getLength(value); i++) {
                elements.add(convertTypedProperty(elementType, Array.get(value, i)));
            }
        }
        else if (value instanceof CharSequence text) {
            String items = BLANK.trimFrom(text);
            if (items.startsWith("[") && items.endsWith("]")) items = items.substring(1, items.length() - 1);
            for (String item : COLLECTION_ITEMS.split(items)) elements.add(convertTypedProperty(elementType, item));
        }
        else {
            elements.add(convertTypedProperty(elementType, value));
        }

        return target.getRawClass().isInstance(elements) ? elements : CustomTypes.MAPPER.convertValue(elements, target);
    }

    private static Object convertTypedMap(JavaType target, Map<?, ?> entries)
    {
        JavaType keyType = target.getKeyType();
        JavaType valueType = target.getContentType();
        Map<Object, Object> converted = Maps.newLinkedHashMapWithExpectedSize(entries.size());
        entries.forEach((key, value) -> converted.put(convertTypedProperty(keyType, key), convertTypedProperty(valueType, value)));

        return target.getRawClass().isInstance(converted) ? converted : CustomTypes.MAPPER.convertValue(converted, target);
    }

    private static Number convertNumber(Class<?> target, Object source, boolean primitive)
    {
        if (source instanceof byte[] bytes) return decodeNumber(target, bytes);
        if (source instanceof Boolean flag) source = flag ? 1 : 0;
        if (source instanceof Enum<?> item) source = item.ordinal();
        if (target == Integer.class || target == Long.class) {
            if (source instanceof Date date) source = date.getTime();
            if (source instanceof Calendar calendar) source = calendar.getTimeInMillis();
            if (source instanceof TemporalAccessor temporal) source = epochMillis(temporal);
        }
        if (source instanceof Number number) return narrowNumber(target, number);

        String text = BLANK.trimFrom(asText(source));
        if (text.isEmpty()) {
            if (target == BigDecimal.class) return BigDecimal.ZERO;
            if (target == BigInteger.class) return BigInteger.ZERO;
            return primitive ? 0 : null;
        }

        // Boxed conversions allow a trailing numeric type suffix.
        if (!primitive && text.length() > 1 && "dDfFlL".indexOf(text.charAt(text.length() - 1)) >= 0) {
            text = text.substring(0, text.length() - 1);
        }
        return parseNumber(target, text);
    }

    private static Number narrowNumber(Class<?> target, Number number)
    {
        if (target == Byte.class) return number.byteValue();
        if (target == Short.class) return number.shortValue();
        if (target == Integer.class) return number.intValue();
        if (target == Long.class) return number.longValue();
        if (target == Float.class) return number.floatValue();
        if (target == Double.class) return number instanceof Float ? Double.parseDouble(number.toString()) : number.doubleValue();
        if (target == BigInteger.class) return new BigInteger(number.toString());
        if (target == BigDecimal.class) return decimalNumber(number);
        return number;
    }

    private static BigDecimal decimalNumber(Number number)
    {
        if ((number instanceof Double value && !Double.isFinite(value))
            || (number instanceof Float floatValue && !Float.isFinite(floatValue))) {
            throw new IllegalArgumentException("Number is invalid!");
        }
        return new BigDecimal(number.toString());
    }

    private static Number decodeNumber(Class<?> target, byte[] bytes)
    {
        if (target == Byte.class) return bytes[0];
        if (target == Short.class) return Shorts.fromBytes(bytes[1], bytes[0]);
        if (target == Integer.class || target == Float.class) {
            int bits = Ints.fromBytes(bytes[3], bytes[2], bytes[1], bytes[0]);
            if (target == Float.class) return Float.intBitsToFloat(bits);
            return bits;
        }

        long bits = Longs.fromBytes(bytes[7], bytes[6], bytes[5], bytes[4], bytes[3], bytes[2], bytes[1], bytes[0]);
        if (target == Long.class) return bits;
        if (target == BigInteger.class) return BigInteger.valueOf(bits);
        double number = Double.longBitsToDouble(bits);
        return target == BigDecimal.class ? decimalNumber(number) : number;
    }

    private static Number parseNumber(Class<?> target, String text)
    {
        if (target == Integer.class) {
            if (text.regionMatches(true, 0, "0x", 0, 2)) return Integer.parseInt(text.substring(2), 16);
            if (EXPONENT.matchesAnyOf(text)) throw new NumberFormatException("Unsupported int format: [" + text + "]");
        }
        if (target == Long.class && text.startsWith("0x")) return Long.parseLong(text.substring(2), 16);
        if (target == BigInteger.class) return new BigInteger(text);

        try {
            if (target == Byte.class) return Byte.valueOf(text);
            if (target == Short.class) return Short.valueOf(text);
            if (target == Integer.class) return Integer.valueOf(text);
            if (target == Long.class) return Long.valueOf(text);
            if (target == BigDecimal.class) return new BigDecimal(text);
        }
        catch (NumberFormatException ignored) {
            // A locale formatted value can require the fallback.
        }
        if (target == Float.class) {
            Float parsed = Floats.tryParse(text.trim());
            if (parsed != null) return parsed;
        }
        if (target == Double.class) {
            Double parsed = Doubles.tryParse(text.trim());
            if (parsed != null) return parsed;
        }
        return narrowNumber(target, parseLocalizedNumber(text));
    }

    private static Number parseLocalizedNumber(String text)
    {
        if (text.regionMatches(true, 0, "0x", 0, 2)) return Long.parseLong(text.substring(2), 16);
        String number = toAsciiWidth(text.startsWith("+") ? text.substring(1) : text);
        if (EXPONENT.matchesAnyOf(number)) {
            try {
                return new BigDecimal(number);
            }
            catch (NumberFormatException ignored) {
                // Locale formatted numbers can still have valid numeric prefixes.
            }
        }

        NumberFormat format = NumberFormat.getInstance();
        if (format instanceof DecimalFormat decimalFormat) decimalFormat.setParseBigDecimal(true);
        try {
            return format.parse(number);
        }
        catch (ParseException error) {
            NumberFormatException failure = new NumberFormatException(error.getMessage());
            failure.initCause(error);
            throw failure;
        }
    }

    private static String toAsciiWidth(String text)
    {
        int start = WIDE_TEXT.indexIn(text);
        if (start < 0) return text;

        char[] characters = text.toCharArray();
        for (int index = start; index < characters.length; index++) {
            char character = characters[index];
            if (WIDE_SPACES.matches(character)) characters[index] = ' ';
            else if (character >= '\uff01' && character <= '\uff5e') characters[index] = (char) (character - 0xfee0);
        }
        return new String(characters);
    }

    private static long epochMillis(TemporalAccessor temporal)
    {
        Instant instant = switch (temporal) {
            case LocalDateTime dateTime -> dateTime.atZone(ZoneId.systemDefault()).toInstant();
            case LocalDate date -> date.atStartOfDay(ZoneId.systemDefault()).toInstant();
            case LocalTime time -> time.atDate(LocalDate.now()).atZone(ZoneId.systemDefault()).toInstant();
            case OffsetTime time -> time.atDate(LocalDate.now()).toInstant();
            default -> Instant.from(temporal);
        };
        return instant.toEpochMilli();
    }

    private static String asText(Object value)
    {
        if (!value.getClass().isArray()) return value.toString();

        String array = Arrays.deepToString(new Object[] {value});
        return array.substring(1, array.length() - 1);
    }

    private static final class CustomTypes
    {
        private static final ObjectMapper MAPPER = JsonMapper.builder()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
    }
}
