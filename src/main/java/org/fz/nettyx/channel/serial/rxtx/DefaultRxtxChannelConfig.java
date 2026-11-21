/*
 * Copyright 2013 The Netty Project
 *
 * The Netty Project licenses this file to you under the Apache License,
 * version 2.0 (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at:
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package org.fz.nettyx.channel.serial.rxtx;

import io.netty.buffer.ByteBufAllocator;
import io.netty.channel.ChannelOption;
import io.netty.channel.MessageSizeEstimator;
import io.netty.channel.RecvByteBufAllocator;
import io.netty.channel.WriteBufferWaterMark;
import org.fz.nettyx.channel.serial.AbstractSerialChannelConfig;
import org.fz.nettyx.channel.serial.SerialDataBits;
import org.fz.nettyx.channel.serial.SerialParityBit;
import org.fz.nettyx.channel.serial.SerialStopBits;

import java.util.Map;

/**
 * Default configuration class for RXTX device connections.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2024/3/1 14:44
 */
final class DefaultRxtxChannelConfig extends AbstractSerialChannelConfig implements RxtxChannelConfig {

    DefaultRxtxChannelConfig(RxtxChannel channel) {
        super(channel);
    }

    @Override
    public Map<ChannelOption<?>, Object> getOptions() {
        return getOptions(super.getOptions(), RxtxChannelOption.BAUD_RATE, RxtxChannelOption.DTR, RxtxChannelOption.RTS, RxtxChannelOption.STOP_BITS, RxtxChannelOption.DATA_BITS, RxtxChannelOption.PARITY_BIT, RxtxChannelOption.READ_TIMEOUT);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T getOption(ChannelOption<T> option) {
        if (option == RxtxChannelOption.BAUD_RATE) {
            return (T) Integer.valueOf(getBaudRate());
        }
        if (option == RxtxChannelOption.DTR) {
            return (T) Boolean.valueOf(getDtr());
        }
        if (option == RxtxChannelOption.RTS) {
            return (T) Boolean.valueOf(getRts());
        }
        if (option == RxtxChannelOption.STOP_BITS) {
            return (T) getStopBits();
        }
        if (option == RxtxChannelOption.DATA_BITS) {
            return (T) getDataBits();
        }
        if (option == RxtxChannelOption.PARITY_BIT) {
            return (T) getParityBit();
        }
        if (option == RxtxChannelOption.READ_TIMEOUT) {
            return (T) Integer.valueOf(getReadTimeout());
        }
        return super.getOption(option);
    }

    @Override
    public <T> boolean setOption(ChannelOption<T> option, T value) {
        validate(option, value);

        if (option == RxtxChannelOption.BAUD_RATE) {
            setBaudRate((Integer) value);
        } else if (option == RxtxChannelOption.DTR) {
            setDtr((Boolean) value);
        } else if (option == RxtxChannelOption.RTS) {
            setRts((Boolean) value);
        } else if (option == RxtxChannelOption.STOP_BITS) {
            setStopBits((SerialStopBits) value);
        } else if (option == RxtxChannelOption.DATA_BITS) {
            setDataBits((SerialDataBits) value);
        } else if (option == RxtxChannelOption.PARITY_BIT) {
            setParityBit((SerialParityBit) value);
        } else if (option == RxtxChannelOption.READ_TIMEOUT) {
            setReadTimeout((Integer) value);
        } else {
            return super.setOption(option, value);
        }
        return true;
    }

    @Override
    public RxtxChannelConfig setBaudRate(int baudRate) {
        super.setBaudRate(baudRate);
        return this;
    }

    @Override
    public RxtxChannelConfig setStopBits(SerialStopBits stopBits) {
        super.setStopBits(stopBits);
        return this;
    }

    @Override
    public RxtxChannelConfig setDataBits(SerialDataBits dataBits) {
        super.setDataBits(dataBits);
        return this;
    }

    @Override
    public RxtxChannelConfig setParityBit(SerialParityBit parityBit) {
        super.setParityBit(parityBit);
        return this;
    }

    @Override
    public RxtxChannelConfig setDtr(boolean dtr) {
        super.setDtr(dtr);
        return this;
    }

    @Override
    public RxtxChannelConfig setRts(boolean rts) {
        super.setRts(rts);
        return this;
    }

    @Override
    public RxtxChannelConfig setReadTimeout(int readTimeout) {
        super.setReadTimeout(readTimeout);
        return this;
    }

    @Override
    public RxtxChannelConfig setConnectTimeoutMillis(int connectTimeoutMillis) {
        super.setConnectTimeoutMillis(connectTimeoutMillis);
        return this;
    }

    @Override
    public RxtxChannelConfig setMaxMessagesPerRead(int maxMessagesPerRead) {
        super.setMaxMessagesPerRead(maxMessagesPerRead);
        return this;
    }

    @Override
    public RxtxChannelConfig setWriteSpinCount(int writeSpinCount) {
        super.setWriteSpinCount(writeSpinCount);
        return this;
    }

    @Override
    public RxtxChannelConfig setAllocator(ByteBufAllocator allocator) {
        super.setAllocator(allocator);
        return this;
    }

    @Override
    public RxtxChannelConfig setRecvByteBufAllocator(RecvByteBufAllocator allocator) {
        super.setRecvByteBufAllocator(allocator);
        return this;
    }

    @Override
    public RxtxChannelConfig setAutoRead(boolean autoRead) {
        super.setAutoRead(autoRead);
        return this;
    }

    @Override
    public RxtxChannelConfig setAutoClose(boolean autoClose) {
        super.setAutoClose(autoClose);
        return this;
    }

    @Override
    public RxtxChannelConfig setWriteBufferHighWaterMark(int writeBufferHighWaterMark) {
        super.setWriteBufferHighWaterMark(writeBufferHighWaterMark);
        return this;
    }

    @Override
    public RxtxChannelConfig setWriteBufferLowWaterMark(int writeBufferLowWaterMark) {
        super.setWriteBufferLowWaterMark(writeBufferLowWaterMark);
        return this;
    }

    @Override
    public RxtxChannelConfig setWriteBufferWaterMark(WriteBufferWaterMark writeBufferWaterMark) {
        super.setWriteBufferWaterMark(writeBufferWaterMark);
        return this;
    }

    @Override
    public RxtxChannelConfig setMessageSizeEstimator(MessageSizeEstimator estimator) {
        super.setMessageSizeEstimator(estimator);
        return this;
    }
}
