/**
 * Netty serial channels backed by jSerialComm.
 *
 * <p>{@link JscChannel} opens the port and exposes its streams to the channel. {@link JscChannelConfig} exposes
 * the port settings, {@link JscChannelOption} defines their Netty option keys, and {@link DefaultJscChannelConfig}
 * maps those keys to the stored settings.
 */
package org.fz.nettyx.channel.serial.jsc;