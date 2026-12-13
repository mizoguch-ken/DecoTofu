package ken.mizoguch.webviewer;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;

/**
 * Merges OS root CA certificates (when enabled and not overridden by {@code javax.net.ssl.trustStore*})
 * with the default JVM trust store so standard PKIX validation trusts enterprise, proxy, and local CAs.
 */
public final class WebSslTrust {

    /**
     * System property controlling automatic OS trust store merging ({@code "false"} disables it).
     */
    public static final String PROPERTY_USE_OS_TRUST_STORE = "decotofu.ssl.useOsTrustStore";

    private static final String PROPERTY_TRUST_STORE = "javax.net.ssl.trustStore";
    private static final String PROPERTY_TRUST_STORE_TYPE = "javax.net.ssl.trustStoreType";

    private static final List<String> LINUX_CA_BUNDLE_PATHS = List.of(
            "/etc/ssl/certs/ca-certificates.crt",
            "/etc/pki/tls/certs/ca-bundle.crt",
            "/etc/ssl/ca-bundle.pem",
            "/etc/ssl/cert.pem");

    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);
    private static volatile boolean installed_;

    private WebSslTrust() {
    }

    /**
     * Installs the merged JVM + OS {@link SSLContext} as the JVM default once when enabled.
     *
     * <p>Evaluation is intentionally one-shot at startup ({@code INITIALIZED} latches on the first
     * call from {@code main()}/{@code start()}); subsequent calls return the cached
     * {@code installed_} status without re-reading system properties.
     *
     * @return {@code true} if the merged trust store is installed
     */
    public static synchronized boolean installDefaultIfEnabled() {
        if (!INITIALIZED.compareAndSet(false, true)) {
            return installed_;
        }
        if (!shouldInstall(System.getProperties())) {
            return false;
        }
        try {
            Set<X509Certificate> merged = new LinkedHashSet<>(collectJvmTrustedCertificates());
            Set<X509Certificate> osCerts = collectOsTrustedCertificates(System.getProperty("os.name", ""));
            int added = 0;
            for (X509Certificate cert : osCerts) {
                if ((cert != null) && merged.add(cert)) {
                    added++;
                }
            }
            if (added <= 0) {
                return false;
            }
            SSLContext context = buildContext(merged);
            SSLContext.setDefault(context);
            HttpsURLConnection.setDefaultSSLSocketFactory(context.getSocketFactory());
            installed_ = true;
            Console.write(WebSslTrust.class.getName(),
                    I18n.get("log.web.osTrustStoreEnabled", added, merged.size()), false);
            return true;
        } catch (GeneralSecurityException | IOException | RuntimeException ex) {
            Console.writeStackTrace(WebSslTrust.class.getName(), ex);
            return false;
        }
    }

    public static boolean isInstalled() {
        return installed_;
    }

    static boolean shouldInstall(Properties properties) {
        if (properties == null) {
            return true;
        }
        String enabled = properties.getProperty(PROPERTY_USE_OS_TRUST_STORE);
        if ((enabled != null) && "false".equalsIgnoreCase(enabled.trim())) {
            return false;
        }
        if (isNonBlank(properties.getProperty(PROPERTY_TRUST_STORE))
                || isNonBlank(properties.getProperty(PROPERTY_TRUST_STORE_TYPE))) {
            return false;
        }
        return true;
    }

    static Set<X509Certificate> collectJvmTrustedCertificates() throws GeneralSecurityException {
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init((KeyStore) null);
        Set<X509Certificate> certs = new LinkedHashSet<>();
        for (TrustManager tm : tmf.getTrustManagers()) {
            if (tm instanceof X509TrustManager x509Tm) {
                X509Certificate[] issuers = x509Tm.getAcceptedIssuers();
                if (issuers != null) {
                    Collections.addAll(certs, issuers);
                }
            }
        }
        return certs;
    }

    static Set<X509Certificate> collectOsTrustedCertificates(String osName) {
        String os = (osName != null) ? osName.toLowerCase(Locale.ROOT) : "";
        Set<X509Certificate> certs = new LinkedHashSet<>();
        if (os.contains("win")) {
            certs.addAll(loadKeyStoreCertificates("Windows-ROOT"));
            certs.addAll(loadKeyStoreCertificates("Windows-ROOT-LOCALMACHINE"));
        } else if (os.contains("mac")) {
            Set<X509Certificate> rootCerts = loadKeyStoreCertificates("KeychainStore-ROOT");
            if (!rootCerts.isEmpty()) {
                certs.addAll(rootCerts);
            } else {
                for (X509Certificate cert : loadKeyStoreCertificates("KeychainStore")) {
                    if (cert.getBasicConstraints() >= 0) {
                        certs.add(cert);
                    }
                }
            }
        } else if (os.contains("nux") || os.contains("nix")) {
            for (String candidate : LINUX_CA_BUNDLE_PATHS) {
                Path path = Path.of(candidate);
                if (Files.isRegularFile(path) && Files.isReadable(path)) {
                    Set<X509Certificate> loaded = loadPemCertificates(path);
                    if (!loaded.isEmpty()) {
                        certs.addAll(loaded);
                        break;
                    }
                }
            }
        }
        return certs;
    }

    static Set<X509Certificate> loadKeyStoreCertificates(String storeType) {
        Set<X509Certificate> certs = new LinkedHashSet<>();
        if ((storeType == null) || storeType.isBlank()) {
            return certs;
        }
        try {
            KeyStore keyStore = KeyStore.getInstance(storeType);
            keyStore.load(null, null);
            Enumeration<String> aliases = keyStore.aliases();
            while (aliases.hasMoreElements()) {
                String alias = aliases.nextElement();
                if (keyStore.isCertificateEntry(alias)) {
                    Certificate cert = keyStore.getCertificate(alias);
                    if (cert instanceof X509Certificate x509) {
                        certs.add(x509);
                    }
                }
            }
        } catch (GeneralSecurityException | IOException | RuntimeException ignored) {
        }
        return certs;
    }

    static Set<X509Certificate> loadPemCertificates(Path path) {
        Set<X509Certificate> certs = new LinkedHashSet<>();
        if ((path == null) || !Files.isRegularFile(path) || !Files.isReadable(path)) {
            return certs;
        }
        try (InputStream in = new BufferedInputStream(Files.newInputStream(path))) {
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            for (Certificate cert : factory.generateCertificates(in)) {
                if (cert instanceof X509Certificate x509) {
                    certs.add(x509);
                }
            }
        } catch (GeneralSecurityException | IOException | RuntimeException ignored) {
        }
        return certs;
    }

    static SSLContext buildContext(Collection<X509Certificate> certificates)
            throws GeneralSecurityException, IOException {
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, buildTrustManagers(certificates), null);
        return context;
    }

    static TrustManager[] buildTrustManagers(Collection<X509Certificate> certificates)
            throws GeneralSecurityException, IOException {
        KeyStore trustStore = KeyStore.getInstance(KeyStore.getDefaultType());
        trustStore.load(null, null);
        Set<X509Certificate> unique = new LinkedHashSet<>();
        if (certificates != null) {
            for (X509Certificate cert : certificates) {
                if (cert != null) {
                    unique.add(cert);
                }
            }
        }
        int index = 0;
        for (X509Certificate cert : unique) {
            trustStore.setCertificateEntry("trusted-" + (index++), cert);
        }
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(trustStore);
        return tmf.getTrustManagers();
    }

    private static boolean isNonBlank(String value) {
        return (value != null) && !value.isBlank();
    }
}
