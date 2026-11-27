/**
 * Netty pipeline handlers for filtering, observation, interception, and timeouts.
 *
 * <p>{@link MessageFilter.InboundFilter} and {@link MessageFilter.OutboundFilter} apply message predicates.
 * {@link ChannelInterceptor.InboundInterceptor} and {@link ChannelInterceptor.OutboundInterceptor} let callbacks
 * take over operations in either direction. {@link ChannelAdvice.InboundAdvice} and
 * {@link ChannelAdvice.OutboundAdvice} observe operations before forwarding them.
 * {@link ChannelAdvice.OutboundAdvice.SimpleOutboundExceptionHandler} passes outbound failures to a callback.
 *
 * <p>{@link MessageEchoHandler} writes messages back when the channel is writable and releases them otherwise.
 * {@link ActionIdleStateHandler}, {@link ActionReadTimeoutHandler}, and {@link ActionWriteTimeoutHandler}
 * dispatch idle and timeout callbacks. {@link IdledHeartBeater.ReadIdleHeartBeater},
 * {@link IdledHeartBeater.WriteIdleHeartBeater}, and {@link IdledHeartBeater.AllIdleHeartBeater} each invoke a
 * caller-supplied heartbeat callback on read idle, write idle, and all idle events, respectively.
 */
package org.fz.nettyx.handler;