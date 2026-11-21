package org.fz.nettyx.channel.serial;

import gnu.io.SerialPort;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.exception.UnknownConfigException;

/**
 * Common data bits for serial device connections.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2024/3/1 14:44
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public enum SerialDataBits
{

    // jSerialComm takes the number of data bits per word directly.
    DATA_BITS_5(SerialPort.DATABITS_5, 5),
    DATA_BITS_6(SerialPort.DATABITS_6, 6),
    DATA_BITS_7(SerialPort.DATABITS_7, 7),
    DATA_BITS_8(SerialPort.DATABITS_8, 8);

    int rxtxValue;
    int jscValue;

    public static SerialDataBits valueOfRxtx(int value)
    {
        for (SerialDataBits dataBit : values()) if (dataBit.rxtxValue == value) return dataBit;

        throw new UnknownConfigException(SerialDataBits.class.getSimpleName(), value);
    }

    public static SerialDataBits valueOfJsc(int value)
    {
        for (SerialDataBits dataBit : values()) if (dataBit.jscValue == value) return dataBit;

        throw new UnknownConfigException(SerialDataBits.class.getSimpleName(), value);
    }
}
