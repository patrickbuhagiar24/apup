package com.patrickbuhagiar24.apup;

import org.json.JSONException;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class UpdateManifestTest {

    private static final String SHA256 =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    private static String manifestJson(int versionCode, String applicationId, int minSdk,
                                       String abi, String apk, long size, String sha256) {
        return "{"
                + "\"versionCode\":" + versionCode + ","
                + "\"versionName\":\"33.02-nightly-32\","
                + "\"sha256\":\"" + sha256 + "\","
                + "\"size\":" + size + ","
                + "\"applicationId\":\"" + applicationId + "\","
                + "\"minSdk\":" + minSdk + ","
                + "\"abi\":\"" + abi + "\","
                + "\"apk\":\"" + apk + "\""
                + "}";
    }

    private static UpdateManifest smartTubeManifest() throws JSONException {
        return UpdateManifest.parse(manifestJson(
                2524, "org.smarttube.stable", 28, "armeabi-v7a",
                "SmartTube-armeabi-v7a.apk", 57020948L, SHA256));
    }

    @Test
    public void parseReadsAllFields() throws Exception {
        UpdateManifest manifest = smartTubeManifest();

        assertEquals(2524, manifest.getVersionCode());
        assertEquals("33.02-nightly-32", manifest.getVersionName());
        assertEquals(SHA256, manifest.getSha256());
        assertEquals(57020948L, manifest.getSizeBytes());
        assertEquals("org.smarttube.stable", manifest.getApplicationId());
        assertEquals(28, manifest.getMinSdk());
        assertEquals("armeabi-v7a", manifest.getAbi());
        assertEquals("SmartTube-armeabi-v7a.apk", manifest.getApk());
    }

    @Test
    public void parseFailsWithoutVersionCode() {
        try {
            UpdateManifest.parse("{\"versionName\":\"1.0\"}");
            fail("Expected JSONException for a missing versionCode");
        } catch (JSONException expected) {
            // Required field missing: the manifest must be rejected.
        }
    }

    @Test
    public void validManifestPassesValidation() throws Exception {
        assertNull(smartTubeManifest().validate(UpdateTarget.SMART_TUBE, 28));
    }

    @Test
    public void manifestForAnotherAppIsRejected() throws Exception {
        UpdateManifest manifest = UpdateManifest.parse(manifestJson(
                2524, "com.example.other", 28, "armeabi-v7a",
                "SmartTube-armeabi-v7a.apk", 57020948L, SHA256));

        assertNotNull(manifest.validate(UpdateTarget.SMART_TUBE, 28));
    }

    @Test
    public void manifestForAnotherAbiIsRejected() throws Exception {
        UpdateManifest manifest = UpdateManifest.parse(manifestJson(
                2524, "org.smarttube.stable", 28, "arm64-v8a",
                "SmartTube-armeabi-v7a.apk", 57020948L, SHA256));

        assertNotNull(manifest.validate(UpdateTarget.SMART_TUBE, 28));
    }

    @Test
    public void manifestWithUnexpectedApkNameIsRejected() throws Exception {
        UpdateManifest manifest = UpdateManifest.parse(manifestJson(
                2524, "org.smarttube.stable", 28, "armeabi-v7a",
                "SmartTube-armeabi-v7a.apk", 57020948L, SHA256));

        // The SmartTube manifest must not be usable for the Apup target.
        assertNotNull(manifest.validate(UpdateTarget.APUP, 28));
    }

    @Test
    public void manifestNeedingNewerAndroidIsRejected() throws Exception {
        UpdateManifest manifest = UpdateManifest.parse(manifestJson(
                2524, "org.smarttube.stable", 29, "armeabi-v7a",
                "SmartTube-armeabi-v7a.apk", 57020948L, SHA256));

        assertNotNull(manifest.validate(UpdateTarget.SMART_TUBE, 28));
    }

    @Test
    public void manifestWithTinySizeIsRejected() throws Exception {
        UpdateManifest manifest = UpdateManifest.parse(manifestJson(
                2524, "org.smarttube.stable", 28, "armeabi-v7a",
                "SmartTube-armeabi-v7a.apk", 10L, SHA256));

        assertNotNull(manifest.validate(UpdateTarget.SMART_TUBE, 28));
    }

    @Test
    public void manifestWithBadSha256IsRejected() throws Exception {
        UpdateManifest manifest = UpdateManifest.parse(manifestJson(
                2524, "org.smarttube.stable", 28, "armeabi-v7a",
                "SmartTube-armeabi-v7a.apk", 57020948L, "not-a-hash"));

        assertNotNull(manifest.validate(UpdateTarget.SMART_TUBE, 28));
    }

    @Test
    public void newerVersionCodeIsAnUpdate() throws Exception {
        assertTrue(smartTubeManifest().isNewerThan(2523));
    }

    @Test
    public void sameVersionCodeIsNotAnUpdate() throws Exception {
        assertTrue(!smartTubeManifest().isNewerThan(2524));
    }

    @Test
    public void olderVersionCodeIsNotAnUpdate() throws Exception {
        assertTrue(!smartTubeManifest().isNewerThan(3000));
    }

    @Test
    public void mokoTargetManifestIsValidForMoko() throws Exception {
        UpdateManifest manifest = UpdateManifest.parse(manifestJson(
                2290705, "org.xbmc.kodi", 28, "armeabi-v7a",
                "Moko-armeabi-v7a.apk", 72527284L, SHA256));

        assertNull(manifest.validate(UpdateTarget.MOKO, 28));
    }

    @Test
    public void apupTargetManifestIsValidForApup() throws Exception {
        UpdateManifest manifest = UpdateManifest.parse(manifestJson(
                1001, "com.patrickbuhagiar24.apup", 28, "armeabi-v7a",
                "Apup-armeabi-v7a.apk", 250000L + 1000000L, SHA256));

        assertNull(manifest.validate(UpdateTarget.APUP, 28));
    }
}
