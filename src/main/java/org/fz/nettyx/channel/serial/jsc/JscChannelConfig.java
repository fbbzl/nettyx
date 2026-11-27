package org.fz.nettyx.channel.serial.jsc;


import io.netty.buffer.ByteBufAllocator;
import io.netty.channel.MessageSizeEstimator;
import io.netty.channel.RecvByteBufAllocator;
import io.netty.channel.WriteBufferWaterMark;
import org.fz.nettyx.channel.serial.SerialChannelConfig;
import org.fz.nettyx.channel.serial.SerialDataBits;
import org.fz.nettyx.channel.serial.SerialParityBit;
import org.fz.nettyx.channel.serial.SerialStopBits;

/**
 * java serial comm channel config
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2024/3/2 13:29
 */
public interface JscChannelConfig extends SerialChannelConfig {

    @Override
    JscChannelConfig setBaudRate(int baudRate);

    @Override
    JscChannelConfig setStopBits(SerialStopBits stopBits);

    @Override
    JscChannelConfig setDataBits(SerialDataBits dataBits);

    @Override
    JscChannelConfig setParityBit(SerialParityBit parityBit);

    @Override
    JscChannelConfig setDtr(boolean dtr);

    @Override
    JscChannelConfig setRts(boolean rts);

    @Override
    JscChannelConfig setReadTimeout(int readTimeout);

    @Override
    JscChannelConfig setConnectTimeoutMillis(int connectTimeoutMillis);

    @Override
    JscChannelConfig setMaxMessagesPerRead(int maxMessagesPerRead);

    @Override
    JscChannelConfig setWriteSpinCount(int writeSpinCount);

    @Override
    JscChannelConfig setAllocator(ByteBufAllocator allocator);

    @Override
    JscChannelConfig setRecvByteBufAllocator(RecvByteBufAllocator allocator);

    @Override
    JscChannelConfig setAutoRead(boolean autoRead);

    @Override
    JscChannelConfig setAutoClose(boolean autoClose);

    @Override
    JscChannelConfig setWriteBufferHighWaterMark(int writeBufferHighWaterMark);

    @Override
    JscChannelConfig setWriteBufferLowWaterMark(int writeBufferLowWaterMark);

    @Override
    JscChannelConfig setWriteBufferWaterMark(WriteBufferWaterMark writeBufferWaterMark);

    @Override
    JscChannelConfig setMessageSizeEstimator(MessageSizeEstimator estimator);
}
