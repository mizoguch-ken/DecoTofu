package ken.mizoguch.decotofu;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link JavaLibrary}.
 */
class JavaLibraryTest {

    @TempDir
    Path tempDir;

    @Test
    void classNameAccessors() {
        JavaLibrary.setClassName("DecoTofuTest");
        assertEquals("DecoTofuTest", JavaLibrary.getClassName());
        JavaLibrary.setClassName("");
        assertEquals("", JavaLibrary.getClassName());
    }

    @Test
    void findFileMatchesGlobPattern() throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a");
        Files.writeString(tempDir.resolve("b.md"), "b");
        Path sub = Files.createDirectory(tempDir.resolve("sub"));
        Files.writeString(sub.resolve("c.txt"), "c");

        List<Path> matches = JavaLibrary.findFile(tempDir, "*.txt");
        assertEquals(2, matches.size());
        assertTrue(matches.stream().anyMatch((p) -> p.endsWith("a.txt")));
        assertTrue(matches.stream().anyMatch((p) -> p.endsWith("c.txt")));
    }

    @Test
    void findFileMissingRootReturnsEmptyList() {
        List<Path> matches = JavaLibrary.findFile(tempDir.resolve("no-such-root"), "*");
        assertTrue(matches.isEmpty());
    }

    @Test
    void loadLibraryInvalidArgumentsReturnFalse() {
        assertFalse(JavaLibrary.loadLibrary(null));
        assertFalse(JavaLibrary.loadLibrary(""));
        assertFalse(JavaLibrary.loadLibrary("decoTofuNoSuchLibraryXyz"));
        assertFalse(JavaLibrary.isLibrary("decoTofuNoSuchLibraryXyz"));
    }

    @Test
    void loadLibraryWithoutSystemLoadOnlyRegistersName() {
        assertFalse(JavaLibrary.isLibrary("registerOnlyLibXyz"));
        assertTrue(JavaLibrary.loadLibrary("registerOnlyLibXyz", false));
        assertTrue(JavaLibrary.isLibrary("registerOnlyLibXyz"));
        assertFalse(JavaLibrary.loadLibrary("registerOnlyLibXyz", false));
    }

    @Test
    void isLibraryPathFalseForUnregisteredPaths() {
        assertFalse(JavaLibrary.isLibraryPath(tempDir));
        assertFalse(JavaLibrary.isLibraryPath(Paths.get("no.such.dir")));
    }

    @Test
    void extractResourceInvalidArgumentsReturnFalse() {
        ClassLoader classLoader = JavaLibrary.class.getClassLoader();

        assertFalse(JavaLibrary.extractResourceLibrary(classLoader, null, false));
        assertFalse(JavaLibrary.extractResourceLibrary(classLoader, "", false));
        assertFalse(JavaLibrary.extractResourceZip(classLoader, null, false));
        assertFalse(JavaLibrary.extractResourceZip(classLoader, "", false));
    }

    @Test
    void extractResourceMissingResourceReturnsFalse() {
        ClassLoader classLoader = JavaLibrary.class.getClassLoader();

        assertFalse(JavaLibrary.extractResourceLibrary(classLoader, "missing.dll", false));
        assertFalse(JavaLibrary.extractResourceZip(classLoader, "missing.zip", false));
        assertFalse(JavaLibrary.extractResourceLibrary(null, "missing.dll", false));
        assertFalse(JavaLibrary.extractResourceZip(null, "missing.zip", false));
    }

    @Test
    void addLibraryPathWithRelativeFileDoesNotPoisonPaths() throws Exception {
        Path originalDir = Paths.get(System.getProperty("user.dir"));
        Path relativeFile = Files.createTempFile(originalDir, "decotofu-rel-", ".tmp");
        try {
            assertTrue(Files.isRegularFile(relativeFile));
            assertDoesNotThrow(() -> {
                JavaLibrary.addLibraryPath(relativeFile.getFileName(), "nonExistentRelLibXyz", false);
                JavaLibrary.refreshLibraryPath();
            });
            assertFalse(JavaLibrary.isLibraryPath(null));
        } finally {
            Files.deleteIfExists(relativeFile);
        }
    }

    @Test
    void extractResourceZipRejectsZipSlipEntriesAndExtractsValidFiles(@TempDir Path dir) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            zos.putNextEntry(new ZipEntry("../evil-escape.txt"));
            zos.write("bad".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("."));
            zos.write("dot".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("nested/ok.txt"));
            zos.write("good".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        byte[] zipBytes = baos.toByteArray();
        String zipBase = "zip-slip-test-" + System.nanoTime();
        String resourceName = zipBase + ".zip";
        URL dummyUrl;
        try {
            dummyUrl = dir.toUri().toURL();
        } catch (MalformedURLException ex) {
            throw new AssertionError(ex);
        }
        ClassLoader loader = new ClassLoader(JavaLibraryTest.class.getClassLoader()) {
            @Override
            public URL getResource(String name) {
                return resourceName.equals(name) ? dummyUrl : super.getResource(name);
            }

            @Override
            public InputStream getResourceAsStream(String name) {
                return resourceName.equals(name)
                        ? new ByteArrayInputStream(zipBytes)
                        : super.getResourceAsStream(name);
            }
        };

        assertTrue(JavaLibrary.extractResourceZip(loader, resourceName, false));
        String expectedSuffix = zipBase + "_" + Integer.toHexString(resourceName.hashCode());
        Path extractedDir = null;
        for (String entry : System.getProperty("java.library.path", "").split(Pattern.quote(File.pathSeparator))) {
            if ((entry == null) || entry.isEmpty()) {
                continue;
            }
            Path candidate = Paths.get(entry).toAbsolutePath().normalize();
            if ((candidate.getFileName() != null)
                    && expectedSuffix.equals(candidate.getFileName().toString())) {
                extractedDir = candidate;
                break;
            }
        }
        assertNotNull(extractedDir, "Expected extracted directory in java.library.path");
        assertTrue(JavaLibrary.isLibraryPath(extractedDir));
        assertTrue(Files.isRegularFile(extractedDir.resolve("nested/ok.txt")));
        assertEquals("good", Files.readString(extractedDir.resolve("nested/ok.txt"), StandardCharsets.UTF_8));
        assertFalse(Files.exists(extractedDir.getParent().resolve("evil-escape.txt")));
    }

    @Test
    void platformChecksMatchHostOsAndArch() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String archDataModel = System.getProperty("sun.arch.data.model");
        String osArch = System.getProperty("os.arch", "");

        assertEquals(os.startsWith("windows"), JavaLibrary.isWindows());
        assertEquals(os.startsWith("linux"), JavaLibrary.isLinux());
        assertEquals(os.startsWith("mac"), JavaLibrary.isMac());

        int osCount = (JavaLibrary.isWindows() ? 1 : 0)
                + (JavaLibrary.isLinux() ? 1 : 0)
                + (JavaLibrary.isMac() ? 1 : 0);
        assertTrue(osCount <= 1);
        assertFalse(JavaLibrary.is32Bit() && JavaLibrary.is64Bit());
        if ("64".equals(archDataModel != null ? archDataModel.trim() : "")) {
            assertTrue(JavaLibrary.is64Bit());
        } else if ("32".equals(archDataModel != null ? archDataModel.trim() : "")) {
            assertTrue(JavaLibrary.is32Bit());
        } else if (osArch.trim().endsWith("64")) {
            assertTrue(JavaLibrary.is64Bit());
        } else if (osArch.trim().endsWith("86")) {
            assertTrue(JavaLibrary.is32Bit());
        }
    }

    @Test
    void getExtractRootRecreatesMissingDirectoryAndRegistersSingleShutdownHook() throws Exception {
        Path first = JavaLibrary.getExtractRoot();
        assertNotNull(first);
        assertTrue(Files.isDirectory(first));
        assertTrue(JavaLibrary.isShutdownHookRegisteredForTest());
        int baseCount = JavaLibrary.trackedExtractRootCountForTest();

        JavaLibrary.resetExtractRootRefForTest();
        Path second = JavaLibrary.getExtractRoot();
        assertNotNull(second);
        assertTrue(Files.isDirectory(second));
        assertNotEquals(first, second);
        assertEquals(baseCount + 1, JavaLibrary.trackedExtractRootCountForTest());

        Files.deleteIfExists(second);
        Path third = JavaLibrary.getExtractRoot();
        assertNotNull(third);
        assertTrue(Files.isDirectory(third));
        assertNotEquals(second, third);
        assertEquals(baseCount + 2, JavaLibrary.trackedExtractRootCountForTest());
        assertTrue(JavaLibrary.isShutdownHookRegisteredForTest());
    }
}
