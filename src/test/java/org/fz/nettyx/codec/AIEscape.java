package org.fz.nettyx.codec;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;

import java.util.HashMap;
import java.util.Map;

/**
 * Demonstrates replacing matched byte sequences using a configured escape map.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2025-05-23
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AIEscape {

    // Escape mappings
    Map<byte[], byte[]> escapeMappings;
    // Unescape mappings
    Map<byte[], byte[]> unescapeMappings;

    public AIEscape(Map<byte[], byte[]> escapeMappings) {
        this.escapeMappings = escapeMappings;
        this.unescapeMappings = new HashMap<>();
        for (Map.Entry<byte[], byte[]> entry : escapeMappings.entrySet()) {
            this.unescapeMappings.put(entry.getValue(), entry.getKey());
        }
    }

    // Escape a message
    public ByteBuf escape(ByteBuf message) {
        ByteBuf output = Unpooled.buffer(message.readableBytes() * 2); // Reserve initial capacity for escaping every byte
        int readerIndex = message.readerIndex();
        int writerIndex = message.writerIndex();

        for (int i = readerIndex; i < writerIndex; i++) {
            byte currentByte = message.getByte(i);
            boolean matched = false;

            for (Map.Entry<byte[], byte[]> entry : escapeMappings.entrySet()) {
                byte[] key = entry.getKey();
                if (message.getByte(i) == key[0] && key.length == 1) {
                    output.writeBytes(entry.getValue());
                    matched = true;
                    break;
                } else if (message.getByte(i) == key[0] && i + key.length <= writerIndex) {
                    boolean fullMatch = true;
                    for (int j = 1; j < key.length; j++) {
                        if (message.getByte(i + j) != key[j]) {
                            fullMatch = false;
                            break;
                        }
                    }
                    if (fullMatch) {
                        output.writeBytes(entry.getValue());
                        i += key.length - 1; // Skip bytes already matched
                        matched = true;
                        break;
                    }
                }
            }

            if (!matched) {
                output.writeByte(currentByte); // Preserve unmatched bytes
            }
        }

        return output;
    }
}
