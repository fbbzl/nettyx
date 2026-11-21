/**
 * Shared channel lifecycle and messaging for client and serial port templates.
 *
 * <p>{@link Template} contains common channel operations. {@link AbstractSingleChannelTemplate} manages one
 * channel, and {@link AbstractMultiChannelTemplate} manages channels by application key.
 * Its {@link AbstractMultiChannelTemplate.ChannelStorage} tracks the channels registered under those keys.
 */
package org.fz.nettyx.template;