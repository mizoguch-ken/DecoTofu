package ken.mizoguch.webviewer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

/**
 * Extracts and caches JVM-wide shared class loaders for bundled native-library packages (such as
 * {@code nrjavaserial}) detected inside external plugin JARs.
 *
 * <p>Loading those shared classes and native libraries from a single parent {@link URLClassLoader}
 * backed by a filtered shadow JAR avoids duplicate JNI library loads across plugins while still
 * allowing each plugin's own JAR handle to be closed independently.
 */
final class SharedPluginLibraries {

    record SharedLibrarySpec(
            String id,
            String markerEntry,
            List<String> entryPrefixes,
            List<String> exactEntries) {
    }

    private record SharedEntry(SharedLibraryClassLoader loader, Path shadowJar) {
    }

    private static final class SharedLibraryClassLoader extends URLClassLoader {

        private SharedLibraryClassLoader(URL[] urls, ClassLoader parent) {
            super(urls, parent);
        }
    }

    private static final SharedLibrarySpec NRJAVASERIAL = new SharedLibrarySpec(
            "nrjavaserial",
            "gnu/io/NativeResource.class",
            List.of("gnu/io/", "native/", "com/neuronrobotics/nrjavaserial/"),
            List.of("jvser.properties"));

    private static final List<SharedLibrarySpec> BUILT_IN_SPECS = List.of(NRJAVASERIAL);

    private static final Object LOCK = new Object();
    private static final ConcurrentHashMap<String, SharedEntry> SHARED_ENTRIES = new ConcurrentHashMap<>();
    private static final AtomicBoolean SHUTDOWN_HOOK_REGISTERED = new AtomicBoolean(false);

    private SharedPluginLibraries() {
    }

    static ClassLoader resolveParentClassLoader(JarFile jarFile, ClassLoader baseParent) throws IOException {
        return resolveParentClassLoader(jarFile, baseParent, BUILT_IN_SPECS);
    }

    static ClassLoader resolveParentClassLoader(JarFile jarFile, ClassLoader baseParent,
            List<SharedLibrarySpec> specs) throws IOException {
        if ((jarFile == null) || (specs == null) || specs.isEmpty()) {
            return baseParent;
        }
        ClassLoader parent = baseParent;
        for (SharedLibrarySpec spec : specs) {
            if (jarFile.getEntry(spec.markerEntry()) == null) {
                continue;
            }
            SharedEntry entry = SHARED_ENTRIES.get(spec.id());
            if (entry == null) {
                synchronized (LOCK) {
                    entry = SHARED_ENTRIES.get(spec.id());
                    if (entry == null) {
                        ensureShutdownHookRegistered();
                        Path shadowJar = extractShadowJar(jarFile, spec);
                        boolean stored = false;
                        SharedLibraryClassLoader loader = null;
                        try {
                            loader = new SharedLibraryClassLoader(new URL[] { shadowJar.toUri().toURL() }, parent);
                            entry = new SharedEntry(loader, shadowJar);
                            SHARED_ENTRIES.put(spec.id(), entry);
                            stored = true;
                        } finally {
                            if (!stored) {
                                closeQuietly(loader);
                                deleteQuietly(shadowJar);
                            }
                        }
                    }
                }
            }
            parent = entry.loader();
        }
        return parent;
    }

    private static Path extractShadowJar(JarFile jarFile, SharedLibrarySpec spec) throws IOException {
        Path shadowJar = Files.createTempFile("decotofu-shared-" + spec.id() + "-", ".jar");
        shadowJar.toFile().deleteOnExit();
        boolean completed = false;
        try {
            Manifest manifest = new Manifest();
            manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
            Set<String> written = new HashSet<>();
            try (OutputStream out = Files.newOutputStream(shadowJar);
                    JarOutputStream jarOut = new JarOutputStream(out, manifest)) {
                byte[] buffer = new byte[8192];
                Enumeration<JarEntry> entries = jarFile.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (!shouldIncludeEntry(entry, name, spec) || !written.add(name)) {
                        continue;
                    }
                    JarEntry copy = new JarEntry(name);
                    if (entry.getTime() >= 0L) {
                        copy.setTime(entry.getTime());
                    }
                    jarOut.putNextEntry(copy);
                    try (InputStream in = jarFile.getInputStream(entry)) {
                        int read;
                        while ((read = in.read(buffer)) >= 0) {
                            if (read > 0) {
                                jarOut.write(buffer, 0, read);
                            }
                        }
                    }
                    jarOut.closeEntry();
                }
            }
            completed = true;
            return shadowJar;
        } finally {
            if (!completed) {
                deleteQuietly(shadowJar);
            }
        }
    }

    private static boolean shouldIncludeEntry(JarEntry entry, String name, SharedLibrarySpec spec) {
        if ((entry == null) || entry.isDirectory() || (name == null) || name.isEmpty()) {
            return false;
        }
        if (name.startsWith("/") || name.startsWith("\\") || name.contains("..")) {
            return false;
        }
        if (spec.exactEntries().contains(name)) {
            return true;
        }
        for (String prefix : spec.entryPrefixes()) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static void ensureShutdownHookRegistered() {
        if (SHUTDOWN_HOOK_REGISTERED.compareAndSet(false, true)) {
            try {
                Runtime.getRuntime().addShutdownHook(
                        new Thread(SharedPluginLibraries::releaseAllEntries, "decotofu-shared-lib-cleanup"));
            } catch (IllegalStateException ignored) {
                // VM shutdown already in progress
            }
        }
    }

    static void clearCacheForTest() {
        releaseAllEntries();
    }

    private static void releaseAllEntries() {
        synchronized (LOCK) {
            for (SharedEntry entry : SHARED_ENTRIES.values()) {
                closeQuietly(entry.loader());
                deleteQuietly(entry.shadowJar());
            }
            SHARED_ENTRIES.clear();
        }
    }

    private static void closeQuietly(URLClassLoader loader) {
        if (loader != null) {
            try {
                loader.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static void deleteQuietly(Path path) {
        if (path != null) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) {
            }
        }
    }
}
