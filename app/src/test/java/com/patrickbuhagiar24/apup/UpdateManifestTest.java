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

    private static String manifestJson(int versionCode, String sha256) {
        return "{"
                + "\"versionCode\":" + versionCode + ","
                + "\"sha256\":\"" + sha256 + "\""
                + "}";
    }

    private static UpdateManifest youtvManifest() throws JSONException {
        return UpdateManifest.parse(manifestJson(2524, SHA256));
    }

    @Test
    public void parseReadsVersionCodeAndSha() throws Exception {
        UpdateManifest manifest = youtvManifest();

        assertEquals(2524, manifest.getVersionCode());
        assertEquals(SHA256, manifest.getSha256());
        assertEquals("", manifest.getVersionName());
    }

    @Test
    public void parseFailsWithoutVersionCode() {
        try {
            UpdateManifest.parse("{\"sha256\":\"" + SHA256 + "\"}");
            fail("Expected JSONException for a missing versionCode");
        } catch (JSONException expected) {
            // Required field missing: the manifest must be rejected.
        }
    }

    @Test
    public void validManifestPassesValidation() throws Exception {
        assertNull(youtvManifest().validate());
    }

    @Test
    public void legacyManifestWithExtraFieldsIsAccepted() throws Exception {
        // Nightly manifests written before the 2-field switch carried
        // extra fields; they must keep working (extras ignored), and the
        // optional versionName is still read for display.
        UpdateManifest manifest = UpdateManifest.parse("{"
                + "\"versionCode\":2524,"
                + "\"versionName\":\"33.02-nightly-32\","
                + "\"sha256\":\"" + SHA256 + "\","
                + "\"size\":57020964,"
                + "\"applicationId\":\"org.smarttube.stable\","
                + "\"minSdk\":28,"
                + "\"abi\":\"armeabi-v7a\","
                + "\"apk\":\"Youtv-armeabi-v7a.apk\""
                + "}");

        assertNull(manifest.validate());
        assertEquals("33.02-nightly-32", manifest.getVersionName());
    }

    @Test
    public void manifestWithBadSha256IsRejected() throws Exception {
        UpdateManifest manifest = UpdateManifest.parse(manifestJson(2524, "not-a-hash"));

        assertNotNull(manifest.validate());
    }

    @Test
    public void manifestWithoutSha256IsRejected() throws Exception {
        UpdateManifest manifest = UpdateManifest.parse("{\"versionCode\":2524}");

        assertNotNull(manifest.validate());
    }

    @Test
    public void manifestWithInvalidVersionCodeIsRejected() throws Exception {
        UpdateManifest manifest = UpdateManifest.parse(manifestJson(0, SHA256));

        assertNotNull(manifest.validate());
    }

    @Test
    public void newerVersionCodeIsAnUpdate() throws Exception {
        assertTrue(youtvManifest().isNewerThan(2523));
    }

    @Test
    public void sameVersionCodeIsNotAnUpdate() throws Exception {
        assertTrue(!youtvManifest().isNewerThan(2524));
    }

    @Test
    public void olderVersionCodeIsNotAnUpdate() throws Exception {
        assertTrue(!youtvManifest().isNewerThan(3000));
    }
}
