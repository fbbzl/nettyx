package org.fz.nettyx.ssl;

import com.google.common.base.CharMatcher;
import com.google.common.base.Strings;
import io.netty.handler.ssl.ClientAuth;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import lombok.AccessLevel;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import javax.net.ssl.SSLException;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * use to get OpenSslContext
 *
 * @author fengbinbin
 * @version 1.0
 * @since 3 /8/2022 11:45 AM
 */

@Data
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class OpenSslContextFactory {

    private static final InternalLogger log = InternalLoggerFactory.getInstance(OpenSslContextFactory.class);
    private static final CharMatcher BLANK_PASSWORD_CHARS = CharMatcher.forPredicate(c -> Character.isWhitespace(c) || Character.isSpaceChar(c))
            .or(CharMatcher.anyOf("\ufeff\u202a\0\u3164\u2800\u200c\u180e"));
    OpenSslConfig  openSslConfig;

    public SslContext getServerSslContext() throws SSLException
    {
        Path cert = Paths.get(openSslConfig.cert());
        Path key  = Paths.get(openSslConfig.key());
        Path root = Paths.get(openSslConfig.root());
        String keyPass = validatedKeyPassword();
        return Strings.isNullOrEmpty(keyPass)
               ? getServerSslContext(cert, key, root)
               : getServerSslContext(cert, key, keyPass, root);
    }

    public SslContext getClientSslContext() throws SSLException
    {
        Path cert = Paths.get(openSslConfig.cert());
        Path key  = Paths.get(openSslConfig.key());
        Path root = Paths.get(openSslConfig.root());
        String keyPass = validatedKeyPassword();
        return Strings.isNullOrEmpty(keyPass)
               ? getClientSslContext(cert, key, root)
               : getClientSslContext(cert, key, keyPass, root);
    }

    private String validatedKeyPassword()
    {
        String keyPass = openSslConfig.keyPass();
        if (!Strings.isNullOrEmpty(keyPass) && BLANK_PASSWORD_CHARS.matchesAllOf(keyPass))
            throw new IllegalArgumentException("Private key password must not contain only whitespace");
        return keyPass;
    }

    //****************************************************************************************************************//

    protected SslContext getServerSslContext(
            Path certChainPath,
            Path keyPath,
            Path rootPath) throws SSLException
    {
        return SslContextBuilder.forServer(certChainPath.toFile(), keyPath.toFile()).trustManager(rootPath.toFile())
                                .clientAuth(ClientAuth.REQUIRE).build();
    }

    protected SslContext getServerSslContext(
            Path   certChainPath,
            Path   keyPath,
            String keypass,
            Path   rootPath) throws SSLException
    {
        return SslContextBuilder.forServer(certChainPath.toFile(), keyPath.toFile(), keypass)
                                .trustManager(rootPath.toFile()).clientAuth(ClientAuth.REQUIRE).build();
    }

    //****************************************************************************************************************//

    protected SslContext getClientSslContext(
            Path certChainPath,
            Path keyPath,
            Path rootPath) throws SSLException
    {
        return SslContextBuilder.forClient().keyManager(certChainPath.toFile(), keyPath.toFile())
                                .trustManager(rootPath.toFile()).build();
    }

    protected SslContext getClientSslContext(
            Path   certChainPath,
            Path   keyPath,
            String keypass,
            Path   rootPath) throws SSLException
    {
        return SslContextBuilder.forClient().keyManager(certChainPath.toFile(), keyPath.toFile(), keypass)
                                .trustManager(rootPath.toFile()).build();
    }

    /**
     * Holds the certificate, key, trust root, and handshake settings for the OpenSSL context.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2023-05-22
     */
    @Data
    public static class OpenSslConfig {

        private static final int DEFAULT_HANDSHAKE_TIMEOUT_SECONDS = 5;

        /**
         * certificate path
         */
        private String cert;

        /**
         * jks file
         */
        private String key;

        /**
         * jks file password
         */
        private String keyPass;

        /**
         * root certificate path
         */
        private String root;

        /**
         * handshake timeout seconds
         */
        private int handshakeTimeoutSeconds = DEFAULT_HANDSHAKE_TIMEOUT_SECONDS;

        /**
         * Crt string.
         *
         * @return the string
         */
        public String cert() {
            return cert;
        }

        /**
         * Key string.
         *
         * @return the string
         */
        public String key() {
            return key;
        }

        public String keyPass() {
            return keyPass;
        }

        /**
         * Root string.
         *
         * @return the string
         */
        public String root() {
            return root;
        }

        /**
         * Handshake timeout seconds int.
         *
         * @return the int
         */
        public int handshakeTimeoutSeconds() {
            return handshakeTimeoutSeconds;
        }
    }

}
