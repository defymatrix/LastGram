package com.exteragram.messenger.utils.network;

public final class RedirectOriginPolicyTest {
    private static int count;
    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Redirect case " + (count + 1));
        count++;
    }
    private static boolean same(String scheme, String host, int port) {
        return RedirectOriginPolicy.sameOrigin("https", "api.example", 443, scheme, host, port);
    }
    public static void main(String[] args) {
        check(same("https", "api.example", 443));
        check(same("HTTPS", "API.EXAMPLE", 443));
        check(!same("http", "api.example", 80));
        check(!same("https", "api.example", 8443));
        check(!same("https", "other.example", 443));
        check(!same("https", "api.example.other", 443));
        check(!same("https", null, 443));
        check(!same(null, "api.example", 443));
        check(RedirectOriginPolicy.sameOrigin("http", "localhost", 8080, "http", "localhost", 8080));
        check(!RedirectOriginPolicy.sameOrigin("http", "localhost", 8080, "http", "127.0.0.1", 8080));
        for (int code : new int[]{300, 301, 302, 303, 307, 308}) check(RedirectOriginPolicy.isRedirect(code));
        for (int code : new int[]{200, 304, 305, 306, 400, 401, 429, 500}) check(!RedirectOriginPolicy.isRedirect(code));
        System.out.println("Redirect origin checks passed: " + count);
    }
}
