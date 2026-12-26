package com.patrickbuhagiar24.apup;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/**
 * The {@code update.json} file published next to each nightly APK.
 *
 * <p>Example (as written by the youtv CI):
 * <pre>
 * {
 *   "versionCode": 2524,
 *   "versionName": "33.02-nightly-32",
 *   "sha256": "0123...64 hex chars...",
 *   "size": 57020948,
 *   "applicationId": "org.smarttube.stable",
 *   "minSdk": 28,
 *   "abi": "armeabi-v7a",
 *   "apk": "SmartTube-armeabi-v7a.apk"
 * }
 * </pre>
 *
 * All fields are checked before anything is downloaded or installed:
 * this app must never install a build for another app, another ABI,
 * or a newer Android than the p291 runs.
 */
public final class UpdateManifest {

    /** Smallest APK we accept. A real SmartTube build is tens of MB. */
    public static final long MIN_APK_SIZE_BYTES = 1_000_000L;

    private final int mVersionCode;
    private final String mVersionName;
    private final String mSha256;
    private final long mSizeBytes;
    private final String mApplicationId;
    private final int mMinSdk;
    private final String mAbi;
    private final String mApk;

    public UpdateManifest(int versionCode, String versionName, String sha256, long sizeBytes,
                          String applicationId, int minSdk, String abi, String apk) {
        mVersionCode = versionCode;
        mVersionName = versionName;
        mSha256 = sha256;
        mSizeBytes = sizeBytes;
        mApplicationId = applicationId;
        mMinSdk = minSdk;
        mAbi = abi;
        mApk = apk;
    }

    public static UpdateManifest parse(String json) throws JSONException {
        JSONObject obj = new JSONObject(json);

        return new UpdateManifest(
                obj.getInt("versionCode"),
                obj.getString("versionName"),
                obj.optString("sha256", ""),
                obj.optLong("size", 0L),
                obj.getString("applicationId"),
                obj.optInt("minSdk", 0),
                obj.getString("abi"),
                obj.getString("apk"));
    }

    /**
     * @return {@code null} when the manifest is safe to use for this target
     *         on this device, otherwise a short English error message.
     */
    public String validate(UpdateTarget target, int deviceSdkInt) {
        if (!target.getApplicationId().equals(mApplicationId)) {
            return "Update manifest is for a different app (" + mApplicationId + ").";
        }
        if (!DeviceGate.SUPPORTED_ABI.equals(mAbi)) {
            return "Update manifest is for ABI " + mAbi + ", not armeabi-v7a.";
        }
        if (!target.getApkFileName().equals(mApk)) {
            return "Update manifest names an unexpected APK file (" + mApk + ").";
        }
        if (mApk.contains("/") || mApk.contains("..")) {
            return "Update manifest names an invalid APK file.";
        }
        if (mMinSdk > deviceSdkInt) {
            return "This build needs Android API " + mMinSdk
                    + ", but this device is API " + deviceSdkInt + ".";
        }
        if (mVersionCode <= 0) {
            return "Update manifest has an invalid versionCode.";
        }
        if (mSizeBytes < MIN_APK_SIZE_BYTES) {
            return "Update manifest has an invalid APK size.";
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

    public String getVersionName() {
        return mVersionName;
    }

    public String getSha256() {
        return mSha256.toLowerCase(Locale.US);
    }

    public long getSizeBytes() {
        return mSizeBytes;
    }

    public String getApplicationId() {
        return mApplicationId;
    }

    public int getMinSdk() {
        return mMinSdk;
    }

    public String getAbi() {
        return mAbi;
    }

    public String getApk() {
        return mApk;
    }
}
