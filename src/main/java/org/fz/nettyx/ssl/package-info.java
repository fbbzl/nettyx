/**
 * Provides TLS context factories for Java and Netty.
 *
 * <p>{@link SslContextFactory.OneWay} and {@link SslContextFactory.TwoWay} build Java contexts for server
 * authentication and mutual authentication, respectively. {@link SslContextFactory.Ssl} stores TLS and key
 * store settings, and {@link SslContextFactory.Ssl.Trust} identifies the trust store.
 *
 * <p>{@link OpenSslContextFactory} builds Netty TLS contexts for clients and servers. Netty selects the provider.
 * Its {@link OpenSslContextFactory.OpenSslConfig} carries certificate, private key, and trust settings.
 */
package org.fz.nettyx.ssl;