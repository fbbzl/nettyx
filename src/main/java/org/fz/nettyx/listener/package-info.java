/**
 * Adapter from Netty channel futures to application callbacks.
 *
 * <p>{@link ActionChannelFutureListener} dispatches completion, success, failure, and cancellation callbacks.
 * It uses {@link org.fz.nettyx.action.ListenerAction ListenerAction}, which also supplies retry helpers.
 */
package org.fz.nettyx.listener;