package com.patrickbuhagiar24.apup;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * Single-screen updater for the Amlogic p291.
 *
 * <p>Two cards, one per update target (SmartTube from the youtv nightly
 * release, and Apup itself). On launch the SmartTube card checks for an
 * update automatically — the same idea as the delayed check SmartTube
 * used to run after start, except that checking is now this app's one job.
 */
public class MainActivity extends Activity {

    private ExecutorService mExecutor;
    private Updater mSmartTubeUpdater;
    private Updater mApupUpdater;
    private boolean mSupported;

    private TextView mGateText;
    private LinearLayout mProgressLayout;
    private ProgressBar mProgressBar;
    private TextView mProgressText;
    private Button mOpenSmartTubeButton;

    private CardViews mSmartTubeCard;
    private CardViews mApupCard;

    private static final class CardViews {
        final TextView installed;
        final TextView latest;
        final TextView state;
        final Button checkButton;
        final Button primaryButton;
        final String downloadName;

        CardViews(TextView installed, TextView latest, TextView state,
                  Button checkButton, Button primaryButton, String downloadName) {
            this.installed = installed;
            this.latest = latest;
            this.state = state;
            this.checkButton = checkButton;
            this.primaryButton = primaryButton;
            this.downloadName = downloadName;
        }
    }

    private final Updater.Listener mListener = new Updater.Listener() {
        @Override
        public void onStateChanged(Updater source) {
            refreshCard(source);
            refreshProgressVisibility();
            refreshOpenSmartTubeButton();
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
        mOpenSmartTubeButton = findViewById(R.id.openSmartTubeButton);

        mSmartTubeCard = new CardViews(
                findViewById(R.id.installedSmartTube),
                findViewById(R.id.latestSmartTube),
                findViewById(R.id.stateSmartTube),
                findViewById(R.id.checkSmartTubeButton),
                findViewById(R.id.primarySmartTubeButton),
                getString(R.string.smarttube_title));
        mApupCard = new CardViews(
                findViewById(R.id.installedApup),
                findViewById(R.id.latestApup),
                findViewById(R.id.stateApup),
                findViewById(R.id.checkApupButton),
                findViewById(R.id.primaryApupButton),
                getString(R.string.apup_name));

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
        mApupUpdater = new Updater(UpdateTarget.APUP, this, mExecutor, mainHandler, mListener);

        mSmartTubeCard.checkButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mSmartTubeUpdater.check();
            }
        });
        mApupCard.checkButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mApupUpdater.check();
            }
        });
        mSmartTubeCard.primaryButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onPrimaryClicked(mSmartTubeUpdater);
            }
        });
        mApupCard.primaryButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onPrimaryClicked(mApupUpdater);
            }
        });
        mOpenSmartTubeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSmartTube();
            }
        });

        refreshAllCards();

        if (mSupported) {
            mSmartTubeCard.checkButton.requestFocus();
            // Auto-check the main target once, like SmartTube used to do
            // a few seconds after launch. Apup itself is checked manually.
            mSmartTubeUpdater.check();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Coming back from the installer or from Settings: the installed
        // versions may have changed while this screen was not visible.
        if (mSmartTubeUpdater != null) {
            mSmartTubeUpdater.refreshInstalledVersion();
            mApupUpdater.refreshInstalledVersion();
            refreshAllCards();
        }
    }

    @Override
    protected void onDestroy() {
        if (mSmartTubeUpdater != null) {
            mSmartTubeUpdater.cancel();
            mApupUpdater.cancel();
        }
        if (mExecutor != null) {
            mExecutor.shutdownNow();
        }
        super.onDestroy();
    }

    private void onPrimaryClicked(Updater updater) {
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
        refreshCard(mApupUpdater);
        refreshProgressVisibility();
        refreshOpenSmartTubeButton();
    }

    private void refreshCard(Updater updater) {
        CardViews card = updater == mSmartTubeUpdater ? mSmartTubeCard : mApupCard;

        if (updater.isInstalledPresent()) {
            card.installed.setText(getString(
                    R.string.installed_version,
                    versionNameOrUnknown(updater.getInstalledVersionName()),
                    updater.getInstalledVersionCode()));
        } else {
            card.installed.setText(R.string.not_installed);
        }

        UpdateManifest manifest = updater.getManifest();
        if (manifest != null) {
            card.latest.setText(getString(
                    R.string.latest_version, manifest.getVersionName(), manifest.getVersionCode()));
        } else {
            card.latest.setText(R.string.latest_not_checked);
        }

        card.state.setText(stateText(updater));

        boolean busy = updater.isBusy();
        card.checkButton.setEnabled(mSupported && !busy);
        card.checkButton.setText(manifest != null ? R.string.check_again : R.string.check_for_updates);

        if (busy) {
            card.primaryButton.setEnabled(false);
            card.primaryButton.setText(R.string.please_wait);
        } else if (updater.getState() == Updater.State.READY_TO_INSTALL) {
            card.primaryButton.setEnabled(mSupported);
            card.primaryButton.setText(R.string.install_update);
        } else if (updater.getState() == Updater.State.UPDATE_AVAILABLE) {
            card.primaryButton.setEnabled(mSupported);
            if (updater.isInstalledPresent()) {
                card.primaryButton.setText(R.string.download_update);
            } else {
                card.primaryButton.setText(getString(R.string.download_app, card.downloadName));
            }
        } else {
            card.primaryButton.setEnabled(false);
            card.primaryButton.setText(R.string.download_update);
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

    private void refreshProgressVisibility() {
        boolean downloading = mSmartTubeUpdater.getState() == Updater.State.DOWNLOADING
                || mApupUpdater.getState() == Updater.State.DOWNLOADING;
        if (!downloading) {
            mProgressLayout.setVisibility(View.GONE);
        }
    }

    private void refreshOpenSmartTubeButton() {
        mOpenSmartTubeButton.setEnabled(mSmartTubeUpdater.isInstalledPresent());
    }

    private void openSmartTube() {
        String packageName = UpdateTarget.SMART_TUBE.getApplicationId();
        PackageManager packageManager = getPackageManager();

        // SmartTube is a TV app: it launches through the leanback category.
        Intent leanback = new Intent(Intent.ACTION_MAIN);
        leanback.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        leanback.setPackage(packageName);
        if (leanback.resolveActivity(packageManager) != null) {
            startActivity(leanback);
            return;
        }

        Intent launch = packageManager.getLaunchIntentForPackage(packageName);
        if (launch != null) {
            startActivity(launch);
            return;
        }

        Toast.makeText(this, R.string.smarttube_open_failed, Toast.LENGTH_LONG).show();
    }

    private String displayName(Updater updater) {
        return updater == mSmartTubeUpdater
                ? getString(R.string.smarttube_title)
                : getString(R.string.apup_name);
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
