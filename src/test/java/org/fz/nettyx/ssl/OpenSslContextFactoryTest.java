package org.fz.nettyx.ssl;

import io.netty.handler.ssl.SslContext;
import org.fz.nettyx.ssl.OpenSslContextFactory.OpenSslConfig;
import org.junit.Test;

import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Verifies TLS context factory overload selection and the OpenSSL configuration accessors.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-11
 */
public class OpenSslContextFactoryTest {

    @Test
    public void encryptedPrivateKeyUsesPasswordVerbatim() throws Exception
    {
        OpenSslConfig config = config();
        String password = " secret ";
        config.setKeyPass(password);
        TrackingFactory factory = new TrackingFactory(config);

        factory.getServerSslContext();
        factory.getClientSslContext();

        assertEquals(password, factory.serverPassword);
        assertEquals(password, factory.clientPassword);
    }

    @Test
    public void unencryptedPrivateKeyUsesPasswordlessOverloads() throws Exception
    {
        TrackingFactory factory = new TrackingFactory(config());

        factory.getServerSslContext();
        factory.getClientSslContext();

        assertFalse(factory.serverPasswordOverload);
        assertFalse(factory.clientPasswordOverload);
    }

    @Test
    public void emptyPasswordIsAbsentAndWhitespacePasswordIsRejected() throws Exception
    {
        OpenSslConfig config = config();
        TrackingFactory factory = new TrackingFactory(config);

        config.setKeyPass("");
        factory.getServerSslContext();
        factory.getClientSslContext();
        assertFalse(factory.serverPasswordOverload);
        assertFalse(factory.clientPasswordOverload);

        config.setKeyPass(" \t");
        assertThrows(IllegalArgumentException.class, factory::getServerSslContext);
        assertThrows(IllegalArgumentException.class, factory::getClientSslContext);
    }

    @Test
    public void configAccessorsAndEqualityFollowLombokContract()
    {
        OpenSslConfig config = config();
        config.setKeyPass("secret");
        config.setHandshakeTimeoutSeconds(9);
        assertEquals("cert.pem", config.cert());
        assertEquals("key.pem", config.key());
        assertEquals("secret", config.keyPass());
        assertEquals("root.pem", config.root());
        assertEquals(9, config.handshakeTimeoutSeconds());
        assertEquals(config, config);
        assertEquals(config.hashCode(), config.hashCode());
        assertTrue(config.toString().contains("cert.pem"));
    }

    private static OpenSslConfig config()
    {
        OpenSslConfig config = new OpenSslConfig();
        config.setCert("cert.pem");
        config.setKey("key.pem");
        config.setRoot("root.pem");
        return config;
    }

    /**
     * Records which context creation overloads the OpenSSL factory invokes.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-11
     */
    private static final class TrackingFactory extends OpenSslContextFactory {
        private boolean serverPasswordOverload;
        private boolean clientPasswordOverload;
        private String serverPassword;
        private String clientPassword;

        private TrackingFactory(OpenSslConfig config)
        {
            super(config);
        }

        @Override
        protected SslContext getServerSslContext(Path cert, Path key, Path root)
        {
            serverPasswordOverload = false;
            return null;
        }

        @Override
        protected SslContext getServerSslContext(Path cert, Path key, String keyPass, Path root)
        {
            serverPasswordOverload = true;
            serverPassword = keyPass;
            return null;
        }

        @Override
        protected SslContext getClientSslContext(Path cert, Path key, Path root)
        {
            clientPasswordOverload = false;
            return null;
        }

        @Override
        protected SslContext getClientSslContext(Path cert, Path key, String keyPass, Path root)
        {
            clientPasswordOverload = true;
            clientPassword = keyPass;
            return null;
        }
    }
}
