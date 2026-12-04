package org.fz.nettyx.serializer.struct.basic;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.exception.TooLessBytesException;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.nio.ByteOrder;
import java.util.Objects;

import static lombok.AccessLevel.PROTECTED;

/**
 * The type Basic. The specific implementation can be enhanced
 *
 * @param <V> the type parameter, may be the java type
 * @author fengbinbin
 * @version 1.0
 * @since 2021 /10/22 13:26
 */

@FieldDefaults(level = PROTECTED)
@AllArgsConstructor(access = PROTECTED)
public abstract class Basic<V extends Comparable<V>> implements Comparable<Basic<V>> {

    @Getter
    @Accessors(fluent = true)
    V value;

    protected Basic(ByteBuf byteBuf, ByteOrder byteOrder) {
        try {
            this.value = this.read(byteBuf, byteOrder);
        }
        catch (Exception error) {
            int readableBytes = byteBuf.readableBytes();
            int expectedBytes = size();
            if (readableBytes < expectedBytes) throw new TooLessBytesException(expectedBytes, readableBytes);
            throw error;
        }
    }

    public static int reflectForSize(Class<? extends Basic<?>> basicClass)
    {
        ByteBuf fillingBuf = Unpooled.wrappedBuffer(new byte[128]);
        try
        {
            Constructor<? extends Basic<?>> constructor = basicClass.getConstructor(ByteBuf.class, ByteOrder.class);
            return constructor.newInstance(fillingBuf, ByteOrder.nativeOrder()).size();
        }
        catch (InvocationTargetException error)
        {
            Throwable cause = error.getCause();
            if (cause instanceof TooLessBytesException tooLessBytes) throw tooLessBytes;
            throw new SerializeException("basic [" + basicClass + "] instantiate failed", cause);
        }
        catch (ReflectiveOperationException error)
        {
            throw new SerializeException("basic [" + basicClass + "] instantiate failed", error);
        }
        finally
        {
            fillingBuf.skipBytes(fillingBuf.readableBytes()).release();
        }
    }

    public abstract int size();

    public abstract boolean hasSigned();

    public abstract void write(ByteBuf writingBuf, ByteOrder byteOrder);

    protected abstract V read(ByteBuf readingBuf, ByteOrder byteOrder);

    @Override
    public int hashCode() {
        V v = value();
        return v != null ? v.hashCode() : 0;
    }

    @Override
    public boolean equals(Object anotherObj) {
        if (anotherObj == null) return false;

        if (anotherObj instanceof Basic<?> anotherBasic) {
            if (this.size() != anotherBasic.size()
                ||
                this.hasSigned() != anotherBasic.hasSigned()) {
                return false;
            }

            V thisVal = value();
            Object thatVal = anotherBasic.value();
            return Objects.equals(thisVal, thatVal);
        }
        return false;
    }

    @Override
    public int compareTo(Basic<V> anotherBasic) {
        V thisVal = value();
        V thatVal = anotherBasic.value();
        if (thisVal == null) throw new IllegalArgumentException("this value is null");
        if (thatVal == null) throw new IllegalArgumentException("another value is null");
        return thisVal.compareTo(thatVal);
    }
}
