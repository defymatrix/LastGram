package com.exteragram.messenger.updater;

import android.app.Activity;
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

import androidx.core.content.FileProvider;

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
    private static final AtomicBoolean busy = new AtomicBoolean();
    private static boolean offerShowing;
    private static final String PREFS = "lastgram_updates";

    private LastGramUpdater() {}

    private static String s(int id) { return LocaleController.getString(id); }

    private static boolean active(Activity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed()
                && LaunchActivity.isResumed && !SharedConfig.isWaitingForPasscodeEnter;
    }

    private static void toast(Activity activity, int text) {
        if (active(activity)) Toast.makeText(activity, s(text), Toast.LENGTH_SHORT).show();
    }

    public static void check(Activity activity, boolean manual) {
        if (!active(activity) || offerShowing || BuildVars.DEBUG_VERSION || BuildVars.PM_BUILD) return;
        Context app = activity.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        long next = prefs.getLong("next_check", 0);
        if (!manual && next > now && next - now <= DAY) return;
        if (!busy.compareAndSet(false, true)) {
            if (manual) toast(activity, R.string.LastGramUpdateChecking);
            return;
        }
        if (manual) toast(activity, R.string.LastGramUpdateChecking);
        new Thread(() -> {
            Release found = null;
            boolean success = false;
            try {
                PackageInfo installed = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
                String arch = ReleaseUpdatePolicy.architecture(Process.is64Bit(), Build.SUPPORTED_ABIS);
                if (arch == null) throw new IOException("Unsupported architecture");
                found = fetch(installed.versionName, arch);
                success = true;
            } catch (Exception ignored) {
                // No credentials or account identifiers are sent or logged.
            }
            final Release release = found;
            final boolean ok = success;
            AndroidUtilities.runOnUIThread(() -> {
                busy.set(false);
                // If the app left the foreground, don't show a dialog over the lock screen.
                boolean canShow = active(activity);
                long delay = ok && (release == null || canShow) ? DAY : HOUR;
                prefs.edit().putLong("next_check", System.currentTimeMillis() + delay).apply();
                if (!canShow) return;
                if (release != null) offer(activity, release);
                else if (manual) toast(activity, ok ? R.string.LastGramUpdateCurrent : R.string.LastGramUpdateCheckFailed);
            });
        }, "LastGramReleaseCheck").start();
    }

    private static final class Release {
        final String version, arch, name, digest, url, notes;
        final long size;
        Release(String version, String arch, String name, String digest, String url, String notes, long size) {
            this.version = version; this.arch = arch; this.name = name; this.digest = digest;
            this.url = url; this.notes = notes; this.size = size;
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
            String notes = json.optString("body", "").trim()
                    .replaceAll("(?m)^#{1,6}\\s+", "").replaceAll("(?m)^[-*]\\s+", "• ");
            if (notes.length() > 1600) notes = notes.substring(0, 1600);
            match = new Release(version, arch, name, digest.substring(7), url, notes, size);
        }
        if (match == null) throw new IOException("Missing release asset");
        return match;
    }

    private static void offer(Activity activity, Release release) {
        String description = LocaleController.formatString(R.string.LastGramUpdateDetails, release.version,
                AndroidUtilities.formatFileSize(release.size));
        if (!release.notes.isEmpty()) description += "\n\n" + release.notes;
        offerShowing = true;
        new AlertDialog.Builder(activity)
                .setOnDismissListener(d -> offerShowing = false)
                .setTitle(s(R.string.LastGramUpdateAvailable))
                .setMessage(description)
                .setNegativeButton(s(R.string.LastGramUpdateLater), null)
                .setPositiveButton(s(R.string.LastGramUpdateDownload), (dialog, which) -> download(activity, release))
                .show();
    }

    private static void download(Activity activity, Release release) {
        if (!active(activity) || !busy.compareAndSet(false, true)) return;
        Context app = activity.getApplicationContext();
        AtomicBoolean cancelled = new AtomicBoolean();
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = AndroidUtilities.dp(24);
        content.setPadding(padding, AndroidUtilities.dp(12), padding, AndroidUtilities.dp(12));
        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        TextView percent = new TextView(activity);
        percent.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        percent.setText("0%");
        content.addView(bar, new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(20)));
        content.addView(percent, new LinearLayout.LayoutParams(-1, -2));
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(s(R.string.LastGramUpdateDownloading))
                .setView(content)
                .setNegativeButton(s(R.string.Cancel), (d, w) -> cancelled.set(true))
                .setOnDismissListener(d -> cancelled.set(true))
                .create();
        dialog.show();

        new Thread(() -> {
            File dir = new File(app.getCacheDir(), "lastgram_updates");
            File apk = new File(dir, release.name);
            File part = new File(dir, release.name + ".part.apk");
            boolean verified = false;
            try {
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Update directory");
                File[] old = dir.listFiles();
                if (old != null) for (File f : old) if (!f.equals(apk) && f.isFile()) f.delete();
                if (apk.isFile()) {
                    try {
                        verify(app, apk, release, cancelled);
                        verified = true;
                    } catch (Exception ignored) { apk.delete(); }
                }
                if (!verified && !cancelled.get()) {
                    HttpURLConnection c = connect(release.url, false);
                    try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(part)) {
                        long length = c.getContentLengthLong();
                        if (length >= 0 && length != release.size) throw new IOException("Unexpected size");
                        byte[] buf = new byte[65536];
                        long bytes = 0;
                        int n, last = -1;
                        while ((n = in.read(buf)) != -1) {
                            if (cancelled.get() || bytes + n > release.size) throw new IOException("Download stopped");
                            out.write(buf, 0, n);
                            bytes += n;
                            int value = (int) (bytes * 100 / release.size);
                            if (value != last) {
                                last = value;
                                AndroidUtilities.runOnUIThread(() -> {
                                    if (!cancelled.get()) { bar.setProgress(value); percent.setText(value + "%"); }
                                });
                            }
                        }
                        if (bytes != release.size || cancelled.get()) throw new IOException("Incomplete download");
                    } finally { c.disconnect(); }
                    verify(app, part, release, cancelled);
                    if (cancelled.get() || !part.renameTo(apk)) throw new IOException("Cannot finalize APK");
                    verified = true;
                }
            } catch (Exception ignored) {
                verified = false;
            } finally {
                part.delete();
            }
            final boolean ok = verified;
            AndroidUtilities.runOnUIThread(() -> {
                boolean wasCancelled = cancelled.get();
                busy.set(false);
                dialog.dismiss();
                if (wasCancelled || !active(activity)) return;
                if (!ok) { toast(activity, R.string.LastGramUpdateDownloadFailed); return; }
                new AlertDialog.Builder(activity)
                        .setTitle(s(R.string.LastGramUpdateReady))
                        .setMessage(LocaleController.formatString(R.string.LastGramUpdateInstallDetails, release.version))
                        .setNegativeButton(s(R.string.LastGramUpdateLater), null)
                        .setPositiveButton(s(R.string.LastGramUpdateInstall), (d, w) -> install(activity, apk, release))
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
