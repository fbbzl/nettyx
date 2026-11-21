/**
 * Connection templates for TCP clients and remote endpoint detection.
 *
 * <p>{@link SingleChannelClientTemplate} manages one TCP connection, and {@link MultiChannelClientTemplate}
 * manages TCP channels by application key. {@link RemoteDetector} sends a probe on a single connection and
 * checks the reply to identify the remote service.
 */
package org.fz.nettyx.template.tcp.client;