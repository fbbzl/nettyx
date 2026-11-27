package org.fz.nettyx.channel.serial;

import com.fazecast.jSerialComm.SerialPort;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.exception.UnknownConfigException;

/**
 * Common stop bits for serial device connections.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2024/3/1 14:44
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public enum SerialStopBits
{

    STOP_BITS_1(gnu.io.SerialPort.STOPBITS_1, SerialPort.ONE_STOP_BIT),
    STOP_BITS_2(gnu.io.SerialPort.STOPBITS_2, SerialPort.TWO_STOP_BITS),
    STOP_BITS_1_5(gnu.io.SerialPort.STOPBITS_1_5, SerialPort.ONE_POINT_FIVE_STOP_BITS);

    int rxtxValue;
    int jscValue;

    public static SerialStopBits valueOfRxtx(int value)
    {
        for (SerialStopBits stopBit : values()) if (stopBit.rxtxValue == value) return stopBit;

        throw new UnknownConfigException(SerialStopBits.class.getSimpleName(), value);
    }

    public static SerialStopBits valueOfJsc(int value)
    {
        for (SerialStopBits stopBit : values()) if (stopBit.jscValue == value) return stopBit;

        throw new UnknownConfigException(SerialStopBits.class.getSimpleName(), value);
    }
}
