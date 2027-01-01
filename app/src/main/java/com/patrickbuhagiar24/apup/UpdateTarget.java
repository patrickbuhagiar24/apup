package com.patrickbuhagiar24.apup;

/**
 * One app that Apup can update, and where its update comes from.
 *
 * <p>Every target follows the update pattern prepared in the youtv project:
 * a rolling GitHub release named {@code nightly} holds one APK plus a
 * 2-field {@code update.json} manifest (versionCode, sha256). Everything
 * else about the target — applicationId, APK file name, API 28,
 * armeabi-v7a — is fixed here or read from the downloaded APK itself.
 * CI rewrites that release on every build on the default branch, with a
 * versionCode that only goes up.
 */
public final class UpdateTarget {

    /** Youtv (SmartTube flavor ststable) as built by the youtv project. */
    public static final UpdateTarget SMART_TUBE = new UpdateTarget(
            "smarttube",
            "org.smarttube.stable",
            "https://github.com/patrickbuhagiar24/youtv/releases/download/nightly/update.json",
            "https://github.com/patrickbuhagiar24/youtv/releases/download/nightly/",
            "Youtv-armeabi-v7a.apk");

    /** Moko (modified Kodi) as built by the moko project. */
    public static final UpdateTarget MOKO = new UpdateTarget(
            "moko",
            "org.xbmc.kodi",
            "https://github.com/patrickbuhagiar24/moko/releases/download/nightly/update.json",
            "https://github.com/patrickbuhagiar24/moko/releases/download/nightly/",
            "Moko-armeabi-v7a.apk");

    /** Apup itself, published by this project's own CI in the same way. */
    public static final UpdateTarget APUP = new UpdateTarget(
            "apup",
            "com.patrickbuhagiar24.apup",
            "https://github.com/patrickbuhagiar24/apup/releases/download/nightly/update.json",
            "https://github.com/patrickbuhagiar24/apup/releases/download/nightly/",
            "Apup-armeabi-v7a.apk");

    private final String mId;
    private final String mApplicationId;
    private final String mManifestUrl;
    private final String mApkBaseUrl;
    private final String mApkFileName;

    public UpdateTarget(String id, String applicationId, String manifestUrl,
                        String apkBaseUrl, String apkFileName) {
        mId = id;
        mApplicationId = applicationId;
        mManifestUrl = manifestUrl;
        mApkBaseUrl = apkBaseUrl;
        mApkFileName = apkFileName;
    }

    public String getId() {
        return mId;
    }

    public String getApplicationId() {
        return mApplicationId;
    }

    public String getManifestUrl() {
        return mManifestUrl;
    }

    public String getApkFileName() {
        return mApkFileName;
    }

    /** Download URL for this target's fixed APK file name. */
    public String apkUrl(String apkFileName) {
        return mApkBaseUrl + apkFileName;
    }
}
