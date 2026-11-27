/**
 * Objects that carry Netty channel activity to application code.
 *
 * <p>{@link ChannelEvent} keeps the source, timestamp, and handler context with each event. Its nested types
 * distinguish the parts of the channel lifecycle:
 *
 * <ul>
 *   <li>{@link ChannelEvent.ChannelRegister}, {@link ChannelEvent.ChannelUnRegister},
 *       {@link ChannelEvent.ChannelActive}, and {@link ChannelEvent.ChannelInactive} report registration and
 *       activity changes.</li>
 *   <li>{@link ChannelEvent.ChannelRead} and {@link ChannelEvent.ChannelReadComplete} report inbound reads.
 *       {@link ChannelEvent.ReadInWrite} represents a read request moving through the outbound pipeline.</li>
 *   <li>{@link ChannelEvent.Bind}, {@link ChannelEvent.Connect}, {@link ChannelEvent.Disconnect},
 *       {@link ChannelEvent.Close}, {@link ChannelEvent.Deregister}, {@link ChannelEvent.Write}, and
 *       {@link ChannelEvent.Flush} describe their corresponding outbound operations.</li>
 *   <li>{@link ChannelEvent.UserEventTriggered}, {@link ChannelEvent.WritabilityChanged}, and
 *       {@link ChannelEvent.ExceptionCaught} carry user events, writability changes, and failures.
 *       {@link ChannelEvent.ReadIdle} and {@link ChannelEvent.WriteIdle} represent idle notifications.</li>
 * </ul>
 *
 * <p>{@link ChannelEvents} identifies Netty's read, write, and combined idle states.
 */
package org.fz.nettyx.event;