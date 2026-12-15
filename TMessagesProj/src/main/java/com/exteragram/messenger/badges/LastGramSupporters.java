package com.exteragram.messenger.badges;

import android.content.Context;
import android.util.AtomicFile;
import com.exteragram.messenger.api.dto.BadgeDTO;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.DialogObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.security.PublicKey;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;

/** Local signed cache plus explicit refresh. Never sends Telegram account identifiers. */
public final class LastGramSupporters {
    private static final String PUBLIC_KEY = "lastgram/supporters-public.der";
    private static final String REGISTRY_URL =
            "https://raw.githubusercontent.com/defymatrix/LastGram/supporters-registry/supporters/registry.bin";
    private static final AtomicBoolean requested = new AtomicBoolean();
    private static final AtomicBoolean refreshing = new AtomicBoolean();
    // Do not block Telegram's global work queue with a network request. The thread
    // starts only when needed, processes cache reads and refreshes serially, and expires.
    private static final ThreadPoolExecutor worker = new ThreadPoolExecutor(
            0, 1, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(),
            runnable -> new Thread(runnable, "LastGramSupporters"));
    private static volatile SupporterManifest manifest;
    // These fields are accessed only on worker.
    private static PublicKey key;
    private static byte[] envelope;
    private static boolean initialized;

    private LastGramSupporters() {}

    private static long now() { return System.currentTimeMillis() / 1000L; }

    private static AtomicFile cache(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "lastgram-supporters-v1.bin"));
    }

    private static void initCache() {
        if (initialized) return;
        initialized = true;
        Context context = ApplicationLoader.applicationContext;
        if (context == null) return;
        try (InputStream in = context.getAssets().open(PUBLIC_KEY)) {
            key = SupporterManifest.decodeKey(SupporterManifest.readBounded(in, SupporterManifest.MAX_KEY_BYTES));
        } catch (Exception ignored) {
            // No trusted maintainer key installed: fail closed, and do not connect.
            return;
        }
        try (InputStream in = cache(context).openRead()) {
            byte[] bytes = SupporterManifest.readBounded(in, SupporterManifest.MAX_BYTES);
            SupporterManifest parsed = SupporterManifest.verify(bytes, key, now());
            envelope = bytes;
            manifest = parsed;
        } catch (Exception ignored) {
            // No valid local registry. Explicit refresh can populate it.
        }
    }

    public static void loadCached() {
        if (!requested.compareAndSet(false, true)) return;
        worker.execute(() -> {
            initCache();
            if (manifest != null && manifest.isCurrent(now())) notifyChanged();
        });
    }

    public static BadgeDTO profileBadge(TLRPC.User user) {
        if (user == null || user.min || user.deleted || user.bot || user.scam || user.fake) return null;
        return badge(user.id);
    }

    public static BadgeDTO inlineBadge(TLRPC.User user) {
        // The inherited renderer shares the Telegram status slots. Never let a
        // LastGram cosmetic icon displace verification, premium or emoji status.
        if (user == null || user.verified || user.premium || user.bot_verification_icon != 0
                || DialogObject.getEmojiStatusDocumentId(user.emoji_status) != 0) return null;
        return profileBadge(user);
    }

    private static BadgeDTO badge(long userId) {
        // No network request or disk I/O on a profile-rendering path.
        SupporterManifest current = manifest;
        SupporterManifest.Entry entry = current == null ? null : current.get(userId, now());
        if (entry == null) return null;
        int label;
        switch (entry.role) {
            case FOUNDING: label = R.string.LastGramFoundingSupporter; break;
            case CONTRIBUTOR: label = R.string.LastGramContributor; break;
            case DEVELOPER: label = R.string.LastGramDeveloper; break;
            default: label = R.string.LastGramSupporter;
        }
        String caption = LocaleController.getString(label);
        if (entry.number != 0) caption += " #" + entry.number;
        return new BadgeDTO(entry.documentId, caption);
    }

    public static void show(BaseFragment fragment) {
        if (fragment.getParentActivity() == null) return;
        fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity())
                .setTitle(LocaleController.getString(R.string.LastGramSupporters))
                .setMessage(LocaleController.getString(R.string.LastGramSupportersInfo))
                .setPositiveButton(LocaleController.getString(R.string.LastGramRefreshSupporters), (d, w) -> refresh(fragment))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .create());
    }

    private static void refresh(BaseFragment fragment) {
        if (!refreshing.compareAndSet(false, true)) return;
        worker.execute(() -> {
            initCache();
            int result = R.string.LastGramSupportersUnavailable;
            if (key != null) {
                HttpsURLConnection connection = null;
                try {
                    connection = (HttpsURLConnection) new URL(REGISTRY_URL).openConnection();
                    connection.setInstanceFollowRedirects(false);
                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(10000);
                    connection.setUseCaches(false);
                    connection.setRequestProperty("Accept", "application/octet-stream");
                    if (connection.getResponseCode() != 200) throw new java.io.IOException("Registry unavailable");
                    byte[] bytes;
                    try (InputStream in = connection.getInputStream()) {
                        bytes = SupporterManifest.readBounded(in, SupporterManifest.MAX_BYTES);
                    }
                    long time = now();
                    SupporterManifest next = SupporterManifest.verify(bytes, key, time);
                    if (!SupporterManifest.canReplace(manifest, envelope, next, bytes, time)) {
                        throw new java.security.GeneralSecurityException("Expired or rolled-back registry");
                    }
                    AtomicFile file = cache(ApplicationLoader.applicationContext);
                    FileOutputStream out = file.startWrite();
                    try {
                        out.write(bytes);
                        file.finishWrite(out);
                    } catch (Exception e) {
                        file.failWrite(out);
                        throw e;
                    }
                    envelope = bytes;
                    manifest = next;
                    notifyChanged();
                    result = R.string.LastGramSupportersUpdated;
                } catch (Exception ignored) {
                    result = R.string.LastGramSupportersRefreshFailed;
                } finally {
                    if (connection != null) connection.disconnect();
                }
            }
            refreshing.set(false);
            final int message = result;
            AndroidUtilities.runOnUIThread(() -> {
                if (fragment.getParentActivity() == null) return;
                fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity())
                        .setTitle(LocaleController.getString(R.string.LastGramSupporters))
                        .setMessage(LocaleController.getString(message))
                        .setPositiveButton(LocaleController.getString(R.string.OK), null)
                        .create());
            });
        });
    }

    private static void notifyChanged() {
        AndroidUtilities.runOnUIThread(() -> {
            for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                if (UserConfig.getInstance(account).isClientActivated()) {
                    NotificationCenter.getInstance(account).postNotificationName(
                            NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
                    NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.mainUserInfoChanged);
                }
            }
        });
    }
}
