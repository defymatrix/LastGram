/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.utils.network;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.util.Collections;
import java.util.Set;

/** Compatibility facade for former remote configuration call sites. Values are local only. */
public final class RemoteUtils {
    public static final String REMOTE_CONFIG_TAG = "remote_config";
    public static final String TAG = "RemoteUtils";
    public static final String ROUND_VIDEO_RESOLUTION = "round_video_resolution",
            ROUND_VIDEO_BITRATE = "round_video_bitrate",
            ROUND_AUDIO_BITRATE = "round_audio_bitrate",
            USE_ADBLOCK = "use_adblock",
            LOCAL_PREMIUM_EMOJIS = "local_premium_emojis",
            DNS_URL = "dns_url",
            HIDE_ADS = "hide_ads",
            DONATES = "donates",
            DONATES_BANKS = "donates_banks",
            DONATES_AMOUNT_USD = "donates_amount_usd",
            DONATES_CUSTOM_BADGE_AMOUNT_USD = "donates_custom_badge_amount_usd",
            DONATES_TON_MARKUP_PERCENT = "donates_ton_markup_percent",
            TRUSTED_PLUGINS = "trusted_plugins",
            SEARCH_BOT = "search_bot",
            EXTERA_API_BOT = "extera_api_bot",
            SEPARATE_MUSIC_STYLES = "separate_music_styles",
            PREFERENCES_PREVIEW_STYLE = "preferences_preview_style",
            SUPPORTERS_CHANNEL_LINK = "supporters_channel_link";

    // Deliberately do not read the inherited exteraremoteconfig cache.
    // Keep an empty local preference handle for compatibility with old listeners.
    public static SharedPreferences sharedPreferences;

    public static synchronized void initCached() {
        if (sharedPreferences == null && ApplicationLoader.applicationContext != null) {
            sharedPreferences = ApplicationLoader.applicationContext.getSharedPreferences("lastgram_local_config", Context.MODE_PRIVATE);
        }
    }

    public static void init() {
        initCached();
    }

    public static void forceRefresh() {
        initCached();
    }

    private static void unavailable(Utilities.Callback2<TLRPC.messages_Messages, TLRPC.TL_error> callback) {
        TLRPC.TL_error error = new TLRPC.TL_error();
        error.code = 503;
        error.text = "LASTGRAM_UPSTREAM_SERVICES_DISABLED";
        AndroidUtilities.runOnUIThread(() -> callback.run(null, error));
    }

    public static void getMessages(Utilities.Callback2<TLRPC.messages_Messages, TLRPC.TL_error> callback) {
        unavailable(callback);
    }

    public static void searchMessages(String query, TLRPC.MessagesFilter filter, Utilities.Callback2<TLRPC.messages_Messages, TLRPC.TL_error> callback, int timeout) {
        unavailable(callback);
    }

    public static void searchMessages(String query, Utilities.Callback2<TLRPC.messages_Messages, TLRPC.TL_error> callback, int timeout) {
        unavailable(callback);
    }

    public static void searchMessages(int limit, String query, TLRPC.MessagesFilter filter, Utilities.Callback2<TLRPC.messages_Messages, TLRPC.TL_error> callback, int timeout) {
        unavailable(callback);
    }

    public static void searchMessages(int account, int limit, String query, TLRPC.MessagesFilter filter, Utilities.Callback2<TLRPC.messages_Messages, TLRPC.TL_error> callback, int timeout) {
        unavailable(callback);
    }

    public static Integer getIntConfigValue(String key, int defaultValue) { return defaultValue; }
    public static Long getLongConfigValue(String key, long defaultValue) { return defaultValue; }
    public static Float getFloatConfigValue(String key, float defaultValue) { return defaultValue; }

    public static Boolean getBooleanConfigValue(String key, boolean defaultValue) {
        // Web ad blocking is a local feature, controlled by the existing user preference.
        return USE_ADBLOCK.equals(key) ? true : defaultValue;
    }

    public static Set<String> getStringSetConfigValue(String key, Set<String> defaultValue) {
        if (DONATES.equals(key) || DONATES_BANKS.equals(key) || TRUSTED_PLUGINS.equals(key)) {
            return Collections.emptySet();
        }
        return defaultValue;
    }

    public static String getStringConfigValue(String key, String defaultValue) {
        if (EXTERA_API_BOT.equals(key) || SEARCH_BOT.equals(key) || SUPPORTERS_CHANNEL_LINK.equals(key)) {
            return "";
        }
        return defaultValue;
    }
}
