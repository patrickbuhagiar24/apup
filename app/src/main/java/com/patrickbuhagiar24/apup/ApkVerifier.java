package com.patrickbuhagiar24.apup;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Verifies a downloaded APK before the system installer is allowed to see it.
 *
 * <p>The original SmartTube updater only checked "file is fresh, bigger
 * than 1 MB, and the package name is ours". This updater keeps that idea
 * and adds the checks the youtv nightly manifest makes possible: exact
 * size, SHA-256, exact versionCode, minSdk, and no native libraries
 * for any architecture other than armeabi-v7a (the p291 is 32-bit).
 */
final class ApkVerifier {

    private ApkVerifier() {
    }

    /**
     * Runs every check that does not need Android APIs.
     *
     * @param expectedSha256 lower-case hex, may be empty to skip that check
     * @return {@code null} when the file is acceptable, else an error message
     */
    static String verifyFile(File apk, long expectedSizeBytes, String expectedSha256) {
        if (apk == null || !apk.isFile()) {
            return "Downloaded file is missing.";
        }
        if (apk.length() < UpdateManifest.MIN_APK_SIZE_BYTES) {
            return "Downloaded file is too small to be an APK.";
        }
        if (expectedSizeBytes > 0 && apk.length() != expectedSizeBytes) {
            return "Downloaded file size does not match the update manifest.";
        }
        if (expectedSha256 != null && expectedSha256.length() > 0) {
            String actual;
            try {
                actual = Sha256.hashFile(apk);
            } catch (IOException e) {
                return "Could not read the downloaded file: " + messageOf(e);
            }
            if (!expectedSha256.equalsIgnoreCase(actual)) {
                return "Downloaded file does not match the SHA-256 hash in the update manifest.";
            }
        }
        // Native libraries, when present, must be for this machine only.
        // A pure-Java APK (Apup itself) ships no .so files at all and is fine;
        // the SHA-256 check above already proves the file is the CI build.
        if (hasForeignAbi(apk)) {
            return "Downloaded APK contains libraries for another architecture.";
        }
        return null;
    }

    /**
     * Runs the package-level checks against the Android package manager.
     *
     * @return {@code null} when the APK is acceptable, else an error message
     */
    static String verifyPackage(Context context, File apk, UpdateManifest manifest) {
        PackageInfo info = context.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);
        if (info == null) {
            return "Downloaded file is not a valid APK.";
        }
        if (!manifest.getApplicationId().equals(info.packageName)) {
            return "Downloaded APK is for a different app (" + info.packageName + ").";
        }
        if ((int) info.getLongVersionCode() != manifest.getVersionCode()) {
            return "Downloaded APK versionCode does not match the update manifest.";
        }
        // ApplicationInfo.minSdkVersion exists since API 24; this app is API 28+.
        if (info.applicationInfo != null && info.applicationInfo.minSdkVersion > Build.VERSION.SDK_INT) {
            return "Downloaded APK needs a newer Android than this device has.";
        }
        return null;
    }

    /** Full check used after a download finishes. */
    static String verifyDownload(Context context, File apk, UpdateManifest manifest) {
        String error = verifyFile(apk, manifest.getSizeBytes(), manifest.getSha256());
        if (error != null) {
            return error;
        }
        return verifyPackage(context, apk, manifest);
    }

    /** True when the APK (a zip) has at least one {@code lib/<abi>/} entry. */
    static boolean containsAbi(File apk, String abi) {
        return hasAbiEntry(apk, abi);
    }

    /** True when the APK ships native libraries for any other ABI. */
    static boolean hasForeignAbi(File apk) {
        if (apk == null || !apk.isFile()) {
            return false;
        }
        ZipFile zip = openQuietly(apk);
        if (zip == null) {
            return false;
        }
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String abi = abiOf(entries.nextElement().getName());
                if (abi != null && !DeviceGate.SUPPORTED_ABI.equals(abi)) {
                    return true;
                }
            }
            return false;
        } finally {
            closeQuietly(zip);
        }
    }

    private static boolean hasAbiEntry(File apk, String abi) {
        if (apk == null || !apk.isFile()) {
            return false;
        }
        ZipFile zip = openQuietly(apk);
        if (zip == null) {
            return false;
        }
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                if (abi.equals(abiOf(entries.nextElement().getName()))) {
                    return true;
                }
            }
            return false;
        } finally {
            closeQuietly(zip);
        }
    }

    /** @return the ABI segment of a {@code lib/<abi>/...} entry, else null */
    private static String abiOf(String entryName) {
        if (entryName == null || !entryName.startsWith("lib/")) {
            return null;
        }
        int slash = entryName.indexOf('/', 4);
        if (slash <= 4) {
            return null;
        }
        return entryName.substring(4, slash);
    }

    private static ZipFile openQuietly(File file) {
        try {
            return new ZipFile(file);
        } catch (IOException e) {
            return null;
        }
    }

    private static void closeQuietly(ZipFile zip) {
        try {
            zip.close();
        } catch (IOException ignored) {
            // Nothing useful to do while closing a read-only zip.
        }
    }

    private static String messageOf(Exception e) {
        String message = e.getMessage();
        return message != null && message.length() > 0 ? message : e.getClass().getSimpleName();
    }
}
