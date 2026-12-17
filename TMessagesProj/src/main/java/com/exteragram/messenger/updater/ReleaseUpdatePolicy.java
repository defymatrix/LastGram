package com.exteragram.messenger.updater;

import java.net.URL;
import java.util.Locale;

/** Pure rules shared by the release checker and the JVM regression tests. */
final class ReleaseUpdatePolicy {
    static final String REPO = "defymatrix/LastGram";
    static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    static final String SIGNER = "a885c57af283304c938dfcd0ce0b78d6cad00fc3bfe1264c12c1af56ec6ca362";
    static final long MAX_APK_BYTES = 200L * 1024 * 1024;
    static final int MAX_METADATA_BYTES = 512 * 1024;

    static String version(String tag) {
        if (tag == null || !tag.matches("v?[0-9]{1,5}\\.[0-9]{1,5}\\.[0-9]{1,5}")) return null;
        return tag.startsWith("v") ? tag.substring(1) : tag;
    }

    static boolean newer(String candidate, String installed) {
        String a = version(candidate), b = version(installed);
        if (a == null || b == null) return false;
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < 3; i++) {
            int cmp = Integer.compare(Integer.parseInt(x[i]), Integer.parseInt(y[i]));
            if (cmp != 0) return cmp > 0;
        }
        return false;
    }

    static String architecture(boolean process64, String[] supported) {
        String abi = process64 ? "arm64-v8a" : "armeabi-v7a";
        if (supported != null) for (String value : supported) {
            if (abi.equals(value)) return process64 ? "arm64" : "armv7";
        }
        return null;
    }

    static String nativeAbi(String arch) {
        return "arm64".equals(arch) ? "arm64-v8a" : "armv7".equals(arch) ? "armeabi-v7a" : null;
    }

    static boolean compatibleCode(long candidate, long installed, String arch) {
        int suffix = "arm64".equals(arch) ? 5 : "armv7".equals(arch) ? 1 : -1;
        return suffix >= 0 && candidate > installed && candidate % 10 == suffix;
    }

    static String filename(String version, String arch) {
        if (version == null || !version.equals(version(version)) || nativeAbi(arch) == null) return null;
        return "LastGram-" + version + "-" + arch + ".apk";
    }

    static String downloadUrl(String tag, String name) {
        return "https://github.com/" + REPO + "/releases/download/" + tag + "/" + name;
    }

    static boolean validDigest(String digest) {
        return digest != null && digest.matches("sha256:[0-9a-fA-F]{64}");
    }

    static boolean validSize(long size) {
        return size > 0 && size <= MAX_APK_BYTES;
    }

    static boolean allowedUrl(URL url, boolean metadata) {
        if (!"https".equalsIgnoreCase(url.getProtocol()) || url.getUserInfo() != null ||
                url.getRef() != null || (url.getPort() != -1 && url.getPort() != 443)) return false;
        String host = url.getHost().toLowerCase(Locale.ROOT);
        if (metadata) return API.equals(url.toExternalForm());
        return host.equals("github.com") || host.equals("release-assets.githubusercontent.com") ||
                host.equals("objects.githubusercontent.com") || host.equals("github-releases.githubusercontent.com");
    }
}
