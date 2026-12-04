package org.fz.nettyx.serializer.schema.type;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.text.CharSequenceUtil;
import com.google.common.base.CharMatcher;
import com.google.common.collect.ImmutableSet;
import com.google.common.primitives.Doubles;
import com.google.common.primitives.Floats;
import com.google.common.primitives.Ints;
import com.google.common.primitives.Longs;
import com.google.common.primitives.Primitives;
import com.google.common.primitives.Shorts;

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
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

final class SchemaScalarValues
{
    private static final ImmutableSet<Class<?>> NUMERIC_TYPES = ImmutableSet.of(
            Byte.class, Short.class, Integer.class, Long.class, Float.class, Double.class,
            BigInteger.class, BigDecimal.class, Number.class);
    private static final CharMatcher EXPONENT = CharMatcher.anyOf("eE");
    private static final CharMatcher WIDE_SPACES = CharMatcher.anyOf("\u3000\u00a0\u2007\u202f");

    private SchemaScalarValues()
    {
    }

    @SuppressWarnings("unchecked")
    static <T> T convert(Class<T> target, Object value)
    {
        Object source = value instanceof Optional<?> optional ? optional.orElse(null) : value;
        if (source == null) return null;

        Class<T> boxed = Primitives.wrap(target);
        if (boxed == String.class || boxed == CharSequence.class) return boxed.cast(asText(source));
        if (boxed.isInstance(source)) return boxed.cast(source);
        if (NUMERIC_TYPES.contains(boxed)) {
            // Reflection receives Integer zero for a blank primitive number and applies JDK widening rules.
            boolean primitive = target.isPrimitive();
            Number converted = convertNumber(boxed, source, primitive);
            return primitive ? (T) converted : boxed.cast(converted);
        }
        if (boxed == Character.class) return boxed.cast(convertCharacter(source));

        throw new IllegalArgumentException("unsupported scalar target [" + target.getName() + "]");
    }

    private static Character convertCharacter(Object source)
    {
        if (source instanceof Boolean flag) return (char) (Boolean.TRUE.equals(flag) ? 1 : 0);
        String text = asText(source);
        return CharSequenceUtil.isBlank(Objects.requireNonNull(text)) ? null : text.charAt(0);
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

    private static Number convertNumber(Class<?> target, Object source, boolean primitive)
    {
        if (source instanceof byte[] bytes) return decodeNumber(target, bytes);
        if (source instanceof Boolean flag) source = Boolean.TRUE.equals(flag) ? 1 : 0;
        if (source instanceof Enum<?> item) source = item.ordinal();
        if (target == Integer.class || target == Long.class) source = normalizeTemporalSource(source);
        if (source instanceof Number number) return narrowNumber(target, number);
        return parseNumberText(target, source, primitive);
    }

    private static Number parseNumberText(Class<?> target, Object source, boolean primitive)
    {
        String text = CharSequenceUtil.trim(asText(source));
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
        if (target == Integer.class) return parseInteger(text);
        if (target == Long.class && text.startsWith("0x")) return Long.parseLong(text.substring(2), 16);
        if (target == BigInteger.class) return new BigInteger(text);

        try {
            if (target == Byte.class) return Byte.valueOf(text);
            if (target == Short.class) return Short.valueOf(text);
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

    private static Integer parseInteger(String text)
    {
        if (text.regionMatches(true, 0, "0x", 0, 2)) return Integer.parseInt(text.substring(2), 16);
        if (EXPONENT.matchesAnyOf(text)) throw new NumberFormatException("Unsupported int format: [" + text + "]");
        try {
            return Integer.valueOf(text);
        }
        catch (NumberFormatException ignored) {
            return parseLocalizedNumber(text).intValue();
        }
    }

    private static Number parseLocalizedNumber(String text)
    {
        if (text.regionMatches(true, 0, "0x", 0, 2)) return Long.parseLong(text.substring(2), 16);
        String number = text.startsWith("+") ? text.substring(1) : text;
        // A stripped sign or suffix can leave only spaces, which toDBC leaves untouched.
        number = CharSequenceUtil.isBlank(number) ? WIDE_SPACES.replaceFrom(number, ' ') : Convert.toDBC(number);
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

    private static Object normalizeTemporalSource(Object source)
    {
        Instant instant = switch (source) {
            // java.sql.Date and java.sql.Time support getTime() but not toInstant().
            case java.util.Date date -> Instant.ofEpochMilli(date.getTime());
            case java.util.Calendar calendar -> calendar.toInstant();
            case TemporalAccessor temporal -> toInstant(temporal);
            default -> null;
        };
        return instant == null ? source : instant.toEpochMilli();
    }

    private static Instant toInstant(TemporalAccessor temporal)
    {
        return switch (temporal) {
            case LocalDateTime dateTime -> dateTime.atZone(ZoneId.systemDefault()).toInstant();
            case LocalDate date -> date.atStartOfDay(ZoneId.systemDefault()).toInstant();
            case LocalTime time -> {
                ZoneId zone = ZoneId.systemDefault();
                yield time.atDate(LocalDate.now(zone)).atZone(zone).toInstant();
            }
            case OffsetTime time -> time.atDate(LocalDate.now(ZoneId.systemDefault())).toInstant();
            default -> Instant.from(temporal);
        };
    }

    private static String asText(Object value)
    {
        if (!value.getClass().isArray()) return value.toString();

        String array = Arrays.deepToString(new Object[] {value});
        return array.substring(1, array.length() - 1);
    }

}
