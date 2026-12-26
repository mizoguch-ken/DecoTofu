/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.decotofu;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import static java.nio.file.FileVisitResult.CONTINUE;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import ken.mizoguch.console.Console;

/**
 *
 * @author mizoguch-ken
 */
public class JavaLibrary {

    private static class Finder extends SimpleFileVisitor<Path> {

        private final PathMatcher matcher;
        private final List<Path> pathMatches;

        public Finder(String pattern) {
            matcher = FileSystems.getDefault().getPathMatcher("glob:" + pattern);
            pathMatches = new ArrayList<>();
        }

        public void find(Path file) {
            Path name = file.getFileName();
            if (name != null && matcher.matches(name)) {
                pathMatches.add(file);
            }
        }

        public List<Path> done() {
            return pathMatches;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
            find(file);
            return CONTINUE;
        }

        @Override
        public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
            find(dir);
            return CONTINUE;
        }

        @Override
        public FileVisitResult visitFileFailed(Path file, IOException exc) {
            return CONTINUE;
        }
    }

    private static volatile String className = "";
    private static final String DEFAULT_LIBRARY_PATH = System.getProperty("java.library.path", "");
    private static final List<Path> PATHS = new ArrayList<>();
    private static final List<String> LIBS = new ArrayList<>();
    private static final List<Path> EXTRACT_ROOTS = new ArrayList<>();
    private static final AtomicBoolean SHUTDOWN_HOOK_REGISTERED = new AtomicBoolean(false);
    private static Path extractRoot;

    /**
     *
     * @return
     */
    public static String getClassName() {
        return className;
    }

    /**
     *
     * @param name
     */
    public static void setClassName(String name) {
        className = (name != null) ? name : "";
    }

    /**
     *
     * @param root
     * @param pattern
     */
    public static List<Path> findFile(Path root, String pattern) {
        List<Path> matches = new ArrayList<>();
        if ((root == null) || (pattern == null)) {
            return matches;
        }
        try {
            Finder finder = new Finder(pattern);
            Files.walkFileTree(root, finder);
            matches.addAll(finder.done());
        } catch (IOException ex) {
            Console.writeStackTrace(JavaLibrary.class.getName(), ex);
        }
        return matches;
    }

    /**
     *
     * @param path
     * @return
     */
    public static synchronized boolean isLibraryPath(Path path) {
        return PATHS.stream().anyMatch((t) -> (t.equals(path)));
    }

    static synchronized Path getExtractRoot() throws IOException {
        if ((extractRoot == null) || !Files.isDirectory(extractRoot)) {
            if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
                extractRoot = Files.createTempDirectory("decotofu-lib-",
                        PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            } else {
                extractRoot = Files.createTempDirectory("decotofu-lib-");
            }
            EXTRACT_ROOTS.add(extractRoot);
            ensureShutdownHookRegistered();
        }
        return extractRoot;
    }

    private static void ensureShutdownHookRegistered() {
        if (SHUTDOWN_HOOK_REGISTERED.compareAndSet(false, true)) {
            try {
                Runtime.getRuntime().addShutdownHook(
                        new Thread(JavaLibrary::cleanupExtractRoots, "decotofu-lib-cleanup"));
            } catch (IllegalStateException ignored) {
                // VM shutdown already in progress
            }
        }
    }

    private static void cleanupExtractRoots() {
        List<Path> roots;
        synchronized (JavaLibrary.class) {
            roots = new ArrayList<>(EXTRACT_ROOTS);
            EXTRACT_ROOTS.clear();
            extractRoot = null;
        }
        for (Path root : roots) {
            deleteRecursivelyBestEffort(root);
        }
    }

    static boolean isShutdownHookRegisteredForTest() {
        return SHUTDOWN_HOOK_REGISTERED.get();
    }

    static synchronized int trackedExtractRootCountForTest() {
        return EXTRACT_ROOTS.size();
    }

    static synchronized void resetExtractRootRefForTest() {
        extractRoot = null;
    }

    private static void deleteRecursivelyBestEffort(Path root) {
        if ((root == null) || !Files.exists(root)) {
            return;
        }
        try (var walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    private static boolean hasSymlinkBetween(Path root, Path target) {
        Path current = root;
        for (Path part : root.relativize(target)) {
            current = current.resolve(part);
            if (Files.isSymbolicLink(current)) {
                return true;
            }
        }
        return false;
    }

    /**
     *
     * @param classLoader
     * @param zipPath
     * @param systemLoad
     * @return
     */
    public static boolean extractResourceZip(ClassLoader classLoader, String zipPath, boolean systemLoad) {
        String zipName;

        if ((classLoader == null) || (zipPath == null) || zipPath.isEmpty()) {
            return false;
        }
        if (classLoader.getResource(zipPath) == null) {
            Console.write(JavaLibrary.class.getName(), I18n.get("log.javaLibrary.resourceNotFound", zipPath), true);
            return false;
        }

        zipName = removeFileExtension(Paths.get(zipPath).getFileName());
        Path local;
        try {
            local = getExtractRoot().resolve(zipName + "_" + Integer.toHexString(zipPath.hashCode()))
                    .toAbsolutePath().normalize();
        } catch (IOException ex) {
            Console.writeStackTrace(JavaLibrary.class.getName(), ex);
            return false;
        }

        // library paths check
        if (isLibraryPath(local)) {
            return true;
        }

        try (InputStream resourceStream = classLoader.getResourceAsStream(zipPath)) {
            if (resourceStream == null) {
                Console.write(JavaLibrary.class.getName(), I18n.get("log.javaLibrary.resourceNotFound", zipPath), true);
                return false;
            }
            Files.createDirectories(local);
            try (ZipInputStream zipInputStream = new ZipInputStream(resourceStream)) {
                ZipEntry zipEntry = zipInputStream.getNextEntry();
                while (zipEntry != null) {
                    Path file = resolveZipEntry(local, zipEntry);
                    if (file != null) {
                        if (zipEntry.isDirectory()) {
                            Files.createDirectories(file);
                        } else {
                            Files.createDirectories(file.getParent());
                            Files.copy(zipInputStream, file, StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                    zipInputStream.closeEntry();
                    zipEntry = zipInputStream.getNextEntry();
                }
            }
        } catch (IOException ex) {
            Console.writeStackTrace(JavaLibrary.class.getName(), ex);
            return false;
        }

        synchronized (JavaLibrary.class) {
            if (!isLibraryPath(local)) {
                // add PATHS
                PATHS.add(local);
            }
            // set java.library.path
            refreshLibraryPath();
        }
        return true;
    }

    /**
     * resolve an entry of a zip archive inside the destination directory
     *
     * @param targetDir
     * @param zipEntry
     * @return null when the entry would escape the destination directory
     */
    private static Path resolveZipEntry(Path targetDir, ZipEntry zipEntry) {
        Path destination = targetDir.toAbsolutePath().normalize();
        Path file;
        try {
            file = destination.resolve(zipEntry.getName()).normalize();
        } catch (InvalidPathException ex) {
            Console.write(JavaLibrary.class.getName(),
                    I18n.get("log.javaLibrary.zipSlip", zipEntry.getName()), true);
            return null;
        }

        if (!file.startsWith(destination) || (!zipEntry.isDirectory() && file.equals(destination))
                || hasSymlinkBetween(destination, file)) {
            Console.write(JavaLibrary.class.getName(),
                    I18n.get("log.javaLibrary.zipSlip", zipEntry.getName()), true);
            return null;
        }
        return file;
    }

    /**
     *
     * @param classLoader
     * @param resourcePath
     * @param systemLoad
     * @return
     */
    public static boolean extractResourceLibrary(ClassLoader classLoader, String resourcePath, boolean systemLoad) {
        Path resource;
        String libraryName;

        if ((classLoader == null) || (resourcePath == null) || resourcePath.isEmpty()) {
            return false;
        }

        resource = Paths.get(resourcePath);

        // library name
        libraryName = removeFileExtension(resource.getFileName());
        if (isLinux() || isMac()) {
            libraryName = stripLibraryPrefix(libraryName);
        }

        // library load check local
        if (isLibrary(libraryName)) {
            return false;
        }

        // library load check system
        if (systemLoad && loadLibrary(libraryName, systemLoad)) {
            return true;
        }

        if (classLoader.getResource(resourcePath) == null) {
            Console.write(JavaLibrary.class.getName(), I18n.get("log.javaLibrary.resourceNotFound", resourcePath), true);
            return false;
        }

        try {
            Path local = getExtractRoot();
            return addResourceLibraryPath(classLoader, resourcePath, local, libraryName, systemLoad);
        } catch (IOException ex) {
            Console.writeStackTrace(JavaLibrary.class.getName(), ex);
            return false;
        }
    }

    /**
     *
     * @param libraryName
     * @return the library name without the "lib" prefix when it has one
     */
    public static String stripLibraryPrefix(String libraryName) {
        if ((libraryName != null) && libraryName.startsWith("lib")) {
            return libraryName.substring("lib".length());
        }
        return libraryName;
    }

    /**
     *
     * @param classLoader
     * @param resourcePath
     * @param localPath
     * @param libraryName
     * @param systemLoad
     * @return
     */
    public static boolean addResourceLibraryPath(ClassLoader classLoader, String resourcePath, Path localPath,
            String libraryName, boolean systemLoad) {
        if ((classLoader == null) || (resourcePath == null) || (localPath == null) || (libraryName == null)) {
            return false;
        }
        String prefix, suffix;

        // set prefix suffix
        if (isWindows()) {
            prefix = "";
            suffix = ".dll";
        } else if (isLinux()) {
            prefix = "lib";
            suffix = ".so";
        } else if (isMac()) {
            prefix = "lib";
            suffix = ".dylib";
        } else {
            prefix = "";
            suffix = "";
        }

        Path normalizedLocal = localPath.toAbsolutePath().normalize();
        Path targetFile = normalizedLocal.resolve(prefix + libraryName + suffix);
        try (InputStream resourceStream = classLoader.getResourceAsStream(resourcePath)) {
            if (resourceStream == null) {
                Console.write(JavaLibrary.class.getName(), I18n.get("log.javaLibrary.resourceNotFound", resourcePath), true);
                return false;
            }

            // mkdir
            if (!Files.exists(normalizedLocal)) {
                Files.createDirectories(normalizedLocal);
            }
            // copy file
            Files.copy(resourceStream, targetFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            Console.writeStackTrace(JavaLibrary.class.getName(), ex);
            return false;
        }

        synchronized (JavaLibrary.class) {
            if (!isLibraryPath(normalizedLocal)) {
                PATHS.add(normalizedLocal);
            }
            refreshLibraryPath();
            return loadLibraryFile(libraryName, systemLoad, targetFile);
        }
    }

    /**
     *
     * @param path
     * @param libraryName
     * @param systemLoad
     * @return
     */
    public static synchronized boolean addLibraryPath(Path path, String libraryName, boolean systemLoad) {
        // library paths check
        if ((path != null) && Files.exists(path)) {
            if (Files.isRegularFile(path)) {
                path = path.toAbsolutePath().getParent();
                if (path == null) {
                    return false;
                }
            }
            path = path.toAbsolutePath().normalize();
            if (isLibraryPath(path)) {
                return loadLibrary(libraryName, systemLoad);
            }
            // add PATHS
            PATHS.add(path);
            // set java.library.path
            return setLibraryPath(libraryName, systemLoad);
        }
        return false;
    }

    /**
     *
     * @param libraryName
     * @param systemLoad
     * @return
     */
    public static synchronized boolean setLibraryPath(String libraryName, boolean systemLoad) {
        if (!PATHS.isEmpty()) {
            refreshLibraryPath();
            return loadLibrary(libraryName, systemLoad);
        }
        return false;
    }

    /**
     *
     * @param libraryName
     * @return
     */
    public static synchronized boolean isLibrary(String libraryName) {
        return LIBS.stream().anyMatch((lib) -> (lib.equals(libraryName)));
    }

    /**
     *
     * @param libraryName
     * @return
     */
    public static boolean loadLibrary(String libraryName) {
        return loadLibrary(libraryName, true);
    }

    /**
     * Loads and/or registers a native library name.
     *
     * <p>When {@code systemLoad} is {@code false}, the library name is intentionally registered
     * without calling {@link System#load} or {@link System#loadLibrary} (register-only mode for
     * libraries loaded externally by JNR-FFI or other loaders).
     *
     * @param libraryName native library name
     * @param systemLoad {@code true} to invoke {@link System#load}/{@link System#loadLibrary};
     *     {@code false} to register the library name without loading it via the JVM
     * @return {@code true} if the library was loaded/registered, {@code false} if already registered
     *     or loading failed
     */
    public static synchronized boolean loadLibrary(String libraryName, boolean systemLoad) {
        if ((libraryName == null) || libraryName.isEmpty()) {
            return false;
        }
        Path libraryFile = systemLoad ? findLibraryFile(libraryName) : null;
        return loadLibraryFile(libraryName, systemLoad, libraryFile);
    }

    private static synchronized boolean loadLibraryFile(String libraryName, boolean systemLoad, Path libraryFile) {
        if ((libraryName == null) || libraryName.isEmpty()) {
            return false;
        }
        if (isLibrary(libraryName)) {
            return false;
        }
        try {
            if (systemLoad) {
                if (libraryFile != null) {
                    // System.load() takes an absolute path, so it does not depend on the
                    // library search path cached inside the class loader
                    System.load(libraryFile.toAbsolutePath().toString());
                } else {
                    System.loadLibrary(libraryName);
                }
            }
            LIBS.add(libraryName);
            return true;
        } catch (UnsatisfiedLinkError ex) {
            if (libraryFile != null) {
                Console.writeStackTrace(JavaLibrary.class.getName(), ex);
            }
        } catch (SecurityException | NullPointerException ex) {
            Console.writeStackTrace(JavaLibrary.class.getName(), ex);
        }
        return false;
    }

    /**
     * search the collected library paths for a file matching the library name
     *
     * @param libraryName
     * @return null when no library file was found
     */
    private static Path findLibraryFile(String libraryName) {
        if ((libraryName == null) || libraryName.isEmpty()) {
            return null;
        }
        List<String> fileNames = new ArrayList<>();

        if (isWindows()) {
            fileNames.add(libraryName + ".dll");
        } else if (isLinux()) {
            fileNames.add("lib" + libraryName + ".so");
            fileNames.add(libraryName + ".so");
        } else if (isMac()) {
            fileNames.add("lib" + libraryName + ".dylib");
            fileNames.add(libraryName + ".dylib");
        }
        fileNames.add(libraryName);

        for (Path path : PATHS) {
            if (path == null) {
                continue;
            }
            for (String fileName : fileNames) {
                Path file = path.resolve(fileName);
                if (Files.isRegularFile(file)) {
                    return file;
                }
            }
        }
        return null;
    }

    /**
     *
     * @return
     */
    public static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    /**
     * rebuild java.library.path from the collected library directories
     *
     * @return
     */
    public static synchronized String refreshLibraryPath() {
        StringBuilder pathString = new StringBuilder(DEFAULT_LIBRARY_PATH);
        PATHS.stream().forEach((p) -> {
            if (p == null) {
                return;
            }
            try {
                String realPath = p.toRealPath().toString();
                if (pathString.length() > 0) {
                    pathString.append(File.pathSeparator);
                }
                pathString.append(realPath);
            } catch (IOException ex) {
                Console.writeStackTrace(JavaLibrary.class.getName(), ex);
            }
        });

        // JDK 12+ caches StaticProperty.javaLibraryPath() inside ClassLoader at VM startup
        // (so System.loadLibrary ignores later property updates), while jnr-ffi reads
        // java.library.path dynamically and JavaLibrary.loadLibrary uses System.load(absolutePath).
        System.setProperty("java.library.path", pathString.toString());
        return pathString.toString();
    }

    /**
     *
     * @return
     */
    public static boolean isLinux() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("linux");
    }

    /**
     *
     * @return
     */
    public static boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("mac");
    }

    /**
     *
     * @return
     */
    public static boolean is32Bit() {
        String arch;

        arch = System.getProperty("sun.arch.data.model");
        if (arch != null) {
            arch = arch.trim();
            if (!arch.isEmpty()) {
                return arch.equals("32");
            }
        }

        arch = System.getProperty("os.arch");
        if (arch != null) {
            arch = arch.trim();
            if (!arch.isEmpty()) {
                return arch.endsWith("86");
            }
        }
        return false;
    }

    /**
     *
     * @return
     */
    public static boolean is64Bit() {
        String arch;

        arch = System.getProperty("sun.arch.data.model");
        if (arch != null) {
            arch = arch.trim();
            if (!arch.isEmpty()) {
                return arch.equals("64");
            }
        }

        arch = System.getProperty("os.arch");
        if (arch != null) {
            arch = arch.trim();
            if (!arch.isEmpty()) {
                return arch.endsWith("64");
            }
        }
        return false;
    }

    /**
     *
     * @return
     */
    public static String getUserName() {
        return System.getProperty("user.name");
    }

    /**
     *
     * @param file
     * @return
     */
    public static String removeFileExtension(Path file) {
        if (file == null) {
            return "";
        }
        Path fileName = file.getFileName();
        return (fileName != null) ? removeFileExtension(fileName.toString()) : "";
    }

    /**
     *
     * @param name
     * @return
     */
    public static String removeFileExtension(String name) {
        if (name == null) {
            return "";
        }
        int lastDotPos = name.lastIndexOf('.');

        if (lastDotPos < 1) {
            return name;
        } else {
            return name.substring(0, lastDotPos);
        }
    }
}
