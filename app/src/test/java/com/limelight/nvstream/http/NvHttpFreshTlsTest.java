package com.limelight.nvstream.http;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.List;
import java.util.ArrayList;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

public class NvHttpFreshTlsTest {
    private static final String BODY = "<root status_code=\"200\"><appversion>7.1.431.-1</appversion></root>";

    private SSLServerSocket server;
    private Thread acceptor;
    private final List<String> sessionIds = Collections.synchronizedList(new ArrayList<>());
    private X509Certificate cert;
    private PrivateKey key;

    @Before
    public void startServer() throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("nvhttp-test.p12")) {
            ks.load(in, "testpass".toCharArray());
        }
        cert = (X509Certificate) ks.getCertificate("test");
        key = (PrivateKey) ks.getKey("test", "testpass".toCharArray());
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, "testpass".toCharArray());
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(kmf.getKeyManagers(), null, null);
        server = (SSLServerSocket) ctx.getServerSocketFactory().createServerSocket(0);
        // TLS 1.2 like the host's server: a resumed session keeps its session ID, so reuse is visible.
        server.setEnabledProtocols(new String[] {"TLSv1.2"});
        acceptor = new Thread(() -> {
            while (!server.isClosed()) {
                try {
                    SSLSocket s = (SSLSocket) server.accept();
                    new Thread(() -> serve(s)).start();
                } catch (Exception e) {
                    return;
                }
            }
        });
        acceptor.start();
    }

    // Answers every request on the connection with keep-alive, so a client that pools would reuse it.
    private void serve(SSLSocket s) {
        try {
            s.startHandshake();
            StringBuilder hex = new StringBuilder();
            for (byte b : s.getSession().getId()) hex.append(String.format("%02x", b));
            sessionIds.add(hex.toString());
            InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();
            byte[] buf = new byte[8192];
            while (true) {
                StringBuilder req = new StringBuilder();
                while (!req.toString().contains("\r\n\r\n")) {
                    int n = in.read(buf);
                    if (n < 0) return;
                    req.append(new String(buf, 0, n, StandardCharsets.ISO_8859_1));
                }
                byte[] body = BODY.getBytes(StandardCharsets.UTF_8);
                out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/xml\r\nContent-Length: " + body.length
                        + "\r\nConnection: keep-alive\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
                out.write(body);
                out.flush();
            }
        } catch (Exception ignored) {
        } finally {
            try { s.close(); } catch (Exception ignored) { }
        }
    }

    @After
    public void stopServer() throws Exception {
        server.close();
        acceptor.join(2000);
    }

    private NvHTTP client() throws Exception {
        LimelightCryptoProvider crypto = new LimelightCryptoProvider() {
            public X509Certificate getClientCertificate() { return cert; }
            public PrivateKey getClientPrivateKey() { return key; }
            public byte[] getPemEncodedClientCertificate() { return new byte[0]; }
            public String encodeBase64String(byte[] data) { return ""; }
        };
        return new NvHTTP(new ComputerDetails.AddressTuple("127.0.0.1", 1), server.getLocalPort(), "test", cert, crypto);
    }

    private static void request(NvHTTP http) {
        try {
            http.getServerInfo(true);
        } catch (Exception ignored) {
            // XML parsing isn't available in plain JVM tests; the HTTPS request has already completed.
        }
    }

    /// Each HTTPS request to the host opens its own connection with a full TLS handshake (no pooled connection,
    /// no resumed session), as upstream Moonlight does: with reuse (1.4), later requests to Apollo hung in the TLS
    /// handshake, so the PC showed offline and no stream could start.
    @Test
    public void everyRequestUsesAFreshConnectionAndTlsSession() throws Exception {
        NvHTTP http = client();
        request(http);
        request(http);
        request(client());
        for (int i = 0; i < 50 && sessionIds.size() < 3; i++) Thread.sleep(100);
        assertEquals("handshakes seen by the host", 3, sessionIds.size());
        assertNotEquals(sessionIds.get(0), sessionIds.get(1));
        assertNotEquals(sessionIds.get(1), sessionIds.get(2));
        assertNotEquals(sessionIds.get(0), sessionIds.get(2));
    }
}
