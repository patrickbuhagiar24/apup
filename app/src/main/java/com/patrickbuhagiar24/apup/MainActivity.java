package com.patrickbuhagiar24.apup;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * Single-screen updater for the Amlogic p291.
 *
 * <p>One card per update target (Youtv from the youtv nightly
 * release, Moko from the moko nightly release, and Apup itself). On
 * launch every card checks for an update automatically — the same idea
 * as the delayed check Youtv used to run after start, except that
 * checking is now this app's one job. The checks queue on one executor,
 * so they never hit the network at the same time.
 */
public class MainActivity extends Activity {

    private ExecutorService mExecutor;
    private Updater mSmartTubeUpdater;
    private Updater mMokoUpdater;
    private Updater mApupUpdater;
    private boolean mSupported;

    private TextView mGateText;
    private LinearLayout mProgressLayout;
    private ProgressBar mProgressBar;
    private TextView mProgressText;
    private Button mCheckAllButton;

    private CardViews mSmartTubeCard;
    private CardViews mMokoCard;
    private CardViews mApupCard;

    private static final class CardViews {
        final TextView installed;
        final TextView latest;
        final TextView state;
        final Button actionButton;

        CardViews(TextView installed, TextView latest, TextView state, Button actionButton) {
            this.installed = installed;
            this.latest = latest;
            this.state = state;
            this.actionButton = actionButton;
        }
    }

