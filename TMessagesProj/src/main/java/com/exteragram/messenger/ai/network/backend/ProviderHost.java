package com.exteragram.messenger.ai.network.backend;

import java.net.URI;

/** Provider-specific behavior is only enabled for the configured provider's exact host. */
final class ProviderHost {
    private ProviderHost() {}

    static boolean matches(String url, String expectedHost) {
        if (url == null || expectedHost == null) return false;
        try {
            URI uri = new URI(url);
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getRawUserInfo() == null
                    && expectedHost.equalsIgnoreCase(uri.getHost());
        } catch (java.net.URISyntaxException e) {
            return false;
        }
    }
}
