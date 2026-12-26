package com.patrickbuhagiar24.apup;

import org.json.JSONException;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.function.BooleanSupplier;

/**
 * Plain-HTTP downloads with the JDK only (no extra libraries).
 *
 * <p>GitHub release download URLs redirect to a CDN; HttpURLConnection
 * follows those redirects for GET requests, which is what we need.
 * The p291 is a low-memory box (1 GB RAM), so everything streams to disk
 * in small chunks and progress is only reported when the percent changes.
 */
final class UpdateClient {

    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 30_000;
    private static final int BUFFER_BYTES = 8192;
    private static final String USER_AGENT = "Apup/1.0 (Amlogic p291 updater)";

    interface ProgressListener {
        void onProgress(int percent, long downloadedBytes, long totalBytes);
    }

    private UpdateClient() {
    }

    static UpdateManifest fetchManifest(String manifestUrl) throws IOException, JSONException {
        String body = readString(manifestUrl);
        return UpdateManifest.parse(body);
    }

    /**
     * Downloads {@code url} to {@code destination} through a temporary file,
     * so a cancelled or failed download never leaves a half-written APK
     * where the verified file is expected.
     *
     * @param expectedSizeBytes manifest size, or 0 when unknown
     * @param cancelled         checked between chunks; aborts the download
     * @return the destination file
     */
    static File download(String url, File destination, long expectedSizeBytes,
                         ProgressListener listener, BooleanSupplier cancelled) throws IOException {
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        File temp = new File(parent, destination.getName() + ".tmp");

        HttpURLConnection connection = open(url);
        InputStream input = null;
        OutputStream output = null;
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + status + " while downloading " + url);
            }

            long total = expectedSizeBytes > 0 ? expectedSizeBytes : connection.getContentLengthLong();
            input = connection.getInputStream();
            output = new FileOutputStream(temp);

            byte[] buffer = new byte[BUFFER_BYTES];
            long downloaded = 0;
            int lastPercent = -1;
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (cancelled != null && cancelled.getAsBoolean()) {
                    throw new IOException("Download cancelled.");
                }
                output.write(buffer, 0, read);
                downloaded += read;

                if (listener != null && total > 0) {
                    int percent = (int) Math.min(100, downloaded * 100 / total);
                    if (percent != lastPercent) {
                        lastPercent = percent;
                        listener.onProgress(percent, downloaded, total);
                    }
                }
            }
            output.flush();

            if (temp.length() == 0) {
                throw new IOException("Downloaded file is empty.");
            }
            if (expectedSizeBytes > 0 && temp.length() != expectedSizeBytes) {
                throw new IOException("Downloaded file size does not match the update manifest.");
            }
            if (!temp.renameTo(destination)) {
                throw new IOException("Could not save the downloaded file.");
            }
            return destination;
        } finally {
            closeQuietly(output);
            closeQuietly(input);
            connection.disconnect();
            if (temp.exists()) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
        }
    }

    private static String readString(String url) throws IOException {
        HttpURLConnection connection = open(url);
        InputStream input = null;
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + status + " while reading " + url);
            }
            input = connection.getInputStream();
            return readAll(input);
        } finally {
            closeQuietly(input);
            connection.disconnect();
        }
    }

    private static String readAll(InputStream input) throws IOException {
        byte[] buffer = new byte[BUFFER_BYTES];
        StringBuilder builder = new StringBuilder();
        int read;
        // update.json is a few hundred bytes; readAll is only used for that.
        while ((read = input.read(buffer)) != -1) {
            builder.append(new String(buffer, 0, read, Charset.forName("UTF-8")));
        }
        return builder.toString();
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("GET");
        connection.setInstanceFollowRedirects(true);
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setRequestProperty("User-Agent", USER_AGENT);
        connection.setRequestProperty("Accept", "*/*");
        return connection;
    }

    private static void closeQuietly(InputStream input) {
        if (input != null) {
            try {
                input.close();
            } catch (IOException ignored) {
                // Closing a download stream during cleanup: nothing to report.
            }
        }
    }

    private static void closeQuietly(OutputStream output) {
        if (output != null) {
            try {
                output.close();
            } catch (IOException ignored) {
                // Closing a download stream during cleanup: nothing to report.
            }
        }
    }
}
