package com.exteragram.messenger.ai.network.backend;

public final class ProviderHostTest {
    private static int cases;
    private static void check(boolean expected, String url, String host) {
        if (ProviderHost.matches(url, host) != expected) {
            throw new AssertionError("Provider classification case " + (cases + 1));
        }
        cases++;
    }
    public static void main(String[] args) {
        String gemini = "generativelanguage.googleapis.com";
        String perplexity = "api.perplexity.ai";
        String router = "openrouter.ai";
        String openai = "api.openai.com";
        check(true, "https://generativelanguage.googleapis.com/v1beta", gemini);
        check(true, "HTTPS://GENERATIVELANGUAGE.GOOGLEAPIS.COM/v1beta", gemini);
        check(true, "https://api.perplexity.ai/router", perplexity);
        check(true, "https://openrouter.ai/api/v1", router);
        check(true, "https://api.openai.com/v1", openai);
        check(false, "https://gateway.example/generativelanguage.googleapis.com/v1", gemini);
        check(false, "https://gateway.example/?provider=api.perplexity.ai", perplexity);
        check(false, "https://generativelanguage.googleapis.com.example/v1", gemini);
        check(false, "https://api.perplexity.ai.example/v1", perplexity);
        check(false, "https://notopenrouter.ai/v1", router);
        check(false, "https://api.openai.com@custom.example/v1", openai);
        check(false, "https://user@api.openai.com/v1", openai);
        check(false, "file://api.openai.com/v1", openai);
        check(false, "https://[invalid", gemini);
        check(false, "http://localhost:11434/v1", openai);
        check(false, "https://litellm.example/v1", router);
        check(false, null, gemini);
        check(false, "", gemini);
        check(false, "//api.openai.com/v1", openai);
        check(true, "https://api.openai.com:443/v1", openai);
        System.out.println("Provider host checks passed: " + cases);
    }
}
