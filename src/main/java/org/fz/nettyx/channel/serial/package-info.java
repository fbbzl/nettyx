/**
 * Shared channel and configuration types for serial port transports.
 *
 * <p>{@link SerialCommChannel} supplies the common channel lifecycle. Its {@link SerialCommChannel.SerialCommAddress}
 * identifies a port by device name or path, and {@link SerialCommChannel.SerialCommUnsafe} opens the port, activates
 * its streams, and completes the connection promise.
 *
 * <p>{@link SerialChannelConfig} defines common port settings. {@link AbstractSerialChannelConfig} stores their
 * values and supplies defaults. {@link SerialDataBits}, {@link SerialStopBits}, and {@link SerialParityBit}
 * represent data width, stop bits, and parity.
 */
package org.fz.nettyx.channel.serial;