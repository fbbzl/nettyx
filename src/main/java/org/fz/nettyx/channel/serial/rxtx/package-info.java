/**
 * Netty serial channels backed by RXTX.
 *
 * <p>{@link RxtxChannel} opens the port and exposes its streams to the channel. {@link RxtxChannelConfig} exposes
 * the port settings, {@link RxtxChannelOption} defines their Netty option keys, and {@link DefaultRxtxChannelConfig}
 * maps those keys to the stored settings.
 */
package org.fz.nettyx.channel.serial.rxtx;