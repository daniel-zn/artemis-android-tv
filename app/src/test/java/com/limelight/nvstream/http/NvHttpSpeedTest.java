package com.limelight.nvstream.http;

import org.junit.Test;

import java.lang.reflect.Field;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;

import okhttp3.OkHttpClient;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;

public class NvHttpSpeedTest {

    private static final LimelightCryptoProvider STUB_CRYPTO = new LimelightCryptoProvider() {
        @Override public X509Certificate getClientCertificate() { return null; }
        @Override public PrivateKey getClientPrivateKey() { return null; }
        @Override public byte[] getPemEncodedClientCertificate() { return new byte[0]; }
        @Override public String encodeBase64String(byte[] data) { return ""; }
    };

    // NvHTTP caches the system default TrustManager across instances instead of reloading the CA store per call.
    @Test
    public void reusesCachedDefaultTrustManager() throws Exception {
        NvHTTP first = new NvHTTP(new ComputerDetails.AddressTuple("127.0.0.1", 47989), 47984, "0123456789ABCDEF", null, STUB_CRYPTO);
        NvHTTP second = new NvHTTP(new ComputerDetails.AddressTuple("127.0.0.1", 47989), 47984, "0123456789ABCDEF", null, STUB_CRYPTO);

        Field tmField = NvHTTP.class.getDeclaredField("defaultTrustManager");
        tmField.setAccessible(true);
        assertNotNull(tmField.get(first));
        assertSame(tmField.get(first), tmField.get(second));
    }

    // NvHTTP configures its OkHttpClient once with a shared SSLSocketFactory and live connection pool.
    @Test
    public void configuresSharedClientWithSslAndConnectionPool() throws Exception {
        NvHTTP http = new NvHTTP(new ComputerDetails.AddressTuple("127.0.0.1", 47989), 47984, "0123456789ABCDEF", null, STUB_CRYPTO);

        Field longClientField = NvHTTP.class.getDeclaredField("httpClientLongConnectTimeout");
        Field shortClientField = NvHTTP.class.getDeclaredField("httpClientShortConnectTimeout");
        longClientField.setAccessible(true);
        shortClientField.setAccessible(true);

        OkHttpClient longClient = (OkHttpClient) longClientField.get(http);
        OkHttpClient shortClient = (OkHttpClient) shortClientField.get(http);

        assertNotNull(longClient.sslSocketFactory());
        assertSame(longClient.connectionPool(), shortClient.connectionPool());
        assertSame(longClient.sslSocketFactory(), shortClient.sslSocketFactory());
    }
}
