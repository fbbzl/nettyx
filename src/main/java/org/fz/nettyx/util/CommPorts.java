package org.fz.nettyx.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.system.OsInfo;
import cn.hutool.system.SystemUtil;
import lombok.SneakyThrows;
import lombok.experimental.UtilityClass;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import static cn.hutool.core.collection.CollUtil.newArrayList;
import static cn.hutool.core.text.CharSequenceUtil.containsIgnoreCase;


/**
 * Lists local serial ports on Windows and Linux.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 3/31/2022 11:06 AM
 */
@UtilityClass
public final class CommPorts {

    static final OsInfo                 OS_INFO = SystemUtil.getOsInfo();
    static final Supplier<List<String>> GET_COM_PORT;

    static {
        if (OS_INFO.isLinux()) {
            GET_COM_PORT = CommPorts::getComPortsLinux;
        } else if (OS_INFO.isWindows()) {
            GET_COM_PORT = CommPorts::getComPortsWindows;
        }
        // default is linux
        else {
            GET_COM_PORT = CommPorts::getComPortsLinux;
        }
    }

    public static List<String> getLocalComPorts()
    {
        return getLocalComPorts(false);
    }

    public static List<String> getLocalComPorts(boolean usbOnly)
    {
        List<String> commPorts = GET_COM_PORT.get();
        // windows
        if (OS_INFO.isWindows()) return commPorts;

        // linux
        if (usbOnly) CollUtil.filter(commPorts, commPort -> containsIgnoreCase(commPort, "ttyUSB"));

        return commPorts;
    }

    @SneakyThrows(IOException.class)
    public static List<String> getComPortsWindows()
    {
        File regExe = new File(System.getenv("SystemRoot"), "System32\\reg.exe");
        if (!regExe.isAbsolute()) throw new IOException("SystemRoot must be an absolute path");

        List<String>   ports       = new ArrayList<>();
        String         registryKey = "HKEY_LOCAL_MACHINE\\HARDWARE\\DEVICEMAP\\SERIALCOMM";
        ProcessBuilder pb          = new ProcessBuilder(regExe.getPath(), "query", registryKey);
        pb.redirectErrorStream(true);
        Process        process = pb.start();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(process.getInputStream(),
                                                                           StandardCharsets.UTF_8))) {
            String line;
            int    index = 0;
            while ((line = br.readLine()) != null) {
                if (line.isEmpty()) continue;
                if (index != 0) {
                    String[] strs    = line.replaceAll(" +", ",").split(",");
                    String   comPort = strs[strs.length - 1];
                    ports.add(comPort);
                }
                index++;
            }
        } catch (IOException ioException) {
            throw new UnsupportedOperationException("Could not read the Windows registry key " + registryKey, ioException);
        } finally {
            process.destroy();
        }
        return ports;
    }

    public static List<String> getComPortsLinux()
    {
        try {
            String cmd        = "dmesg";
            String execResult = executeLinuxCmd(cmd);

            String[] infos = execResult.split("\\s+");

            Set<String> ttys = new HashSet<>();
            for (String info : infos) {
                if (CharSequenceUtil.containsAny(info, "ttyS", "ttyU")) {
                    String info2   = CharSequenceUtil.removeAll(info, '[', ':', ']');
                    String ttyPath = "/dev/" + info2;

                    File file = new File(ttyPath);
                    if (file.exists()) {
                        ttys.add(ttyPath);
                    }
                }
            }
            return newArrayList(ttys);
        } catch (IOException exception) {
            throw new UnsupportedOperationException("can not find comm-ports please check", exception);
        }
    }

    public static String executeLinuxCmd(String cmd) throws IOException
    {
        Runtime run = Runtime.getRuntime();
        Process process = run.exec(cmd);
        try (InputStream in = process.getInputStream()) {
            StringBuilder out = new StringBuilder();
            byte[]        b   = new byte[8192];
            for (int n; (n = in.read(b)) != -1; ) {
                out.append(new String(b, 0, n));
            }
            return out.toString();
        } finally {
            process.destroy();
        }
    }

}
