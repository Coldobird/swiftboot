package dev.swiftboot.game.network;

import static dev.swiftboot.TestUtil.check;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

public final class EarlyDownloadsTest {
    private static final int SERVER_DELAY = 300;

    private final Map<String, Integer> requests = new ConcurrentHashMap<>();
    private final Map<String, byte[]> files = Map.of("/versions", "§e1.0\n26\n".getBytes(StandardCharsets.UTF_8), "/large", large());
    private final HttpServer server;

    private EarlyDownloadsTest() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool(task -> {
            Thread thread = new Thread(task);
            thread.setDaemon(true);
            return thread;
        }));
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            requests.merge(path, 1, Integer::sum);
            pause(SERVER_DELAY);
            byte[] content = files.get(path);
            exchange.sendResponseHeaders(content == null ? 404 : 200, content == null ? -1 : content.length);
            if (content != null) {
                exchange.getResponseBody().write(content);
            }
            exchange.close();
        });
        server.start();
    }

    public static void main(String[] args) throws Exception {
        EarlyDownloadsTest test = new EarlyDownloadsTest();
        try {
            test.sameAnswersSooner();
            test.sameErrors();
            test.otherAddress();
        } finally {
            test.server.stop(0);
        }
        System.out.println("EarlyDownloadsTest: answers, errors and other addresses");
    }

    private void sameAnswersSooner() throws Exception {
        List<URL> addresses = List.of(address("/versions"), address("/large"));
        EarlyDownloads downloads = new EarlyDownloads(texts(addresses));
        downloads.start();
        downloads.start();
        pause(3 * SERVER_DELAY);
        long begin = System.nanoTime();
        for (URL address : addresses) {
            checkContent(address, downloads.open(address));
        }
        long millis = (System.nanoTime() - begin) / 1_000_000;
        check(millis < SERVER_DELAY, "took " + millis + " ms");
        check(requests.values().stream().allMatch(count -> count == 1), "requested more than once: " + requests);
        checkContent(addresses.get(0), downloads.open(addresses.get(0)));
        check(requests.get("/versions") == 2, "a second request must reach the server");

        // start() not called, e.g. because the player turned off internet access
        requests.clear();
        new EarlyDownloads(texts(addresses));
        pause(SERVER_DELAY);
        check(requests.isEmpty(), "sent without start(): " + requests);
    }

    private void sameErrors() throws Exception {
        URL missing = address("/missing");
        URL unreachable = new URL("http://127.0.0.1:1/file");
        EarlyDownloads downloads = new EarlyDownloads(texts(List.of(missing, unreachable)));
        downloads.start();
        for (URL address : List.of(missing, unreachable)) {
            URLConnection early = downloads.open(address);
            URLConnection usual = address.openConnection();
            usual.setConnectTimeout(900);
            usual.setReadTimeout(900);
            check(early.getContentLengthLong() == usual.getContentLengthLong(), "length of " + address);
            check(failure(early).equals(failure(usual)), "error of " + address + ": " + failure(early));
        }
    }

    // a newer version of the mod might request another file
    private void otherAddress() throws Exception {
        EarlyDownloads downloads = new EarlyDownloads(texts(List.of(address("/versions"))));
        downloads.start();
        URL other = address("/large");
        checkContent(other, downloads.open(other));
    }

    private static List<String> texts(List<URL> addresses) {
        return addresses.stream().map(URL::toString).toList();
    }

    private void checkContent(URL address, URLConnection connection) throws IOException {
        byte[] expected = files.get(address.getPath());
        check(connection.getContentLengthLong() == expected.length, "length of " + address);
        check(Arrays.equals(connection.getInputStream().readAllBytes(), expected), "content of " + address);
    }

    private static String failure(URLConnection connection) {
        try {
            connection.getInputStream();
            return "none";
        } catch (IOException error) {
            return error.toString();
        }
    }

    private URL address(String path) throws IOException {
        return new URL("http://127.0.0.1:" + server.getAddress().getPort() + path);
    }

    // more than EarlyConnection reads ahead
    private static byte[] large() {
        byte[] content = new byte[3_000_000];
        for (int i = 0; i < content.length; i++) {
            content[i] = (byte) (i * 31 >> 3);
        }
        return content;
    }

    private static void pause(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
