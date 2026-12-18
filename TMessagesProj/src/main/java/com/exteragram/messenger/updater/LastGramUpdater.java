package com.exteragram.messenger.updater;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.NotificationChannelCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.FileProvider;

import com.exteragram.messenger.icons.IconManager;
import com.exteragram.messenger.utils.AppUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.LaunchActivity;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Enumeration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Account-independent, foreground-only LastGram release updater. */
public final class LastGramUpdater {
    private static final long DAY = 24L * 60 * 60 * 1000;
    private static final long HOUR = 60L * 60 * 1000;
    private static final String PREFS = "lastgram_updates";
    private static final String CHANNEL_ID = "lastgram_updates";
    private static final int NOTIFICATION_ID = 8732834;

    private static final AtomicBoolean busy = new AtomicBoolean();
    private static final AtomicBoolean downloading = new AtomicBoolean();
    private static final AtomicBoolean downloadCancelled = new AtomicBoolean();
    private static final AtomicBoolean cleanedOnce = new AtomicBoolean();

    private static boolean offerShowing;
    private static volatile int downloadProgress;
    private static volatile Release activeRelease;
    private static volatile WeakReference<Activity> activeActivity = new WeakReference<>(null);
    private static volatile ProgressUi activeProgressUi;

    private LastGramUpdater() {}

    private static final class ProgressUi {
        final AlertDialog dialog;
        final ProgressBar bar;
        final TextView percent;
        ProgressUi(AlertDialog dialog, ProgressBar bar, TextView percent) {
            this.dialog = dialog; this.bar = bar; this.percent = percent;
        }
    }

    private static String s(int id) { return LocaleController.getString(id); }

    private static boolean active(Activity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed()
                && LaunchActivity.isResumed && !SharedConfig.isWaitingForPasscodeEnter;
    }

    private static void toast(Activity activity, int text) {
        if (active(activity)) Toast.makeText(activity, s(text), Toast.LENGTH_SHORT).show();
    }

    private static File updatesDir(Context app) {
        return new File(app.getCacheDir(), "lastgram_updates");
    }

    private static File cachedApk(Context app, Release release) {
        return new File(updatesDir(app), release.name);
    }

    public static void check(Activity activity, boolean manual) {
        if (!active(activity) || BuildVars.DEBUG_VERSION || BuildVars.PM_BUILD) return;
        activeActivity = new WeakReference<>(activity);
        Context app = activity.getApplicationContext();

        if (downloading.get()) {
            if (manual && activeRelease != null) showProgressDialog(activity, activeRelease);
            return;
        }
        if (offerShowing) return;

        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        long next = prefs.getLong("next_check", 0);
        if (!manual && next > now && next - now <= DAY) {
            if (cleanedOnce.compareAndSet(false, true)) {
                new Thread(() -> cleanupStaleApks(app), "LastGramUpdateCleanup").start();
            }
            return;
        }
        if (!busy.compareAndSet(false, true)) {
            if (manual) toast(activity, R.string.LastGramUpdateChecking);
            return;
        }
        if (manual) toast(activity, R.string.LastGramUpdateChecking);
        new Thread(() -> {
            cleanupStaleApks(app);
            Release found = null;
            boolean alreadyDownloaded = false;
            boolean success = false;
            try {
                PackageInfo installed = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
                String arch = ReleaseUpdatePolicy.architecture(Process.is64Bit(), Build.SUPPORTED_ABIS);
                if (arch == null) throw new IOException("Unsupported architecture");
                found = fetch(installed.versionName, arch);
                if (found != null) {
                    File apk = cachedApk(app, found);
                    if (apk.isFile()) {
                        try {
                            verify(app, apk, found, new AtomicBoolean());
                            alreadyDownloaded = true;
                        } catch (Exception ignored) {
                            apk.delete();
                        }
                    }
                }
                success = true;
            } catch (Exception ignored) {
                // No credentials or account identifiers are sent or logged.
            }
            final Release release = found;
            final boolean ready = alreadyDownloaded;
            final boolean ok = success;
            AndroidUtilities.runOnUIThread(() -> {
                busy.set(false);
                Activity current = activeActivity.get();
                if (!active(current)) current = activity;
                // If the app left the foreground, don't show a dialog over the lock screen.
                boolean canShow = active(current);
                long delay = ok && (release == null || canShow) ? DAY : HOUR;
                prefs.edit().putLong("next_check", System.currentTimeMillis() + delay).apply();
                if (!canShow || downloading.get()) return;
                if (release != null) offer(current, release, ready);
                else if (manual) toast(current, ok ? R.string.LastGramUpdateCurrent : R.string.LastGramUpdateCheckFailed);
            });
        }, "LastGramReleaseCheck").start();
    }

