package com.exteragram.messenger.backup;

import android.os.Bundle;
import com.exteragram.messenger.utils.folders.FolderRoles;
import com.exteragram.messenger.utils.chats.ChatUtils;
import org.telegram.tgnet.TLRPC;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ChatActivity;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Explicit, account-bound settings snapshots. No automatic uploads or restores. */
public final class SavedMessagesSettings {
    public static final String EXTENSION = SnapshotFileIdentity.EXTENSION;
    private static final int MAX_BYTES = SnapshotFileIdentity.MAX_BYTES;
    private static final String FORMAT = "lastgram-settings-v1";

    private SavedMessagesSettings() {}

    public static boolean isSnapshotFile(String name) {
        return SnapshotFileIdentity.isName(name);
    }

    /**
     * Consume a recognised snapshot even when the cache file is absent or the
     * payload is invalid. It must never fall through to an external editor.
     */
    public static boolean tryOpen(BaseFragment fragment, MessageObject source) {
        if (fragment == null || source == null || source.getDocument() == null) return false;
        TLRPC.Document document = source.getDocument();
        boolean identified = SnapshotFileIdentity.matchesMetadata(document.mime_type,
                source.getDocumentName(), source.getFileName(), document.file_name, document.file_name_fixed);
        if (!identified) {
            for (TLRPC.DocumentAttribute attr : document.attributes) {
                if (attr instanceof TLRPC.TL_documentAttributeFilename && isSnapshotFile(attr.file_name)) {
                    identified = true;
                    break;
                }
            }
        }
        int account = fragment.getCurrentAccount();
        UserConfig config = UserConfig.getInstance(account);
        long owner = config.getClientUserId();
        boolean own = config.isClientActivated() && owner > 0 && source.currentAccount == account
                && source.getDialogId() == owner && UserConfig.selectedAccount == account;
        boolean probe = SnapshotFileIdentity.canProbe(document.mime_type, document.size, own);
        if (!identified && !probe) return false;
        String path = ChatUtils.getInstance().getPathToMessage(source);
        File file = path == null || path.isEmpty() ? null : new File(path);
        if (file != null && isSnapshotFile(file.getName())) identified = true;
        if (!identified && file != null && file.isFile()
                && SnapshotFileIdentity.canProbe(document.mime_type, file.length(), own)) {
            try (FileInputStream in = new FileInputStream(file)) {
                identified = SnapshotFileIdentity.hasV1Prefix(in);
            } catch (Exception ignored) {
                // No evidence of a snapshot; keep normal document behavior.
            }
        }
        if (!identified) return false;
        if (file == null || !file.isFile()) {
            error(fragment, R.string.LastGramSyncDownloadFirst);
            return true;
        }
        open(fragment, file, source);
        return true;
    }

    private static boolean ready(BaseFragment fragment, int account, long owner) {
        UserConfig config = UserConfig.getInstance(account);
        return fragment.getParentActivity() != null && fragment.getParentLayout() != null
                && fragment.getCurrentAccount() == account && UserConfig.selectedAccount == account
                && config.isClientActivated() && owner > 0 && config.getClientUserId() == owner
                && config.filtersLoaded;
    }

