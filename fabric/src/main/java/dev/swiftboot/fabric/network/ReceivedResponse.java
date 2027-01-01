package dev.swiftboot.fabric.network;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Flow;
import javax.net.ssl.SSLSession;

/** A finished download, turned into what the mod wanted: a text, a file, a stream. */
final class ReceivedResponse<T> implements HttpResponse<T> {
    private final HttpRequest request;
    private final HttpResponse<byte[]> received;
    private final T body;

    ReceivedResponse(HttpRequest request, HttpResponse<byte[]> received, BodyHandler<T> handler) throws IOException {
        this.request = request;
        this.received = received;
        BodySubscriber<T> subscriber = handler.apply(new Info(received.statusCode(), received.headers(), received.version()));
        subscriber.onSubscribe(new Delivery(subscriber, received.body()));
        try {
            body = subscriber.getBody().toCompletableFuture().join();
        } catch (CompletionException e) {
            throw e.getCause() instanceof IOException error ? error : new IOException(e.getCause());
        }
    }

    private record Info(int statusCode, HttpHeaders headers, HttpClient.Version version) implements ResponseInfo {
    }

    /** Gives everything at once as soon as something is wanted. */
    private static final class Delivery implements Flow.Subscription {
        private final BodySubscriber<?> subscriber;
        private byte[] content;

        Delivery(BodySubscriber<?> subscriber, byte[] content) {
            this.subscriber = subscriber;
            this.content = content;
        }

        @Override
        public synchronized void request(long count) {
            byte[] remaining = content;
            content = null;
            if (remaining != null) {
                if (remaining.length > 0) {
                    subscriber.onNext(List.of(ByteBuffer.wrap(remaining).asReadOnlyBuffer()));
                }
                subscriber.onComplete();
            }
        }

        @Override
        public synchronized void cancel() {
            content = null;
        }
    }

    @Override
    public int statusCode() {
        return received.statusCode();
    }

    @Override
    public HttpRequest request() {
        return request;
    }

    @Override
    public Optional<HttpResponse<T>> previousResponse() {
        return Optional.empty();
    }

    @Override
    public HttpHeaders headers() {
        return received.headers();
    }

    @Override
    public T body() {
        return body;
    }

    @Override
    public Optional<SSLSession> sslSession() {
        return received.sslSession();
    }

    @Override
    public URI uri() {
        return received.uri();
    }

    @Override
    public HttpClient.Version version() {
        return received.version();
    }
}
