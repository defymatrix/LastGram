package com.exteragram.messenger.updater;

import java.net.URL;

public final class ReleaseUpdatePolicyTest {
    private static int count;
    private static void check(boolean ok) { if (!ok) throw new AssertionError("Case " + (count + 1)); count++; }
    public static void main(String[] args) throws Exception {
        check(ReleaseUpdatePolicy.newer("13.2.17", "13.2.16"));
        check(ReleaseUpdatePolicy.newer("v13.10.0", "13.2.99"));
        check(ReleaseUpdatePolicy.newer("14.0.0", "13.99.999"));
        check(!ReleaseUpdatePolicy.newer("13.2.16", "13.2.16"));
        check(!ReleaseUpdatePolicy.newer("13.2.15", "13.2.16"));
        check(!ReleaseUpdatePolicy.newer("13.2.17-preview.1", "13.2.16"));
        check(!ReleaseUpdatePolicy.newer("13.2.17", "invalid"));
        check(ReleaseUpdatePolicy.version("../13.2.17") == null);
        check(ReleaseUpdatePolicy.version("13.2.17/evil") == null);
        check("13.2.17".equals(ReleaseUpdatePolicy.version("v13.2.17")));
        String[] both = {"arm64-v8a", "armeabi-v7a"};
        check("arm64".equals(ReleaseUpdatePolicy.architecture(true, both)));
        check("armv7".equals(ReleaseUpdatePolicy.architecture(false, both)));
        check(ReleaseUpdatePolicy.architecture(true, new String[]{"armeabi-v7a"}) == null);
        check(ReleaseUpdatePolicy.architecture(false, new String[]{"arm64-v8a"}) == null);
        check(ReleaseUpdatePolicy.architecture(true, new String[]{"x86_64"}) == null);
        check(ReleaseUpdatePolicy.architecture(false, null) == null);
        check(ReleaseUpdatePolicy.compatibleCode(73185, 73175, "arm64"));
        check(ReleaseUpdatePolicy.compatibleCode(73181, 73171, "armv7"));
        check(ReleaseUpdatePolicy.compatibleCode(73181, 73039, "armv7"));
        check(!ReleaseUpdatePolicy.compatibleCode(73181, 73175, "arm64"));
        check(!ReleaseUpdatePolicy.compatibleCode(73175, 73175, "arm64"));
        check(!ReleaseUpdatePolicy.compatibleCode(73165, 73175, "arm64"));
        check(!ReleaseUpdatePolicy.compatibleCode(73189, 73175, "arm64"));
        check(!ReleaseUpdatePolicy.compatibleCode(73185, 73175, "x86"));
        check("LastGram-13.2.17-arm64.apk".equals(ReleaseUpdatePolicy.filename("13.2.17", "arm64")));
        check("LastGram-13.2.17-armv7.apk".equals(ReleaseUpdatePolicy.filename("13.2.17", "armv7")));
        check(ReleaseUpdatePolicy.filename("13.2.17-preview", "arm64") == null);
        check(ReleaseUpdatePolicy.filename("13.2.17", "x86") == null);
        check(ReleaseUpdatePolicy.validDigest("sha256:" + "ab".repeat(32)));
        check(!ReleaseUpdatePolicy.validDigest("sha256:" + "a".repeat(63)));
        check(!ReleaseUpdatePolicy.validDigest("sha256:" + "g".repeat(64)));
        check(!ReleaseUpdatePolicy.validDigest(null));
        check(ReleaseUpdatePolicy.validSize(1));
        check(ReleaseUpdatePolicy.validSize(ReleaseUpdatePolicy.MAX_APK_BYTES));
        check(!ReleaseUpdatePolicy.validSize(0));
        check(!ReleaseUpdatePolicy.validSize(ReleaseUpdatePolicy.MAX_APK_BYTES + 1));
        check(ReleaseUpdatePolicy.allowedUrl(new URL(ReleaseUpdatePolicy.API), true));
        check(!ReleaseUpdatePolicy.allowedUrl(new URL("https://api.github.com/repos/other/other/releases/latest"), true));
        check(!ReleaseUpdatePolicy.allowedUrl(new URL("https://github.com/defymatrix/LastGram"), true));
        check(ReleaseUpdatePolicy.allowedUrl(new URL("https://github.com/defymatrix/LastGram/releases/download/13.2.17/LastGram-13.2.17-arm64.apk"), false));
        check(ReleaseUpdatePolicy.allowedUrl(new URL("https://release-assets.githubusercontent.com/path?sig=123"), false));
        check(ReleaseUpdatePolicy.allowedUrl(new URL("https://objects.githubusercontent.com/path"), false));
        check(!ReleaseUpdatePolicy.allowedUrl(new URL("http://github.com/path"), false));
        check(!ReleaseUpdatePolicy.allowedUrl(new URL("https://github.com.evil.test/path"), false));
        check(!ReleaseUpdatePolicy.allowedUrl(new URL("https://evil.test@github.com/path"), false));
        check(!ReleaseUpdatePolicy.allowedUrl(new URL("https://github.com:444/path"), false));
        check(!ReleaseUpdatePolicy.allowedUrl(new URL("https://github.com/path#fragment"), false));
        check(!ReleaseUpdatePolicy.allowedUrl(new URL("https://evil.test/path"), false));
        System.out.println("LASTGRAM_UPDATE_POLICY: " + count + " checks passed");
    }
}