    private final Updater.Listener mListener = new Updater.Listener() {
        @Override
        public void onStateChanged(Updater source) {
            refreshCard(source);
            refreshProgressVisibility();
            refreshCheckAllButton();
            // Download finished and verified: install right away instead of
            // waiting for a second press on the INSTALL button.
            if (mSupported && !MainActivity.this.isFinishing()
                    && !MainActivity.this.isDestroyed()) {
                source.tryAutoInstall(MainActivity.this);
            }
        }

        @Override
        public void onProgress(Updater source, int percent, long downloadedBytes, long totalBytes) {
            mProgressLayout.setVisibility(View.VISIBLE);
            mProgressBar.setProgress(percent);
            mProgressText.setText(getString(
                    R.string.download_progress,
                    displayName(source),
                    formatBytes(downloadedBytes),
                    formatBytes(totalBytes),
                    percent));
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        mExecutor = Executors.newSingleThreadExecutor();
        Handler mainHandler = new Handler(Looper.getMainLooper());

        TextView deviceText = findViewById(R.id.deviceText);
        mGateText = findViewById(R.id.gateText);
        mProgressLayout = findViewById(R.id.progressLayout);
        mProgressBar = findViewById(R.id.progressBar);
        mProgressText = findViewById(R.id.progressText);
        mCheckAllButton = findViewById(R.id.checkAllButton);

        mSmartTubeCard = new CardViews(
                findViewById(R.id.installedSmartTube),
                findViewById(R.id.latestSmartTube),
                findViewById(R.id.stateSmartTube),
                findViewById(R.id.actionSmartTubeButton));
        mMokoCard = new CardViews(
                findViewById(R.id.installedMoko),
                findViewById(R.id.latestMoko),
                findViewById(R.id.stateMoko),
                findViewById(R.id.actionMokoButton));
        mApupCard = new CardViews(
                findViewById(R.id.installedApup),
                findViewById(R.id.latestApup),
                findViewById(R.id.stateApup),
                findViewById(R.id.actionApupButton));

        deviceText.setText(getString(
                R.string.device_line,
                safe(Build.MODEL),
                safe(Build.VERSION.RELEASE),
                Build.VERSION.SDK_INT,
                primaryAbi()));

        DeviceGate.Result gate = DeviceGate.check(
                Build.MODEL, Build.DEVICE, Build.BOARD, Build.SUPPORTED_ABIS);
        mSupported = gate.isSupported();
        if (mSupported) {
            mGateText.setText(R.string.subtitle_supported);
        } else {
            mGateText.setText(gate.getReason() == DeviceGate.Reason.WRONG_ABI
                    ? R.string.unsupported_abi
                    : R.string.unsupported_device);
        }

        mSmartTubeUpdater = new Updater(UpdateTarget.SMART_TUBE, this, mExecutor, mainHandler, mListener);
        mMokoUpdater = new Updater(UpdateTarget.MOKO, this, mExecutor, mainHandler, mListener);
        mApupUpdater = new Updater(UpdateTarget.APUP, this, mExecutor, mainHandler, mListener);

        mCheckAllButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkAllUpdates();
            }
        });
        mSmartTubeCard.actionButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onActionClicked(mSmartTubeUpdater);
            }
        });
        mMokoCard.actionButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onActionClicked(mMokoUpdater);
            }
        });
        mApupCard.actionButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onActionClicked(mApupUpdater);
            }
        });

        refreshAllCards();

        if (mSupported) {
            mCheckAllButton.requestFocus();
            // Auto-check every target once on launch. The checks queue on
            // the single executor, so only one manifest is fetched at a time.
            mSmartTubeUpdater.check();
            mMokoUpdater.check();
            mApupUpdater.check();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Coming back from the installer or from Settings: the installed
        // versions may have changed while this screen was not visible.
        if (mSmartTubeUpdater != null) {
            mSmartTubeUpdater.refreshInstalledVersion();
            mMokoUpdater.refreshInstalledVersion();
            mApupUpdater.refreshInstalledVersion();
            refreshAllCards();
        }
    }

    @Override
    protected void onDestroy() {
        if (mSmartTubeUpdater != null) {
            mSmartTubeUpdater.cancel();
            mMokoUpdater.cancel();
            mApupUpdater.cancel();
        }
        if (mExecutor != null) {
            mExecutor.shutdownNow();
        }
        super.onDestroy();
    }

    private void checkAllUpdates() {
        if (!mSupported) {
            return;
        }
        mSmartTubeUpdater.check();
        mMokoUpdater.check();
        mApupUpdater.check();
    }

    private void onActionClicked(Updater updater) {
        if (!mSupported || updater.isBusy()) {
            return;
        }
        if (updater.getState() == Updater.State.READY_TO_INSTALL) {
            updater.install(this);
        } else if (updater.getState() == Updater.State.UPDATE_AVAILABLE) {
            updater.download();
        }
    }

    private void refreshAllCards() {
        refreshCard(mSmartTubeUpdater);
        refreshCard(mMokoUpdater);
        refreshCard(mApupUpdater);
        refreshProgressVisibility();
        refreshCheckAllButton();
    }

    private void refreshCard(Updater updater) {
        CardViews card;
        if (updater == mSmartTubeUpdater) {
            card = mSmartTubeCard;
        } else if (updater == mMokoUpdater) {
            card = mMokoCard;
        } else {
            card = mApupCard;
        }

        if (updater.isInstalledPresent()) {
            card.installed.setText(getString(
                    R.string.installed_version,
                    versionNameOrUnknown(updater.getInstalledVersionName()),
                    updater.getInstalledVersionCode()));
        } else {
            card.installed.setText(R.string.not_installed);
        }

        UpdateManifest manifest = updater.getManifest();
        if (manifest != null && manifest.getVersionName().length() > 0) {
            card.latest.setText(getString(
                    R.string.latest_version, manifest.getVersionName(), manifest.getVersionCode()));
        } else if (manifest != null) {
            // Current 2-field manifests carry no versionName: show the code.
            card.latest.setText(getString(
                    R.string.latest_version_code, manifest.getVersionCode()));
        } else {
            card.latest.setText(R.string.latest_not_checked);
        }

        card.state.setText(stateText(updater));

        boolean busy = updater.isBusy();
        boolean hasNewer = manifest != null
                && (!updater.isInstalledPresent()
                || manifest.isNewerThan(updater.getInstalledVersionCode()));

        // One action button per card, at the top right: UPDATE while a newer
        // build is waiting to be downloaded, INSTALL to install a fresh app
        // or a downloaded update. Disabled while busy, when the installed
        // app is already up to date, and on error (retry with the global
        // Check for updates button at the top).
        if (updater.getState() == Updater.State.READY_TO_INSTALL) {
            card.actionButton.setEnabled(mSupported);
            card.actionButton.setText(R.string.install);
        } else if (updater.getState() == Updater.State.UPDATE_AVAILABLE) {
            card.actionButton.setEnabled(mSupported);
            card.actionButton.setText(updater.isInstalledPresent() ? R.string.update : R.string.install);
        } else if (busy) {
            card.actionButton.setEnabled(false);
            card.actionButton.setText(hasNewer && updater.isInstalledPresent() ? R.string.update : R.string.install);
        } else {
            card.actionButton.setEnabled(false);
            card.actionButton.setText(hasNewer && updater.isInstalledPresent() ? R.string.update : R.string.install);
        }
    }

    private String stateText(Updater updater) {
        switch (updater.getState()) {
            case CHECKING:
                return getString(R.string.state_checking);
            case UP_TO_DATE:
                return getString(R.string.state_up_to_date);
            case UPDATE_AVAILABLE:
                if (!updater.isInstalledPresent()) {
                    return getString(R.string.state_not_installed_available);
                }
                return getString(R.string.state_update_available);
            case DOWNLOADING:
                return getString(R.string.state_downloading);
            case READY_TO_INSTALL:
                String text = getString(R.string.state_ready_to_install);
                if (updater.isShowInstallHint()) {
                    text += "\n" + getString(R.string.install_hint);
                }
                return text;
            case ERROR:
                String message = updater.getErrorMessage();
                return getString(R.string.state_error, message != null ? message : getString(R.string.unknown_version));
            default:
                return getString(R.string.state_unknown);
        }
    }

    private void refreshCheckAllButton() {
        boolean busy = mSmartTubeUpdater.isBusy()
                || mMokoUpdater.isBusy()
                || mApupUpdater.isBusy();
        mCheckAllButton.setEnabled(mSupported && !busy);
    }

    private void refreshProgressVisibility() {
        boolean downloading = mSmartTubeUpdater.getState() == Updater.State.DOWNLOADING
                || mMokoUpdater.getState() == Updater.State.DOWNLOADING
                || mApupUpdater.getState() == Updater.State.DOWNLOADING;
        if (!downloading) {
            mProgressLayout.setVisibility(View.GONE);
        }
    }

    private String displayName(Updater updater) {
        if (updater == mSmartTubeUpdater) {
            return getString(R.string.youtv_title);
        }
        if (updater == mMokoUpdater) {
            return getString(R.string.moko_title);
        }
        return getString(R.string.apup_name);
    }

    private String versionNameOrUnknown(String versionName) {
        return versionName != null && versionName.length() > 0
                ? versionName
                : getString(R.string.unknown_version);
    }

    private static String safe(String value) {
        return value != null ? value : "";
    }

    private static String primaryAbi() {
        String[] abis = Build.SUPPORTED_ABIS;
        return abis != null && abis.length > 0 ? abis[0] : "";
    }

    static String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double value = bytes;
        String[] units = {"KB", "MB", "GB"};
        int unit = -1;
        while (value >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
        }
        return String.format(Locale.US, "%.1f %s", value, units[unit]);
    }
}
