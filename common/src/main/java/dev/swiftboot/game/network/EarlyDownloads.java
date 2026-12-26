package dev.swiftboot.game.network;

import java.io.IOException;
import java.net.URL;
import java.net.URLConnection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Downloads small files before a mod asks for them. The mod gets the same response or error, just without the wait.
 */
public final class EarlyDownloads {
    private final List<String> addresses;
    private final Map<String, EarlyConnection> running = new ConcurrentHashMap<>();
    private boolean started;

    public EarlyDownloads(List<String> addresses) {
        this.addresses = addresses;
    }

    public synchronized void start() {
        if (started) {
            return;
        }
        started = true;
        for (String address : addresses) {
            try {
                EarlyConnection connection = new EarlyConnection(new URL(address).openConnection());
                running.put(address, connection);
                connection.start();
            } catch (IOException e) {
                // the mod will do the request itself
            }
        }
    }

    /** Replaces {@link URL#openConnection()}. */
    public URLConnection open(URL url) throws IOException {
        EarlyConnection connection = running.remove(url.toString());
        return connection == null ? url.openConnection() : connection;
    }
}
