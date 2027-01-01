package com.patrickbuhagiar24.apup;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/**
 * The {@code update.json} file published next to each nightly APK.
 *
 * <p>It deliberately carries only the two facts Apup cannot know on its
 * own: the latest {@code versionCode} (to decide whether an update exists
 * without downloading tens of MB first) and the APK's {@code sha256}
 * (to prove the downloaded file is exactly the CI build). Everything else
 * is fixed by the {@link UpdateTarget} (applicationId, APK file name) or
 * read from the downloaded APK itself (package, minSdk, native ABIs):
 *
 * <pre>
 * {
 *   "versionCode": 2524,
 *   "sha256": "0123...64 hex chars..."
 * }
 * </pre>
 *
 * <p>Older nightly releases wrote extra fields (versionName, size,
 * applicationId, minSdk, abi, apk). They are ignored when present so an
 * older manifest keeps working during the switch; {@code versionName} is
 * still read when present because it makes the card display nicer.
 */
public final class UpdateManifest {

    /** Smallest APK we accept. A real Youtv build is tens of MB. */
    public static final long MIN_APK_SIZE_BYTES = 1_000_000L;

    private final int mVersionCode;
    private final String mSha256;
    private final String mVersionName;

    public UpdateManifest(int versionCode, String sha256, String versionName) {
        mVersionCode = versionCode;
        mSha256 = sha256;
        mVersionName = versionName;
    }

    public static UpdateManifest parse(String json) throws JSONException {
        JSONObject obj = new JSONObject(json);

        return new UpdateManifest(
                obj.getInt("versionCode"),
                obj.optString("sha256", ""),
                obj.optString("versionName", ""));
    }

    /**
     * @return {@code null} when the manifest is usable, otherwise a short
     *         English error message. Package, minSdk and ABI checks happen
     *         on the downloaded APK (see {@link ApkVerifier}), against the
     *         fixed target, not against manifest fields.
     */
    public String validate() {
        if (mVersionCode <= 0) {
            return "Update manifest has an invalid versionCode.";
        }
        if (!isSha256Hex(mSha256)) {
            return "Update manifest has an invalid SHA-256 hash.";
        }
        return null;
    }

    /** True when the manifest build can be installed over the installed one. */
    public boolean isNewerThan(int installedVersionCode) {
        return mVersionCode > installedVersionCode;
    }

    static boolean isSha256Hex(String value) {
        if (value == null || value.length() != 64) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    public int getVersionCode() {
        return mVersionCode;
    }

    public String getSha256() {
        return mSha256.toLowerCase(Locale.US);
    }

    /** Display name from older manifests; empty for current 2-field ones. */
    public String getVersionName() {
        return mVersionName;
    }
}
