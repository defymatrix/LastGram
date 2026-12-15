package com.exteragram.messenger.utils.network;

import java.io.IOException;
import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.Response;

/** Inspect a redirect response before OkHttp can issue its follow-up request. */
public final class SameOriginRedirectInterceptor implements Interceptor {
    @Override
    public Response intercept(Chain chain) throws IOException {
        Response response = chain.proceed(chain.request());
        String location = response.header("Location");
        if (RedirectOriginPolicy.isRedirect(response.code()) && location != null) {
            HttpUrl current = response.request().url();
            HttpUrl next = current.resolve(location);
            if (next == null || !RedirectOriginPolicy.sameOrigin(
                    current.scheme(), current.host(), current.port(),
                    next.scheme(), next.host(), next.port())
                    || !next.username().equals(current.username())
                    || !next.password().equals(current.password())) {
                response.close();
                throw new IOException("Redirect to a different server");
            }
        }
        return response;
    }
}
