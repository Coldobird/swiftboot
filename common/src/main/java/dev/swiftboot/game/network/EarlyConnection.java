package dev.swiftboot.game.network;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.net.URLConnection;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

/** Connection that starts reading its response before anyone asks for it. */
final class EarlyConnection extends URLConnection {
    // same timeouts (ms) as the mod's own requests
    private static final int TIMEOUT = 900;
    // read ahead at most this much, the rest on demand
    private static final int MAX_READ_AHEAD = 1 << 20;

    private record Response(long length, InputStream content, IOException failure) {
    }

    private final URLConnection connection;
    private final FutureTask<Response> response = new FutureTask<>(this::receive);

    EarlyConnection(URLConnection connection) {
        super(connection.getURL());
        this.connection = connection;
        connection.setConnectTimeout(TIMEOUT);
        connection.setReadTimeout(TIMEOUT);
    }

    void start() {
        Thread thread = new Thread(response, "Swiftboot download");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    public void connect() throws IOException {
        getInputStream();
    }

    @Override
    public long getContentLengthLong() {
        try {
            return response().length;
        } catch (IOException e) {
            return -1;
        }
    }

    @Override
    public InputStream getInputStream() throws IOException {
        Response received = response();
        if (received.failure != null) {
            throw received.failure;
        }
        return received.content;
    }

    private Response receive() {
        long length = connection.getContentLengthLong();
        try {
            InputStream source = connection.getInputStream();
            byte[] start = source.readNBytes(MAX_READ_AHEAD);
            return new Response(length, new SequenceInputStream(new ByteArrayInputStream(start), source), null);
        } catch (IOException e) {
            return new Response(length, null, e);
        }
    }

    private Response response() throws IOException {
        try {
            return response.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        } catch (ExecutionException e) {
            throw new IOException(e.getCause());
        }
    }
}
