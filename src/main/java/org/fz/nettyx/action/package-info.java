/**
 * Callback interfaces for Netty channel operations, events, and future completion.
 *
 * <p>{@link ChannelAction} receives a channel, while {@link ChannelHandlerContextAction} receives the pipeline
 * context. {@link ChannelBindAction} and {@link ChannelConnectAction} receive socket addresses and a promise.
 * {@link ChannelReadAction} and {@link ChannelWriteAction} receive messages, and {@link ChannelPromiseAction}
 * covers operations with a promise but no message or address.
 *
 * <p>{@link ChannelEventAction} and {@link ChannelExceptionAction} receive pipeline events and failures.
 * {@link ChannelFutureAction} receives a future, and {@link ListenerAction} receives both the listener and the
 * future and provides retry helpers. {@link Actions} invokes configured callbacks and skips absent ones.
 */
package org.fz.nettyx.action;