package com.exteragram.messenger.backup;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

public final class SnapshotFileIdentityTest {
    private static int count;
    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("case " + (count + 1));
        count++;
    }
    private static boolean prefix(String value) throws Exception {
        return SnapshotFileIdentity.hasV1Prefix(new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8)));
    }
    public static void main(String[] args) throws Exception {
        check(SnapshotFileIdentity.isName("LastGram-settings-123.lastgram-sync"));
        check(SnapshotFileIdentity.isName("A.LASTGRAM-SYNC"));
        check(!SnapshotFileIdentity.isName(null));
        check(!SnapshotFileIdentity.isName("a.lastgram-sync.txt"));
        check(!SnapshotFileIdentity.isName("ordinary.lastgram"));
        check(SnapshotFileIdentity.matchesMetadata("application/x-lastgram-settings", "file.bin"));
        check(SnapshotFileIdentity.matchesMetadata("application/octet-stream", "", "a.lastgram-sync"));
        check(!SnapshotFileIdentity.matchesMetadata("text/plain", "file.txt", null));
        check(SnapshotFileIdentity.canProbe("application/octet-stream", 1000, true));
        check(SnapshotFileIdentity.canProbe("text/plain", 1000, true));
        check(SnapshotFileIdentity.canProbe("application/json", 1000, true));
        check(!SnapshotFileIdentity.canProbe("application/octet-stream", 1000, false));
        check(!SnapshotFileIdentity.canProbe("application/pdf", 1000, true));
        check(!SnapshotFileIdentity.canProbe("text/plain", 131073, true));
        check(!SnapshotFileIdentity.canProbe("text/plain", 1, true));
        check(prefix("{\"format\":\"lastgram-settings-v1\",\"owner\":\"1\"}"));
        check(!prefix("{\"format\":\"lastgram-settings-v10\",\"owner\":\"1\"}"));
        check(!prefix("{\"format\":\"lastgram-settings-v1\"}"));
        check(!prefix("{\"format\":"));
        check(!prefix("ordinary text"));
        System.out.println("Snapshot routing identity checks passed: " + count);
    }
}