    public static void show(BaseFragment fragment) {
        int account = fragment.getCurrentAccount();
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (!ready(fragment, account, owner)) {
            error(fragment, R.string.LastGramSyncNotReady);
            return;
        }
        fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity())
                .setTitle(LocaleController.getString(R.string.LastGramCloudSettings))
                .setMessage(LocaleController.getString(R.string.LastGramCloudSettingsInfo))
                .setPositiveButton(LocaleController.getString(R.string.LastGramSaveSnapshot),
                        (d, w) -> save(fragment, account, owner))
                .setNeutralButton(LocaleController.getString(R.string.SavedMessages),
                        (d, w) -> openSavedMessages(fragment, account, owner))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .create());
    }

    private static void openSavedMessages(BaseFragment fragment, int account, long owner) {
        if (!ready(fragment, account, owner)) return;
        Bundle args = new Bundle();
        args.putLong("user_id", owner);
        fragment.presentFragment(new ChatActivity(args));
    }

    private static void save(BaseFragment fragment, int account, long owner) {
        if (!ready(fragment, account, owner)) return;
        File file = null;
        try {
            JsonObject root = new JsonObject();
            root.addProperty("format", FORMAT);
            root.addProperty("owner", Long.toString(owner));
            root.addProperty("created", System.currentTimeMillis());
            root.add("settings", PreferencesUtils.getInstance().getCloudSettings());
            JsonObject roles = new JsonObject();
            MessagesController controller = MessagesController.getInstance(account);
            FolderRoles folderRoles = FolderRoles.getInstance(account);
            for (MessagesController.DialogFilter filter : controller.dialogFilters) {
                if (filter.id <= 0 || !FolderRoles.supportsFlags(filter.flags) || filter.name == null) continue;
                JsonObject role = new JsonObject();
                role.addProperty("name", filter.name);
                role.addProperty("flags", filter.flags);
                role.addProperty("mode", folderRoles.getMode(filter.id));
                roles.add(Integer.toString(filter.id), role);
            }
            root.add("roles", roles);
            byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
            if (bytes.length > MAX_BYTES || roles.size() > 100) throw new IllegalArgumentException("Snapshot too large");
            file = new File(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE),
                    "LastGram-settings-" + UUID.randomUUID() + EXTENSION);
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(bytes);
            }
            if (!ready(fragment, account, owner)) {
                file.delete();
                return;
            }
            String path = file.getAbsolutePath();
            SendMessagesHelper.prepareSendingDocument(AccountInstance.getInstance(account),
                    path, path, null, LocaleController.getString(R.string.LastGramSnapshotCaption),
                    SnapshotFileIdentity.MIME, owner, null, null, null, null, null,
                    false, 0, null, null, false);
            file = null; // Sending owns the cache file now; do not delete it if navigation fails.
            // The normal Telegram send UI displays pending/failed delivery; do not claim upload success here.
            openSavedMessages(fragment, account, owner);
        } catch (Exception e) {
            if (file != null) file.delete();
            FileLog.e("Settings snapshot failed: " + e.getClass().getSimpleName());
            error(fragment, R.string.LastGramSyncInvalid);
        }
    }

    private static JsonObject read(File file) throws Exception {
        if (file.length() <= 0 || file.length() > MAX_BYTES) throw new IllegalArgumentException("Invalid size");
        byte[] bytes = new byte[(int) file.length()];
        try (FileInputStream in = new FileInputStream(file)) {
            int offset = 0;
            while (offset < bytes.length) {
                int n = in.read(bytes, offset, bytes.length - offset);
                if (n < 0) throw new IllegalArgumentException("Truncated snapshot");
                offset += n;
            }
            if (in.read() != -1) throw new IllegalArgumentException("Changed snapshot");
        }
        return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static int exactInt(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException("Invalid number");
        return value.getAsBigDecimal().intValueExact();
    }

    private static Map<Integer, Integer> matchingRoles(JsonObject root, int account, long owner) {
        if (root.size() != 5 || !FORMAT.equals(root.get("format").getAsString())
                || !root.get("owner").isJsonPrimitive() || !root.get("owner").getAsJsonPrimitive().isString()
                || !Long.toString(owner).equals(root.get("owner").getAsString())
                || !root.get("created").isJsonPrimitive() || !root.get("created").getAsJsonPrimitive().isNumber()
                || root.get("created").getAsBigDecimal().longValueExact() <= 0
                || !PreferencesUtils.getInstance().isCloudSettings(root.getAsJsonObject("settings"))) {
            throw new IllegalArgumentException("Invalid snapshot");
        }
        JsonObject roles = root.getAsJsonObject("roles");
        if (roles.size() > 100) throw new IllegalArgumentException("Too many folders");
        HashMap<Integer, Integer> result = new HashMap<>();
        MessagesController controller = MessagesController.getInstance(account);
        for (Map.Entry<String, JsonElement> entry : roles.entrySet()) {
            int id = Integer.parseInt(entry.getKey());
            if (id <= 0 || !Integer.toString(id).equals(entry.getKey())) throw new IllegalArgumentException("Invalid folder");
            JsonObject role = entry.getValue().getAsJsonObject();
            if (role.size() != 3 || !role.get("name").isJsonPrimitive() || !role.get("name").getAsJsonPrimitive().isString()) throw new IllegalArgumentException("Invalid role");
            String name = role.get("name").getAsString();
            int flags = exactInt(role.get("flags"));
            int mode = exactInt(role.get("mode"));
            if (name.length() > 1024 || mode < FolderRoles.MODE_NONE || mode > FolderRoles.MODE_ADMIN
                    || !FolderRoles.supportsFlags(flags)) throw new IllegalArgumentException("Invalid role");
            MessagesController.DialogFilter filter = controller.dialogFiltersById.get(id);
            if (filter != null && flags == filter.flags && name.equals(filter.name)) result.put(id, mode);
        }
        return result;
    }

    public static void open(BaseFragment fragment, File file, MessageObject source) {
        int account = fragment.getCurrentAccount();
        long owner = UserConfig.getInstance(account).getClientUserId();
        // A normal file from another chat must not be interpreted as this account's cloud snapshot.
        if (!ready(fragment, account, owner) || source == null || source.currentAccount != account
                || source.getDialogId() != owner) {
            error(fragment, R.string.LastGramSyncOwnMessages);
            return;
        }
        try {
            JsonObject root = read(file);
            Map<Integer, Integer> matched = matchingRoles(root, account, owner);
            int changes = PreferencesUtils.getInstance().countCloudChanges(root.getAsJsonObject("settings"));
            fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity())
                    .setTitle(LocaleController.getString(R.string.LastGramRestoreSnapshot))
                    .setMessage(LocaleController.formatString(R.string.LastGramRestoreSnapshotInfo, changes, matched.size()))
                    .setPositiveButton(LocaleController.getString(R.string.LastGramRestoreSnapshot), (d, w) -> {
                        if (!ready(fragment, account, owner)) return;
                        try {
                            // Recheck the current folder inventory, not just the earlier preview.
                            Map<Integer, Integer> current = matchingRoles(root, account, owner);
                            FolderRoles.getInstance(account).applyCloudRoles(current);
                            PreferencesUtils.getInstance().applyCloudSettings(root.getAsJsonObject("settings"),
                                    fragment.getParentActivity(), fragment.getParentLayout());
                        } catch (Exception e) {
                            FileLog.e("Settings snapshot failed: " + e.getClass().getSimpleName());
                            error(fragment, R.string.LastGramSyncInvalid);
                        }
                    })
                    .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                    .create());
        } catch (Exception e) {
            FileLog.e("Settings snapshot failed: " + e.getClass().getSimpleName());
            error(fragment, R.string.LastGramSyncInvalid);
        }
    }

    private static void error(BaseFragment fragment, int message) {
        if (fragment.getParentActivity() != null) {
            fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity())
                    .setTitle(LocaleController.getString(R.string.LastGramCloudSettings))
                    .setMessage(LocaleController.getString(message))
                    .setPositiveButton(LocaleController.getString(R.string.OK), null)
                    .create());
        }
    }
}
