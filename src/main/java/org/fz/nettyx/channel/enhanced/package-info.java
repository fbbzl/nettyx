/**
 * Blocking byte-stream support for serial channels.
 *
 * <p>{@link EnhancedOioByteStreamChannel} extends Netty's blocking stream channel. It pauses briefly when no bytes
 * are available so that Netty's read task does not spin, and closes the channel when a read throws an exception.
 */
package org.fz.nettyx.channel.enhanced;