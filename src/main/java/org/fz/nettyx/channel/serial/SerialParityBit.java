package org.fz.nettyx.channel.serial;

import com.fazecast.jSerialComm.SerialPort;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.exception.UnknownConfigException;

/**
 * Common parity bits for serial device connections.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2024/3/1 14:44
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public enum SerialParityBit
{

    NO(gnu.io.SerialPort.PARITY_NONE, SerialPort.NO_PARITY),
    ODD(gnu.io.SerialPort.PARITY_ODD, SerialPort.ODD_PARITY),
    EVEN(gnu.io.SerialPort.PARITY_EVEN, SerialPort.EVEN_PARITY),
    MARK(gnu.io.SerialPort.PARITY_MARK, SerialPort.MARK_PARITY),
    SPACE(gnu.io.SerialPort.PARITY_SPACE, SerialPort.SPACE_PARITY);

    int rxtxValue;
    int jscValue;

    public static SerialParityBit valueOfRxtx(int value)
    {
        for (SerialParityBit parityBit : values()) if (parityBit.rxtxValue == value) return parityBit;

        throw new UnknownConfigException(SerialParityBit.class.getSimpleName(), value);
    }

    public static SerialParityBit valueOfJsc(int value)
    {
        for (SerialParityBit parityBit : values()) if (parityBit.jscValue == value) return parityBit;

        throw new UnknownConfigException(SerialParityBit.class.getSimpleName(), value);
    }
}
