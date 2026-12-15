package com.exteragram.messenger.backup;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Snapshot routing identity only; restoration still requires full schema/account validation. */
public final class SnapshotFileIdentity {
    public static final String EXTENSION = ".lastgram-sync";
    public static final String MIME = "application/x-lastgram-settings";
    public static final int MAX_BYTES = 128 * 1024;
    private static final byte[] V1_PREFIX =
            "{\"format\":\"lastgram-settings-v1\"".getBytes(StandardCharsets.UTF_8);

    private SnapshotFileIdentity() {}

    public static boolean isName(String name) {
        return name != null && name.trim().toLowerCase(Locale.ROOT).endsWith(EXTENSION);
    }

    public static boolean matchesMetadata(String mime, String... names) {
        if (MIME.equalsIgnoreCase(mime)) return true;
        if (names != null) {
            for (String name : names) if (isName(name)) return true;
        }
        return false;
    }

    public static boolean canProbe(String mime, long size, boolean ownSavedMessages) {
        return ownSavedMessages && size >= V1_PREFIX.length && size <= MAX_BYTES
                && (mime == null || mime.isEmpty() || "application/octet-stream".equalsIgnoreCase(mime)
                || "text/plain".equalsIgnoreCase(mime) || "application/json".equalsIgnoreCase(mime));
    }

    // 13.2.8 emitted compact JSON with this exact initial property. No arbitrary
    // document is parsed or restored based on this prefix alone.
    public static boolean hasV1Prefix(InputStream input) throws IOException {
        for (byte expected : V1_PREFIX) {
            if (input.read() != (expected & 0xff)) return false;
        }
        return input.read() == ',';
    }
}
