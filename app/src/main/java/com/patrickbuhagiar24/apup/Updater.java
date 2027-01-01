package com.patrickbuhagiar24.apup;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.StatFs;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Update controller for one {@link UpdateTarget}: check the nightly
 * manifest, compare versionCodes with the installed app, download the APK,
 * verify it, and hand it to the system installer.
 *
 * <p>This is the companion-app version of the flow SmartTube used to run
 * inside itself: fetch the update manifest, compare versionCode, download
 * the APK, check the package, then install. The difference is that the
 * comparison is against {@code org.smarttube.stable} (readable through the
 * package manager), and the nightly manifest from youtv additionally
 * carries the APK SHA-256 used for verification here.
 *
 * <p>All background work runs on the single executor owned by the activity,
 * so the targets never download at the same time on this 1 GB RAM box.
 * Every state change is reported back on the main thread handler.
 */
public final class Updater {

    public enum State {
        UNKNOWN,
        CHECKING,
        UP_TO_DATE,
        UPDATE_AVAILABLE,
        DOWNLOADING,
        READY_TO_INSTALL,
        ERROR
    }

    public interface Listener {
        void onStateChanged(Updater source);

        void onProgress(Updater source, int percent, long downloadedBytes, long totalBytes);
    }

    /** Extra free space kept aside for the installer beyond the APK itself. */
    private static final long FREE_SPACE_MARGIN_BYTES = 16L * 1024 * 1024;

    private final UpdateTarget mTarget;
    private final Context mContext;
    private final ExecutorService mExecutor;
    private final Handler mMainHandler;
    private final Listener mListener;
    private final AtomicBoolean mCancelled = new AtomicBoolean(false);

    private volatile State mState = State.UNKNOWN;
    private volatile UpdateManifest mManifest;
    private volatile File mDownloadedFile;
    private volatile String mErrorMessage;
    private volatile boolean mInstalledPresent;
    private volatile int mInstalledVersionCode = -1;
    private volatile String mInstalledVersionName;
    private volatile boolean mShowInstallHint;
    private volatile boolean mAutoInstallLaunched;

    public Updater(UpdateTarget target, Context context, ExecutorService executor,
                   Handler mainHandler, Listener listener) {
        mTarget = target;
        mContext = context.getApplicationContext();
        mExecutor = executor;
        mMainHandler = mainHandler;
        mListener = listener;
        refreshInstalledVersion();
    }

    /** Reads the installed version of the target app from the package manager. */
    public void refreshInstalledVersion() {
        try {
            PackageInfo info = mContext.getPackageManager()
                    .getPackageInfo(mTarget.getApplicationId(), 0);
            mInstalledPresent = true;
            mInstalledVersionCode = (int) info.getLongVersionCode();
            mInstalledVersionName = info.versionName != null ? info.versionName : "";
        } catch (PackageManager.NameNotFoundException e) {
            mInstalledPresent = false;
            mInstalledVersionCode = -1;
            mInstalledVersionName = null;
        }
        cleanupDownloadedFileIfInstalled();
    }

    /**
     * Deletes the downloaded APK once the installed app has reached the
     * downloaded build (the user finished installing it). This runs whenever
     * the installed version is refreshed, notably onResume after returning
     * from the system installer. A cancelled install keeps the file, so the
     * INSTALL button can retry without downloading again.
     */
    private void cleanupDownloadedFileIfInstalled() {
        File file = mDownloadedFile;
        if (file == null || mManifest == null || !mInstalledPresent
                || mInstalledVersionCode < mManifest.getVersionCode()) {
            return;
        }
        if (file.isFile() && !file.delete()) {
            return;
        }
        mDownloadedFile = null;
        if (mState == State.READY_TO_INSTALL) {
            setState(State.UP_TO_DATE, null);
        }
    }

