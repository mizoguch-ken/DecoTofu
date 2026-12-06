package ken.mizoguch.webviewer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class WebSslTrustTest {

    @Test
    void shouldInstallRespectsDisablePropertyAndExplicitJvmTrustStoreOverrides() {
        assertTrue(WebSslTrust.shouldInstall(null));
        assertTrue(WebSslTrust.shouldInstall(new Properties()));

        Properties enabled = new Properties();
        enabled.setProperty(WebSslTrust.PROPERTY_USE_OS_TRUST_STORE, "true");
        assertTrue(WebSslTrust.shouldInstall(enabled));

        Properties disabled = new Properties();
        disabled.setProperty(WebSslTrust.PROPERTY_USE_OS_TRUST_STORE, " FALSE ");
        assertFalse(WebSslTrust.shouldInstall(disabled));

        Properties customStore = new Properties();
        customStore.setProperty("javax.net.ssl.trustStore", "C:/custom/cacerts");
        assertFalse(WebSslTrust.shouldInstall(customStore));

        Properties customType = new Properties();
        customType.setProperty("javax.net.ssl.trustStoreType", "Windows-ROOT");
        assertFalse(WebSslTrust.shouldInstall(customType));
    }

    @Test
    void jvmCertsPemRoundTripAndExtendedTrustManagerContextWork(@TempDir Path tempDir) throws Exception {
        Set<X509Certificate> jvmCerts = WebSslTrust.collectJvmTrustedCertificates();
        assertFalse(jvmCerts.isEmpty(), "Default JVM trust store must contain accepted root issuers");

        List<X509Certificate> withDuplicates = new ArrayList<>(jvmCerts);
        X509Certificate sample = jvmCerts.iterator().next();
        withDuplicates.add(sample);

        TrustManager[] trustManagers = WebSslTrust.buildTrustManagers(withDuplicates);
        assertEquals(1, trustManagers.length);
        X509ExtendedTrustManager extendedTm = assertInstanceOf(X509ExtendedTrustManager.class, trustManagers[0]);
        assertEquals(jvmCerts.size(), extendedTm.getAcceptedIssuers().length);

        SSLContext context = WebSslTrust.buildContext(withDuplicates);
        assertEquals("TLS", context.getProtocol());
        assertNotNull(context.getSocketFactory());
        assertNotNull(context.createSSLEngine("example.com", 443));

        String pem = "-----BEGIN CERTIFICATE-----\n"
                + Base64.getMimeEncoder(64, new byte[] { '\n' }).encodeToString(sample.getEncoded())
                + "\n-----END CERTIFICATE-----\n";
        Path pemFile = Files.writeString(tempDir.resolve("ca.pem"), pem, StandardCharsets.US_ASCII);
        Set<X509Certificate> loadedPem = WebSslTrust.loadPemCertificates(pemFile);
        assertEquals(Set.of(sample), loadedPem);

        Path invalidPem = Files.writeString(tempDir.resolve("bad.pem"), "not a cert", StandardCharsets.UTF_8);
        assertTrue(WebSslTrust.loadPemCertificates(invalidPem).isEmpty());
        assertTrue(WebSslTrust.loadPemCertificates(tempDir.resolve("missing.pem")).isEmpty());
    }

    @Test
    void unavailableStoresAndOsCollectionDoNotThrow() {
        assertTrue(WebSslTrust.loadKeyStoreCertificates("NoSuchKeyStoreType").isEmpty());
        assertDoesNotThrow(() -> WebSslTrust.collectOsTrustedCertificates(System.getProperty("os.name", "")));
    }
}
