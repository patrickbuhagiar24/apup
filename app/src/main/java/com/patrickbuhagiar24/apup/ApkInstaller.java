package com.patrickbuhagiar24.apup;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.content.FileProvider;

import java.io.File;

/**
 * Hands a verified APK to the system installer, following the same pattern
 * the original SmartTube updater used: expose the file with a FileProvider
 * ({@code <applicationId>.update_provider}) and fire an ACTION_VIEW intent
 * for {@code application/vnd.android.package-archive}.
 *
 * <p>Android 8+ requires the user to allow "install unknown apps" for the
 * calling app first, so {@link #canRequestInstalls} and
 * {@link #openInstallPermissionSettings} handle that prompt.
 */
final class ApkInstaller {

    private ApkInstaller() {
    }

    static boolean canRequestInstalls(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return true;
        }
        return context.getPackageManager().canRequestPackageInstalls();
    }

    /** Opens Settings > Install unknown apps for this app (API 26+). */
    static void openInstallPermissionSettings(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        Intent intent = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
        intent.setData(Uri.fromParts("package", activity.getPackageName(), null));
        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            // Very old or stripped Settings app: fall back to the app info page.
            Intent fallback = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            fallback.setData(Uri.fromParts("package", activity.getPackageName(), null));
            activity.startActivity(fallback);
        }
    }

    static void install(Context context, File apk) {
        Uri uri = FileProvider.getUriForFile(
                context, BuildConfig.APPLICATION_ID + ".update_provider", apk);

        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        // Without the grant flag the installer cannot read the content URI.
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);

        try {
            context.startActivity(intent);
        } catch (RuntimeException e) {
            // ActivityNotFoundException included: it extends RuntimeException.
            throw new IllegalStateException("No app installer was found on this device.", e);
        }
    }

    static boolean isPackageInstalled(Context context, String packageName) {
        try {
            context.getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
