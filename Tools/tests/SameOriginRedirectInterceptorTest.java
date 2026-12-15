package com.exteragram.messenger.utils.network;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Actual OkHttp redirect tests against two ephemeral loopback servers. */
public final class SameOriginRedirectInterceptorTest {
    private static int checks;
    private static void check(boolean result) {
        if (!result) throw new AssertionError("Network case " + (checks + 1));
        checks++;
    }
    private static void redirect(HttpExchange exchange, int code, String location) throws IOException {
        exchange.getRequestBody().close();
        exchange.getResponseHeaders().set("Location", location);
        exchange.sendResponseHeaders(code, -1);
        exchange.close();
    }
    private static void reply(HttpExchange exchange, String text) throws IOException {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, data.length);
        try (var out = exchange.getResponseBody()) { out.write(data); }
    }
    private static boolean rejected(OkHttpClient client, Request request) throws IOException {
        try (Response response = client.newCall(request).execute()) {
            return false;
        } catch (IOException e) {
            if (!"Redirect to a different server".equals(e.getMessage())) throw e;
            return true;
        }
    }
    public static void main(String[] args) throws Exception {
        HttpServer origin = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        HttpServer other = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicInteger otherHits = new AtomicInteger();
        String base = "http://127.0.0.1:" + origin.getAddress().getPort();
        String target = "http://127.0.0.1:" + other.getAddress().getPort() + "/sink";
        other.createContext("/sink", e -> { otherHits.incrementAndGet(); reply(e, "unexpected"); });
        origin.createContext("/local", e -> redirect(e, 302, "/ok"));
        origin.createContext("/local-post", e -> redirect(e, 307, "/echo"));
        origin.createContext("/remote", e -> redirect(e, 302, target));
        origin.createContext("/remote-post", e -> redirect(e, 307, target));
        origin.createContext("/scheme", e -> redirect(e, 302, base.replace("http:", "https:") + "/ok"));
        origin.createContext("/userinfo", e -> redirect(e, 302, base.replace("://", "://user:pass@") + "/ok"));
        origin.createContext("/ok", e -> reply(e, "ok"));
        origin.createContext("/echo", e -> reply(e, e.getRequestMethod() + ":" +
                e.getRequestHeaders().getFirst("X-Api-Key") + ":" +
                new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
        origin.start();
        other.start();
        OkHttpClient client = new OkHttpClient.Builder()
                .addNetworkInterceptor(new SameOriginRedirectInterceptor()).build();
        try {
            try (Response response = client.newCall(new Request.Builder().url(base + "/local").build()).execute()) {
                check(response.isSuccessful() && "ok".equals(response.body().string()));
            }
            RequestBody body = RequestBody.create("sample", MediaType.parse("text/plain"));
            try (Response response = client.newCall(new Request.Builder().url(base + "/local-post")
                    .header("X-Api-Key", "synthetic").post(body).build()).execute()) {
                check("POST:synthetic:sample".equals(response.body().string()));
            }
            check(rejected(client, new Request.Builder().url(base + "/remote").header("X-Api-Key", "synthetic").build()));
            check(rejected(client, new Request.Builder().url(base + "/remote-post").post(body).build()));
            check(rejected(client, new Request.Builder().url(base + "/scheme").build()));
            check(rejected(client, new Request.Builder().url(base + "/userinfo").build()));
            check(otherHits.get() == 0);
            System.out.println("OkHttp loopback redirect checks passed: " + checks);
        } finally {
            origin.stop(0);
            other.stop(0);
            client.connectionPool().evictAll();
            client.dispatcher().executorService().shutdownNow();
        }
    }
}
