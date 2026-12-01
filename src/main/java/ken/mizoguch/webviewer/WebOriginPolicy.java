package ken.mizoguch.webviewer;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import ken.mizoguch.decotofu.I18n;

/**
 * Origin trust verification and user-facing location formatting for {@link WebViewer}.
 */
final class WebOriginPolicy {

    private WebOriginPolicy() {
    }

    static boolean isTrustedLocation(String location, Path webPath) {
        if ((location == null) || location.isEmpty() || (webPath == null)) {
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
        Path target;
        try {
            URI fileUri = new URI(uri.getScheme(), uri.getAuthority(), uri.getPath(), null, null);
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
            URI fileUri = new URI(uri.getScheme(), uri.getAuthority(), uri.getPath(), null, null);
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
