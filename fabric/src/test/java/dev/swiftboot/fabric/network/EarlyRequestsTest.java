package dev.swiftboot.fabric.network;

import static dev.swiftboot.TestUtil.check;

import com.sun.net.httpserver.HttpServer;
import java.io.InputStream;
import java.net.Authenticator;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandler;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Starts the "game" twice against a small local server. */
public final class EarlyRequestsTest implements AutoCloseable {
    private final List<String> requested = new CopyOnWriteArrayList<>();
    private final HttpClient client = HttpClient.newHttpClient();
    private final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    private final Path file = Files.createTempFile("swiftboot-requests", ".txt");

    private EarlyRequestsTest() throws Exception {
        server.createContext("/", exchange -> {
            requested.add(exchange.getRequestURI() + " " + exchange.getRequestHeaders().getFirst("User-Agent"));
            byte[] body = exchange.getRequestURI().getPath().equals("/empty") ? new byte[0] : "line 1\nline 2 ä".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("X-Test", "yes");
            if (exchange.getRequestURI().getPath().equals("/login") && exchange.getRequestHeaders().getFirst("Authorization") == null) {
                exchange.getResponseHeaders().add("WWW-Authenticate", "Basic realm=\"test\"");
                exchange.sendResponseHeaders(401, -1);
                exchange.close();
                return;
            }
            exchange.sendResponseHeaders(exchange.getRequestURI().getPath().equals("/missing") ? 404 : 200, body.length == 0 ? -1 : body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    public static void main(String[] arguments) throws Exception {
        try (EarlyRequestsTest test = new EarlyRequestsTest()) {
            test.run();
        }
        System.out.println("OK: mods get the same answers, asked for only once and never with private data");
    }

    private void run() throws Exception {
        start("mods");
        check(everything().equals(everything()), "two requests differ");
        ask("/private?name=player", null, BodyHandlers.ofString());
        ask("/secret", "Authorization", BodyHandlers.ofString());
        check(login() == 200, "the login doesn't work");
        String expected = everything();
        EarlyRequests.finish();

        requested.clear();
        start("mods");
        waitFor(6);
        check(requested.stream().noneMatch(line -> line.startsWith("/private") || line.startsWith("/secret") || line.startsWith("/login")), "repeated a private request: " + requested);
        List<String> early = List.copyOf(requested);
        check(everything().equals(expected), "a different answer");
        check(requested.equals(early), "asked again: " + requested);
        everything();
        check(requested.size() == 12, "used an answer twice: " + requested);
        EarlyRequests.finish();

        requested.clear();
        start("other mods");
        everything();
        check(requested.size() == 6, "used the list of other mods: " + requested);
    }

    private void start(String mods) {
        EarlyRequests.begin(file, mods);
    }

    private void waitFor(int requests) throws InterruptedException {
        for (int i = 0; i < 100 && requested.size() < requests; i++) {
            Thread.sleep(50);
        }
        check(requested.size() == requests, requested.size() + " early requests: " + requested);
    }

    private String everything() throws Exception {
        return ask("/text", null, BodyHandlers.ofString()) + ask("/agent", "User-Agent", BodyHandlers.ofString())
            + ask("/lines", null, BodyHandlers.ofLines()).replaceAll("@\\w+", "") + ask("/missing", null, BodyHandlers.ofString())
            + ask("/empty", null, BodyHandlers.ofString()) + ask("/stream", null, BodyHandlers.ofInputStream());
    }

    private int login() throws Exception {
        HttpClient withLogin = HttpClient.newBuilder().authenticator(new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication("player", "password".toCharArray());
            }
        }).build();
        return EarlyRequests.send(withLogin, HttpRequest.newBuilder(address("/login")).build(), BodyHandlers.ofString()).statusCode();
    }

    private URI address(String path) {
        return URI.create("http://localhost:" + server.getAddress().getPort() + path);
    }

    private String ask(String path, String header, BodyHandler<?> handler) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(address(path));
        var response = EarlyRequests.send(client, (header == null ? request : request.header(header, "test")).build(), handler);
        Object body = response.body();
        String text = body instanceof InputStream stream ? new String(stream.readAllBytes(), StandardCharsets.UTF_8)
            : body instanceof Stream<?> lines ? lines.map(String::valueOf).collect(Collectors.joining("|")) : (String) body;
        return path + response.statusCode() + response.uri() + response.headers().firstValue("X-Test") + text + "\n";
    }

    @Override
    public void close() throws Exception {
        server.stop(0);
        Files.deleteIfExists(file);
    }
}
