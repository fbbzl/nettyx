package org.fz.nettyx.util;

import com.fazecast.jSerialComm.SerialPort;
import lombok.experimental.UtilityClass;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Lists local serial ports on Windows and Linux. Requires jSerialComm at runtime.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 3/31/2022 11:06 AM
 */
@UtilityClass
public final class CommPorts
{
    private static final boolean WINDOWS = File.separatorChar == '\\';

    /**
     * Returns the enumerated serial port identifiers, or an empty list if none are found.
     * Windows identifiers are port names such as {@code COM1}; Linux identifiers are
     * device paths such as {@code /dev/ttyUSB0}.
     *
     * @return a mutable list of port identifiers
     */
    public static List<String> getLocalComPorts()
    {
        SerialPort[] ports = SerialPort.getCommPorts();
        List<String> names = new ArrayList<>(ports.length);
        for (SerialPort port : ports) {
            names.add(WINDOWS ? port.getSystemPortName() : port.getSystemPortPath());
        }
        return names;
    }
}
