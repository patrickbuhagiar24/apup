package com.patrickbuhagiar24.apup;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ApkVerifierTest {

    /** Creates a plain (non-zip) file just over the 1 MB minimum size. */
    private File largeTempFile() throws Exception {
        File file = File.createTempFile("apk-verifier-test", ".bin");
        FileOutputStream out = new FileOutputStream(file);
        try {
            byte[] chunk = new byte[8192];
            long remaining = UpdateManifest.MIN_APK_SIZE_BYTES + 1;
            while (remaining > 0) {
                int write = (int) Math.min(chunk.length, remaining);
                out.write(chunk, 0, write);
                remaining -= write;
            }
        } finally {
            out.close();
        }
        return file;
    }

    /** Creates a zip APK with the given entry names. */
    private File zipWithEntries(String... entryNames) throws Exception {
        File file = File.createTempFile("apk-verifier-test", ".apk");
        ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file));
        try {
            for (String name : entryNames) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(new byte[]{1, 2, 3});
                zip.closeEntry();
            }
        } finally {
            zip.close();
        }
        return file;
    }

    @Test
    public void missingFileIsRejected() {
        File missing = new File("/nonexistent/path/update.apk");
        assertNotNull(ApkVerifier.verifyFile(missing, 0, ""));
    }

    @Test
    public void tooSmallFileIsRejected() throws Exception {
        File file = File.createTempFile("apk-verifier-test", ".bin");
        try {
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(new byte[]{1, 2, 3});
            } finally {
                out.close();
            }
            assertNotNull(ApkVerifier.verifyFile(file, 0, ""));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    @Test
    public void sizeMismatchIsRejected() throws Exception {
        File file = largeTempFile();
        try {
            assertNotNull(ApkVerifier.verifyFile(file, file.length() + 1, ""));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    @Test
    public void shaMismatchIsRejected() throws Exception {
        File file = largeTempFile();
        try {
            String wrongSha = Sha256.hashBytes(new byte[]{9, 9, 9});
            assertNotNull(ApkVerifier.verifyFile(file, file.length(), wrongSha));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    @Test
    public void matchingSizeAndShaPass() throws Exception {
        File file = largeTempFile();
        try {
            String sha = Sha256.hashFile(file);
            assertNull(ApkVerifier.verifyFile(file, file.length(), sha));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    @Test
    public void armeabiV7aEntriesAreDetected() throws Exception {
        File file = zipWithEntries("lib/armeabi-v7a/libfoo.so", "classes.dex");
        try {
            assertTrue(ApkVerifier.containsAbi(file, "armeabi-v7a"));
            assertFalse(ApkVerifier.hasForeignAbi(file));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    @Test
    public void arm64EntriesAreForeign() throws Exception {
        File file = zipWithEntries("lib/arm64-v8a/libfoo.so", "classes.dex");
        try {
            assertFalse(ApkVerifier.containsAbi(file, "armeabi-v7a"));
            assertTrue(ApkVerifier.hasForeignAbi(file));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    @Test
    public void apkWithoutNativeLibrariesHasNoForeignAbi() throws Exception {
        // Apup itself is pure Java and ships no .so files: that must pass.
        File file = zipWithEntries("classes.dex", "AndroidManifest.xml");
        try {
            assertFalse(ApkVerifier.hasForeignAbi(file));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }
}