    private static void cleanupStaleApks(Context app) {
        if (downloading.get()) return;
        File dir = updatesDir(app);
        if (!dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null || files.length == 0) return;
        try {
            PackageManager pm = app.getPackageManager();
            PackageInfo installed = pm.getPackageInfo(app.getPackageName(), 0);
            long installedCode = code(installed);
            for (File f : files) {
                if (!f.isFile()) continue;
                String name = f.getName();
                if (name.endsWith(".part.apk") || !name.endsWith(".apk")) {
                    f.delete();
                    continue;
                }
                PackageInfo candidate = pm.getPackageArchiveInfo(f.getAbsolutePath(), 0);
                if (candidate == null || !app.getPackageName().equals(candidate.packageName)
                        || !ReleaseUpdatePolicy.newer(candidate.versionName, installed.versionName)
                        || code(candidate) <= installedCode) {
                    f.delete();
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static final class Release {
        final String version, arch, name, digest, url;
        final long size;
        Release(String version, String arch, String name, String digest, String url, long size) {
            this.version = version; this.arch = arch; this.name = name; this.digest = digest;
            this.url = url; this.size = size;
        }
    }

    private static HttpURLConnection connect(String address, boolean metadata) throws IOException {
        URL url = new URL(address);
        for (int redirects = 0; redirects <= 5; redirects++) {
            if (!ReleaseUpdatePolicy.allowedUrl(url, metadata)) throw new IOException("Unexpected update URL");
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent", "LastGram-Updater");
            c.setRequestProperty("Accept", metadata ? "application/vnd.github+json" : "application/octet-stream");
            c.setRequestProperty("Accept-Encoding", "identity");
            try {
                int status = c.getResponseCode();
                if (status == 200) return c;
                if (!metadata && (status == 301 || status == 302 || status == 303 || status == 307 || status == 308)) {
                    String target = c.getHeaderField("Location");
                    if (target == null) throw new IOException("Missing redirect");
                    url = new URL(url, target);
                } else {
                    throw new IOException("Update server response");
                }
            } catch (IOException | RuntimeException e) {
                c.disconnect();
                throw e;
            }
            c.disconnect();
        }
        throw new IOException("Too many redirects");
    }

    private static Release fetch(String installed, String arch) throws Exception {
        HttpURLConnection c = connect(ReleaseUpdatePolicy.API, true);
        JSONObject json;
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int count;
            while ((count = in.read(buf)) != -1) {
                if (out.size() + count > ReleaseUpdatePolicy.MAX_METADATA_BYTES) throw new IOException("Large release metadata");
                out.write(buf, 0, count);
            }
            json = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } finally {
            c.disconnect();
        }
        if (json.optBoolean("draft", true) || json.optBoolean("prerelease", true)) throw new IOException("Not stable");
        String tag = json.getString("tag_name"), version = ReleaseUpdatePolicy.version(tag);
        if (version == null) throw new IOException("Invalid release version");
        if (!ReleaseUpdatePolicy.newer(version, installed)) return null;
        String name = ReleaseUpdatePolicy.filename(version, arch);
        JSONArray assets = json.getJSONArray("assets");
        Release match = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (!name.equals(asset.optString("name"))) continue;
            if (match != null) throw new IOException("Duplicate release asset");
            long size = asset.optLong("size", -1);
            String digest = asset.optString("digest", ""), url = asset.optString("browser_download_url");
            if (!"uploaded".equals(asset.optString("state")) || !ReleaseUpdatePolicy.validSize(size)
                    || !ReleaseUpdatePolicy.validDigest(digest)
                    || !ReleaseUpdatePolicy.downloadUrl(tag, name).equals(url)) throw new IOException("Invalid asset");
            match = new Release(version, arch, name, digest.substring(7), url, size);
        }
        if (match == null) throw new IOException("Missing release asset");
        return match;
    }

    private static void offer(Activity activity, Release release, boolean alreadyDownloaded) {
        if (!active(activity)) return;
        offerShowing = true;
        if (alreadyDownloaded) {
            File apk = cachedApk(activity.getApplicationContext(), release);
            new AlertDialog.Builder(activity)
                    .setOnDismissListener(d -> offerShowing = false)
                    .setTitle(s(R.string.LastGramUpdateReady))
                    .setMessage(LocaleController.formatString(R.string.LastGramUpdateInstallDetails, release.version))
                    .setNegativeButton(s(R.string.LastGramUpdateLater), null)
                    .setPositiveButton(s(R.string.LastGramUpdateInstall), (d, w) -> install(activity, apk, release))
                    .show();
            return;
        }
        String description = LocaleController.formatString(R.string.LastGramUpdateDetails, release.version,
                AndroidUtilities.formatFileSize(release.size));
        new AlertDialog.Builder(activity)
                .setOnDismissListener(d -> offerShowing = false)
                .setTitle(s(R.string.LastGramUpdateAvailable))
                .setMessage(description)
                .setNegativeButton(s(R.string.LastGramUpdateLater), null)
                .setPositiveButton(s(R.string.LastGramUpdateDownload), (dialog, which) -> download(activity, release))
                .show();
    }

    private static void showProgressDialog(Activity activity, Release release) {
        if (!active(activity)) return;
        if (activeProgressUi != null) {
            try { activeProgressUi.dialog.dismiss(); } catch (Exception ignored) {}
            activeProgressUi = null;
        }
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = AndroidUtilities.dp(24);
        content.setPadding(padding, AndroidUtilities.dp(12), padding, AndroidUtilities.dp(12));
        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        int current = downloadProgress;
        bar.setProgress(current);
        TextView percent = new TextView(activity);
        percent.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        percent.setText(current + "%");
        content.addView(bar, new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(20)));
        content.addView(percent, new LinearLayout.LayoutParams(-1, -2));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(s(R.string.LastGramUpdateDownloading))
                .setView(content)
                .setPositiveButton(s(R.string.Close), null)
                .setNegativeButton(s(R.string.Cancel), (d, w) -> downloadCancelled.set(true))
                .create();
        ProgressUi ui = new ProgressUi(dialog, bar, percent);
        dialog.setOnDismissListener(d -> {
            if (activeProgressUi == ui) activeProgressUi = null;
        });
        activeProgressUi = ui;
        dialog.show();
    }

    private static void ensureNotificationChannel(Context app) {
        NotificationManagerCompat manager = NotificationManagerCompat.from(app);
        NotificationChannelCompat channel = new NotificationChannelCompat.Builder(
                CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(s(R.string.LastGramUpdateDownloading))
                .setLightsEnabled(false)
                .setVibrationEnabled(false)
                .setSound(null, null)
                .build();
        manager.createNotificationChannel(channel);
    }

    private static void notifyProgress(Context app, Release release, int progress) {
        try {
            ensureNotificationChannel(app);
            NotificationCompat.Builder builder = new NotificationCompat.Builder(app, CHANNEL_ID)
                    .setSmallIcon(IconManager.getNotificationIcon())
                    .setColor(AppUtils.getNotificationColor())
                    .setOnlyAlertOnce(true)
                    .setOngoing(true)
                    .setSilent(true)
                    .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                    .setContentTitle(s(R.string.LastGramUpdateDownloading))
                    .setContentText(LocaleController.formatString(R.string.LastGramUpdateDetails, release.version, progress + "%"))
                    .setProgress(100, progress, false);
            NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, builder.build());
        } catch (SecurityException | RuntimeException ignored) {
        }
    }

    private static void notifyReady(Context app, Release release) {
        try {
            ensureNotificationChannel(app);
            Intent intent = new Intent(app, LaunchActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pendingIntent = PendingIntent.getActivity(app, 0, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            NotificationCompat.Builder builder = new NotificationCompat.Builder(app, CHANNEL_ID)
                    .setSmallIcon(IconManager.getNotificationIcon())
                    .setColor(AppUtils.getNotificationColor())
                    .setAutoCancel(true)
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                    .setContentTitle(s(R.string.LastGramUpdateReady))
                    .setContentText(LocaleController.formatString(R.string.LastGramUpdateInstallDetails, release.version))
                    .setContentIntent(pendingIntent);
            NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, builder.build());
        } catch (SecurityException | RuntimeException ignored) {
        }
    }

    private static void cancelNotification(Context app) {
        try {
            NotificationManagerCompat.from(app).cancel(NOTIFICATION_ID);
        } catch (SecurityException | RuntimeException ignored) {
        }
    }

    private static void download(Activity activity, Release release) {
        if (!active(activity)) return;
        activeActivity = new WeakReference<>(activity);
        if (!downloading.compareAndSet(false, true)) {
            if (activeRelease != null) showProgressDialog(activity, activeRelease);
            return;
        }
        downloadCancelled.set(false);
        downloadProgress = 0;
        activeRelease = release;
        Context app = activity.getApplicationContext();

        showProgressDialog(activity, release);
        notifyProgress(app, release, 0);

        new Thread(() -> {
            File dir = updatesDir(app);
            File apk = cachedApk(app, release);
            File part = new File(dir, release.name + ".part.apk");
            boolean verified = false;
            try {
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Update directory");
                File[] old = dir.listFiles();
                if (old != null) for (File f : old) if (!f.equals(apk) && f.isFile()) f.delete();
                if (apk.isFile()) {
                    try {
                        verify(app, apk, release, downloadCancelled);
                        verified = true;
                    } catch (Exception ignored) { apk.delete(); }
                }
                if (!verified && !downloadCancelled.get()) {
                    HttpURLConnection c = connect(release.url, false);
                    try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(part)) {
                        long length = c.getContentLengthLong();
                        if (length >= 0 && length != release.size) throw new IOException("Unexpected size");
                        byte[] buf = new byte[65536];
                        long bytes = 0;
                        int n, last = -1;
                        while ((n = in.read(buf)) != -1) {
                            if (downloadCancelled.get() || bytes + n > release.size) throw new IOException("Download stopped");
                            out.write(buf, 0, n);
                            bytes += n;
                            int value = (int) (bytes * 100 / release.size);
                            if (value != last) {
                                last = value;
                                downloadProgress = value;
                                notifyProgress(app, release, value);
                                AndroidUtilities.runOnUIThread(() -> {
                                    ProgressUi ui = activeProgressUi;
                                    if (ui != null && !downloadCancelled.get()) {
                                        ui.bar.setProgress(value);
                                        ui.percent.setText(value + "%");
                                    }
                                });
                            }
                        }
                        if (bytes != release.size || downloadCancelled.get()) throw new IOException("Incomplete download");
                    } finally { c.disconnect(); }
                    verify(app, part, release, downloadCancelled);
                    if (downloadCancelled.get() || !part.renameTo(apk)) throw new IOException("Cannot finalize APK");
                    verified = true;
                }
            } catch (Exception ignored) {
                verified = false;
            } finally {
                part.delete();
            }
            final boolean ok = verified;
            AndroidUtilities.runOnUIThread(() -> {
                boolean wasCancelled = downloadCancelled.get();
                downloading.set(false);
                activeRelease = null;
                ProgressUi ui = activeProgressUi;
                activeProgressUi = null;
                if (ui != null) {
                    try { ui.dialog.dismiss(); } catch (Exception ignored) {}
                }
                if (wasCancelled) {
                    cancelNotification(app);
                    return;
                }
                if (!ok) {
                    cancelNotification(app);
                    Activity current = activeActivity.get();
                    if (active(current)) toast(current, R.string.LastGramUpdateDownloadFailed);
                    return;
                }
                notifyReady(app, release);
                Activity current = activeActivity.get();
                if (!active(current)) return;
                new AlertDialog.Builder(current)
                        .setTitle(s(R.string.LastGramUpdateReady))
                        .setMessage(LocaleController.formatString(R.string.LastGramUpdateInstallDetails, release.version))
                        .setNegativeButton(s(R.string.LastGramUpdateLater), null)
                        .setPositiveButton(s(R.string.LastGramUpdateInstall), (d, w) -> install(current, apk, release))
                        .show();
            });
        }, "LastGramReleaseDownload").start();
    }

    private static long code(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    private static String hex(byte[] bytes) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] result = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            result[i * 2] = digits[(bytes[i] & 255) >>> 4];
            result[i * 2 + 1] = digits[bytes[i] & 15];
        }
        return new String(result);
    }

    private static boolean signedByLastGram(PackageInfo info) throws Exception {
        Signature[] signatures;
        if (Build.VERSION.SDK_INT >= 28) {
            if (info.signingInfo == null || info.signingInfo.hasMultipleSigners()) return false;
            signatures = info.signingInfo.getApkContentsSigners();
        } else {
            signatures = info.signatures;
        }
        return signatures != null && signatures.length == 1 && ReleaseUpdatePolicy.SIGNER.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray())));
    }

    private static void verify(Context app, File apk, Release release, AtomicBoolean cancelled) throws Exception {
        if (apk.length() != release.size) throw new IOException("Wrong size");
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (FileInputStream in = new FileInputStream(apk)) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) != -1) {
                if (cancelled.get()) throw new IOException("Cancelled");
                md.update(buffer, 0, n);
            }
        }
        if (!hex(md.digest()).equalsIgnoreCase(release.digest)) throw new IOException("Checksum mismatch");
        PackageManager pm = app.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo installed = pm.getPackageInfo(app.getPackageName(), flags);
        PackageInfo candidate = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
        if (candidate == null || !app.getPackageName().equals(candidate.packageName)
                || !release.version.equals(candidate.versionName)
                || !ReleaseUpdatePolicy.compatibleCode(code(candidate), code(installed), release.arch)
                || !ReleaseUpdatePolicy.newer(candidate.versionName, installed.versionName)
                || !signedByLastGram(installed) || !signedByLastGram(candidate)) throw new IOException("APK identity mismatch");
        String prefix = "lib/" + ReleaseUpdatePolicy.nativeAbi(release.arch) + "/";
        boolean hasNative = false;
        try (ZipFile zip = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (name.startsWith("lib/") && name.endsWith(".so")) {
                    if (!name.startsWith(prefix)) throw new IOException("Wrong native architecture");
                    hasNative = true;
                }
            }
        }
        if (!hasNative || cancelled.get()) throw new IOException("No compatible libraries");
    }

    private static void install(Activity activity, File apk, Release release) {
        if (!active(activity)) return;
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(activity)
                    .setTitle(s(R.string.LastGramUpdatePermissionTitle))
                    .setMessage(s(R.string.LastGramUpdatePermissionInfo))
                    .setNegativeButton(s(R.string.Cancel), null)
                    .setPositiveButton(s(R.string.LastGramUpdateSettings), (d, w) -> {
                        try { activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + activity.getPackageName()))); }
                        catch (Exception ignored) { toast(activity, R.string.LastGramUpdateInstallFailed); }
                    }).show();
            return;
        }
        if (!busy.compareAndSet(false, true)) return;
        Context app = activity.getApplicationContext();
        new Thread(() -> {
            boolean ok = false;
            try { verify(app, apk, release, new AtomicBoolean()); ok = true; } catch (Exception ignored) {}
            final boolean verified = ok;
            AndroidUtilities.runOnUIThread(() -> {
                busy.set(false);
                if (!active(activity)) return;
                if (!verified) { apk.delete(); toast(activity, R.string.LastGramUpdateDownloadFailed); return; }
                try {
                    Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".provider", apk);
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.setDataAndType(uri, "application/vnd.android.package-archive");
                    intent.setClipData(ClipData.newRawUri("LastGram update", uri));
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    activity.startActivity(intent);
                } catch (Exception ignored) { toast(activity, R.string.LastGramUpdateInstallFailed); }
            });
        }, "LastGramReleaseVerify").start();
    }
}