    private static void deleteDownloadedFileQuietly(File file) {
        if (file != null && file.isFile()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    public void check() {
        if (isBusy()) {
            return;
        }
        refreshInstalledVersion();
        mDownloadedFile = null;
        mAutoInstallLaunched = false;
        mCancelled.set(false);
        setState(State.CHECKING, null);

        mExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    UpdateManifest manifest = UpdateClient.fetchManifest(mTarget.getManifestUrl());
                    String error = manifest.validate();
                    if (error != null) {
                        throw new IllegalStateException(error);
                    }
                    mManifest = manifest;
                    refreshInstalledVersion();
                    if (!mInstalledPresent || manifest.isNewerThan(mInstalledVersionCode)) {
                        setState(State.UPDATE_AVAILABLE, null);
                    } else {
                        deleteDownloadedFileQuietly(downloadDestination());
                        setState(State.UP_TO_DATE, null);
                    }
                } catch (Exception e) {
                    setState(State.ERROR, messageOf(e));
                }
            }
        });
    }

    public void download() {
        if (isBusy() || mManifest == null || mState != State.UPDATE_AVAILABLE) {
            return;
        }

        long freeBytes = freeSpaceBytes();
        // The 2-field manifest carries no APK size, so only the safety
        // margin is checked up front; a disk that fills mid-download
        // surfaces as a normal download error.
        if (freeBytes > 0 && freeBytes < FREE_SPACE_MARGIN_BYTES) {
            setState(State.ERROR, "Not enough free space to download this update. "
                    + "Free up space and try again.");
            return;
        }

        mAutoInstallLaunched = false;
        mCancelled.set(false);
        setState(State.DOWNLOADING, null);

        final UpdateManifest manifest = mManifest;
        mExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    File file = UpdateClient.download(
                            mTarget.apkUrl(mTarget.getApkFileName()),
                            downloadDestination(),
                            new UpdateClient.ProgressListener() {
                                @Override
                                public void onProgress(int percent, long downloadedBytes, long totalBytes) {
                                    notifyProgress(percent, downloadedBytes, totalBytes);
                                }
                            },
                            mCancelled::get);

                    String error = ApkVerifier.verifyDownload(mContext, file, manifest, mTarget);
                    if (error != null) {
                        //noinspection ResultOfMethodCallIgnored
                        file.delete();
                        throw new IllegalStateException(error);
                    }
                    mDownloadedFile = file;
                    setState(State.READY_TO_INSTALL, null);
                } catch (Exception e) {
                    setState(State.ERROR, messageOf(e));
                }
            }
        });
    }

    /**
     * Installs the verified APK with the system installer.
     *
     * @return true when the installer was opened; false when the user must
     *         first allow installs (Settings was opened instead)
     */
    public boolean install(Activity activity) {
        if (mState != State.READY_TO_INSTALL || mDownloadedFile == null
                || !mDownloadedFile.isFile()) {
            return false;
        }
        if (!ApkInstaller.canRequestInstalls(activity)) {
            mShowInstallHint = true;
            ApkInstaller.openInstallPermissionSettings(activity);
            notifyChanged();
            return false;
        }
        try {
            mShowInstallHint = false;
            ApkInstaller.install(activity, mDownloadedFile);
            notifyChanged();
            return true;
        } catch (RuntimeException e) {
            setState(State.ERROR, messageOf(e));
            return false;
        }
    }

    /**
     * Goes straight to the system installer once a download has finished
     * and verified (state {@code READY_TO_INSTALL}). One-shot per download:
     * if the installer is cancelled, or the install permission is missing
     * (Settings is opened instead), the INSTALL button stays available for
     * a manual retry.
     *
     * @return true when the installer was opened
     */
    public boolean tryAutoInstall(Activity activity) {
        if (mState != State.READY_TO_INSTALL || mDownloadedFile == null
                || mAutoInstallLaunched) {
            return false;
        }
        mAutoInstallLaunched = true;
        return install(activity);
    }

    /** Cancels a running download. The shared executor belongs to the activity. */
    public void cancel() {
        mCancelled.set(true);
    }

    public boolean isBusy() {
        return mState == State.CHECKING || mState == State.DOWNLOADING;
    }

    private File downloadDestination() {
        return new File(new File(mContext.getCacheDir(), "updates"), mTarget.getApkFileName());
    }

    private long freeSpaceBytes() {
        try {
            StatFs stat = new StatFs(mContext.getCacheDir().getAbsolutePath());
            return stat.getAvailableBytes();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private void setState(State state, String errorMessage) {
        mState = state;
        mErrorMessage = errorMessage;
        notifyChanged();
    }

    private void notifyChanged() {
        mMainHandler.post(new Runnable() {
            @Override
            public void run() {
                mListener.onStateChanged(Updater.this);
            }
        });
    }

    private void notifyProgress(final int percent, final long downloadedBytes, final long totalBytes) {
        mMainHandler.post(new Runnable() {
            @Override
            public void run() {
                mListener.onProgress(Updater.this, percent, downloadedBytes, totalBytes);
            }
        });
    }

    static String messageOf(Exception e) {
        String message = e.getMessage();
        if (message == null || message.length() == 0) {
            message = e.getClass().getSimpleName();
        }
        return message;
    }

    public UpdateTarget getTarget() {
        return mTarget;
    }

    public State getState() {
        return mState;
    }

    public UpdateManifest getManifest() {
        return mManifest;
    }

    public File getDownloadedFile() {
        return mDownloadedFile;
    }

    public String getErrorMessage() {
        return mErrorMessage;
    }

    public boolean isInstalledPresent() {
        return mInstalledPresent;
    }

    public int getInstalledVersionCode() {
        return mInstalledVersionCode;
    }

    public String getInstalledVersionName() {
        return mInstalledVersionName;
    }

    public boolean isShowInstallHint() {
        return mShowInstallHint;
    }
}
