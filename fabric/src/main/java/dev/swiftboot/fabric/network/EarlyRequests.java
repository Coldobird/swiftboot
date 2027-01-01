package dev.swiftboot.fabric.network;

import dev.swiftboot.agent.Log;
import dev.swiftboot.early.Background;
import dev.swiftboot.early.CachedList;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Many mods download a small file while they start, for example to look for updates, and the game waits for each one.
 * This downloads those of the last start in the background. Each answer is only used once.
 */
public final class EarlyRequests {
    // afterwards the mod asks itself
    private static final Duration LONGEST_WAIT = Duration.ofSeconds(30);
    private static final String SEPARATOR = "\t";
    private static volatile EarlyRequests current;

    /** @param headers names and values in turn */
    private record Request(HttpClient.Version version, HttpClient.Redirect redirects, URI address, List<String> headers) {
        // anything else could be private or change what the server does
        private static final Set<String> KNOWN_HEADERS = Set.of("user-agent", "accept", "content-type");

        static Request of(HttpClient client, HttpRequest request) {
            return new Request(request.version().orElse(client.version()), client.followRedirects(), request.uri(), request.headers().map().entrySet().stream()
                .flatMap(header -> header.getValue().stream().flatMap(value -> Stream.of(header.getKey(), value))).toList());
        }

        static Request parse(String line) {
            String[] parts = line.split(SEPARATOR, -1);
            return new Request(HttpClient.Version.valueOf(parts[0]), HttpClient.Redirect.valueOf(parts[1]), URI.create(parts[2]), Arrays.stream(parts).skip(3).toList());
        }

        String line() {
            return version + SEPARATOR + redirects + SEPARATOR + address + headers.stream().map(part -> SEPARATOR + part).collect(Collectors.joining());
        }

        boolean canRepeat() {
            for (int i = 0; i < headers.size(); i += 2) {
                if (!KNOWN_HEADERS.contains(headers.get(i).toLowerCase(Locale.ROOT))) {
                    return false;
                }
            }
            return address.getRawQuery() == null && address.getRawUserInfo() == null
                && headers.stream().noneMatch(part -> part.contains(SEPARATOR) || part.contains("\n"));
        }

        HttpRequest build() {
            HttpRequest.Builder request = HttpRequest.newBuilder(address).version(version).timeout(LONGEST_WAIT);
            return (headers.isEmpty() ? request : request.headers(headers.toArray(String[]::new))).build();
        }
    }

    private final CachedList file;
    private final Map<Request, CompletableFuture<HttpResponse<byte[]>>> running = new ConcurrentHashMap<>();
    private final Set<String> used = new ConcurrentSkipListSet<>();
    private volatile boolean finished;

    private EarlyRequests(CachedList file) {
        this.file = file;
    }

    /** @param mods the files of the last start are only used if this is the same */
    public static void begin(Path file, String mods) {
        EarlyRequests requests = new EarlyRequests(new CachedList(file, () -> mods));
        current = requests;
        Background.start("requests", requests::start);
    }

    private void start() {
        Map<HttpClient.Redirect, HttpClient> clients = new HashMap<>();
        List<String> lines = file.read();
        try {
            // finish writes it again, unless one of the answers stops the game from starting
            file.delete();
        } catch (IOException e) {
            Log.problem("Could not delete the list of downloads", e);
            return;
        }
        lines.stream().map(Request::parse).forEach(request -> running.put(request,
            clients.computeIfAbsent(request.redirects, redirects -> HttpClient.newBuilder().followRedirects(redirects).build())
                .sendAsync(request.build(), HttpResponse.BodyHandlers.ofByteArray())));
    }

    /** Replaces {@link HttpClient#send} in mods. */
    public static <T> HttpResponse<T> send(HttpClient client, HttpRequest request, HttpResponse.BodyHandler<T> handler)
        throws IOException, InterruptedException {
        EarlyRequests requests = current;
        if (requests == null || requests.finished || !request.method().equals("GET") || hasBody(request) || isPersonal(client)) {
            return client.send(request, handler);
        }
        Request key = Request.of(client, request);
        if (key.canRepeat()) {
            requests.used.add(key.line());
        }
        CompletableFuture<HttpResponse<byte[]>> early = requests.running.remove(key);
        if (early == null) {
            return client.send(request, handler);
        }
        HttpResponse<byte[]> received;
        try {
            received = early.get(request.timeout().or(client::connectTimeout).orElse(LONGEST_WAIT).toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            if (request.timeout().isPresent()) {
                throw new HttpTimeoutException("request timed out");
            }
            return client.send(request, handler);
        } catch (ExecutionException e) {
            // the mod's client can have certificates of its own
            return client.send(request, handler);
        }
        return new ReceivedResponse<>(request, received, handler);
    }

    private static boolean hasBody(HttpRequest request) {
        return request.bodyPublisher().isPresent() && request.bodyPublisher().get().contentLength() != 0;
    }

    // it adds a login or cookies itself, or takes another way
    private static boolean isPersonal(HttpClient client) {
        return client.authenticator().isPresent() || client.cookieHandler().isPresent() || client.proxy().isPresent();
    }

    /** What the player does later isn't part of the start. */
    public static void finish() {
        EarlyRequests requests = current;
        if (requests == null) {
            return;
        }
        requests.finished = true;
        requests.running.clear();
        try {
            requests.file.write(requests.used);
        } catch (IOException e) {
            Log.problem("Could not save the list of downloads", e);
        }
    }
}
