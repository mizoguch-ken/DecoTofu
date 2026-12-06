package ken.mizoguch.webviewer;

import java.io.IOException;
import java.net.IDN;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import ken.mizoguch.decotofu.I18n;

/**
 * Origin trust verification and user-facing location formatting for {@link WebViewer}.
 */
final class WebOriginPolicy {

    static final String PROPERTY_TRUSTED_ORIGINS = "decotofu.trustedOrigins";
    private static final Pattern ORIGIN_SPLIT_PATTERN = Pattern.compile("[,;\\s]+");

    private WebOriginPolicy() {
    }

    static String normalizeOrigin(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if ((c <= 0x20) || Character.isWhitespace(c)) {
                return null;
            }
        }
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException ex) {
            return null;
        }
        if (uri.isOpaque() || (uri.getRawUserInfo() != null)) {
            return null;
        }
        String rawAuthority = uri.getRawAuthority();
        if ((rawAuthority != null)
                && ((rawAuthority.indexOf('@') >= 0) || rawAuthority.endsWith(":") || rawAuthority.contains("*"))) {
            return null;
        }
        String rawScheme = uri.getScheme();
        if ((rawScheme == null) || rawScheme.contains("*")) {
            return null;
        }
        String scheme = rawScheme.toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            return null;
        }
        String rawHost = uri.getHost();
        int port = uri.getPort();
        if (rawHost == null) {
            if ((rawAuthority == null) || rawAuthority.isBlank() || rawAuthority.startsWith("[")
                    || (rawAuthority.indexOf('%') >= 0)) {
                return null;
            }
            int firstColon = rawAuthority.indexOf(':');
            int lastColon = rawAuthority.lastIndexOf(':');
            if (firstColon != lastColon) {
                return null;
            }
            String hostCandidate = (lastColon >= 0) ? rawAuthority.substring(0, lastColon) : rawAuthority;
            if (hostCandidate.isBlank()) {
                return null;
            }
            if (lastColon >= 0) {
                String portStr = rawAuthority.substring(lastColon + 1);
                if (portStr.isEmpty()) {
                    return null;
                }
                for (int i = 0; i < portStr.length(); i++) {
                    if (!Character.isDigit(portStr.charAt(i))) {
                        return null;
                    }
                }
                try {
                    port = Integer.parseInt(portStr);
                } catch (NumberFormatException ex) {
                    return null;
                }
            }
            String asciiHost;
            try {
                asciiHost = IDN.toASCII(hostCandidate, IDN.ALLOW_UNASSIGNED).toLowerCase(Locale.ROOT);
            } catch (IllegalArgumentException ex) {
                return null;
            }
            if (asciiHost.isBlank()) {
                return null;
            }
            try {
                URI validated = URI.create(scheme + "://" + asciiHost + ((port > 0) ? (":" + port) : ""));
                if ((validated.getHost() == null) || !validated.getHost().equalsIgnoreCase(asciiHost)
                        || (validated.getRawUserInfo() != null)) {
                    return null;
                }
            } catch (IllegalArgumentException ex) {
                return null;
            }
            rawHost = asciiHost;
        }
        if (rawHost.isBlank() || rawHost.contains("*")) {
            return null;
        }
        if ((port == 0) || (port < -1) || (port > 65535)) {
            return null;
        }
        String host;
        if (rawHost.startsWith("[")) {
            host = rawHost.toLowerCase(Locale.ROOT);
        } else {
            try {
                host = IDN.toASCII(rawHost, IDN.ALLOW_UNASSIGNED).toLowerCase(Locale.ROOT);
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
        if (host.isBlank()) {
            return null;
        }
        if ((port == -1)
                || ("http".equals(scheme) && (port == 80))
                || ("https".equals(scheme) && (port == 443))) {
            return scheme + "://" + host;
        }
        return scheme + "://" + host + ":" + port;
    }

    static Set<String> parseTrustedOrigins(String rawList) {
        Set<String> origins = new LinkedHashSet<>();
        if ((rawList == null) || rawList.isBlank()) {
            return origins;
        }
        for (String token : ORIGIN_SPLIT_PATTERN.split(rawList.trim())) {
            String normalized = normalizeOrigin(token);
            if (normalized != null) {
                origins.add(normalized);
            }
        }
        return origins;
    }

    static Set<String> systemTrustedOrigins() {
        return parseTrustedOrigins(System.getProperty(PROPERTY_TRUSTED_ORIGINS));
    }

    static boolean isTrustedLocation(String location, Path webPath) {
        return isTrustedLocation(location, webPath, Set.of());
    }

    static boolean isTrustedLocation(String location, Path webPath, Collection<String> trustedOrigins) {
        if ((location == null) || location.isEmpty()) {
            return false;
        }
        if (isTrustedLocalFile(location, webPath)) {
            return true;
        }
        if ((trustedOrigins == null) || trustedOrigins.isEmpty()) {
            return false;
        }
        String origin = normalizeOrigin(location);
        if (origin == null) {
            return false;
        }
        for (String entry : trustedOrigins) {
            if (origin.equals(entry) || origin.equals(normalizeOrigin(entry))) {
                return true;
            }
        }
        return false;
    }

    static boolean isTrustedLocalFile(String location, Path webPath) {
        if (webPath == null) {
            return false;
        }
        URI uri;
        try {
            uri = URI.create(location);
        } catch (IllegalArgumentException ex) {
            return false;
        }
        if (uri.isOpaque() || !"file".equalsIgnoreCase(uri.getScheme()) || (uri.getPath() == null)) {
            return false;
        }
        String rawAuthority = uri.getRawAuthority();
        if ((rawAuthority != null) && !rawAuthority.isEmpty() && !"localhost".equalsIgnoreCase(rawAuthority)) {
            return false;
        }
        Path target;
        try {
            URI fileUri = new URI(uri.getScheme(), null, uri.getPath(), null, null);
            target = Paths.get(fileUri);
        } catch (URISyntaxException | IllegalArgumentException | FileSystemNotFoundException ex) {
            return false;
        }
        try {
            Path canonicalRoot = resolveCanonicalPath(webPath);
            Path canonicalTarget = resolveCanonicalPath(target);
            return canonicalTarget.startsWith(canonicalRoot);
        } catch (IOException ex) {
            return false;
        }
    }

    static Path resolveCanonicalPath(Path path) throws IOException {
        if (Files.exists(path)) {
            return path.toRealPath();
        }
        if (Files.isSymbolicLink(path)) {
            throw new IOException("Dangling symbolic link: " + path);
        }
        Path abs = path.toAbsolutePath();
        Path resolved = abs.getRoot();
        if (resolved == null) {
            return abs.normalize();
        }
        boolean missingStarted = false;
        for (Path part : abs) {
            String name = part.toString();
            if (".".equals(name)) {
                continue;
            }
            if ("..".equals(name)) {
                if (missingStarted) {
                    throw new IOException("Cannot traverse parent of non-existent path: " + path);
                }
                Path parent = resolved.getParent();
                if (parent != null) {
                    resolved = parent;
                }
                continue;
            }
            Path candidate = resolved.resolve(part);
            if (!missingStarted && Files.exists(candidate)) {
                resolved = candidate.toRealPath();
            } else if (!missingStarted && Files.isSymbolicLink(candidate)) {
                throw new IOException("Dangling symbolic link: " + candidate);
            } else {
                missingStarted = true;
                resolved = candidate;
            }
        }
        return resolved;
    }

    static String formatDisplayLocation(String location, Path webPath) {
        if ((location == null) || location.isBlank()) {
            return "";
        }
        String trimmed = location.trim();
        if (!isTrustedLocation(trimmed, webPath)) {
            return trimmed;
        }
        try {
            URI uri = URI.create(trimmed);
            URI fileUri = new URI(uri.getScheme(), null, uri.getPath(), null, null);
            Path canonicalRoot = resolveCanonicalPath(webPath);
            Path canonicalTarget = resolveCanonicalPath(Paths.get(fileUri));
            String rel = canonicalRoot.relativize(canonicalTarget).toString().replace('\\', '/');
            StringBuilder display = new StringBuilder(rel.isEmpty() ? "web" : ("web/" + rel));
            if (uri.getRawQuery() != null) {
                display.append('?').append(uri.getRawQuery());
            }
            if (uri.getRawFragment() != null) {
                display.append('#').append(uri.getRawFragment());
            }
            return display.toString();
        } catch (URISyntaxException | IllegalArgumentException | FileSystemNotFoundException | IOException ex) {
            return trimmed;
        }
    }

    static String formatUntrustedTitle(String pageTitle) {
        String badge = "[" + I18n.get("web.untrusted.badge") + "]";
        String trimmed = (pageTitle != null) ? pageTitle.trim() : "";
        return trimmed.isEmpty() ? badge : (trimmed + " — " + badge);
    }
}
