package com.exteragram.messenger.utils.network;

/** Compare normalized HTTP origins, not URL prefixes. Ports are effective ports. */
public final class RedirectOriginPolicy {
    private RedirectOriginPolicy() {}

    public static boolean isRedirect(int code) {
        return code == 300 || code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
    }

    public static boolean sameOrigin(String scheme, String host, int port,
                                     String nextScheme, String nextHost, int nextPort) {
        return scheme != null && host != null
                && scheme.equalsIgnoreCase(nextScheme)
                && host.equalsIgnoreCase(nextHost)
                && port == nextPort;
    }
}
