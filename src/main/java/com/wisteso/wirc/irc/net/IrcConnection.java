package com.wisteso.wirc.irc.net;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * A raw line-based connection to an IRC server, plain or TLS. Knows nothing about IRC beyond
 * "lines end in CR LF" and keeping the connection alive.
 * <p>
 * {@link #open()} blocks while connecting; after that, a reader thread delivers each received line to
 * the {@link Listener} and a writer thread sends queued lines, paced by {@link FloodControl}.
 * Both are virtual threads.
 */
public final class IrcConnection {

    public interface Listener {

        /** Called on the reader thread for every non-empty line received. */
        void onLine(String line);

        /**
         * Called once when an opened connection ends. {@code error} is null if we ended it
         * ({@link #close()} or {@link #quit(String)}), otherwise it says what went wrong.
         */
        void onClosed(Exception error);
    }

    static final int MAX_LINE_BYTES = 16 * 1024;
    private static final int CONNECT_TIMEOUT_MS = 20_000;
    private static final int READ_TIMEOUT_MS = 120_000;
    private static final Duration QUIT_GRACE = Duration.ofSeconds(2);
    private static final byte[] CRLF = {'\r', '\n'};

    private record Outgoing(String line, boolean throttled, boolean closeAfter) {
    }

    private final ServerAddress address;
    private final FloodControl flood;
    private final Listener listener;
    private final int readTimeoutMs;
    private final LinkedBlockingDeque<Outgoing> queue = new LinkedBlockingDeque<>();
    private final AtomicBoolean finished = new AtomicBoolean();
    private volatile boolean closeRequested;
    private volatile Socket socket;
    private volatile Thread writerThread;

    public IrcConnection(ServerAddress address, FloodControl flood, Listener listener) {
        this(address, flood, listener, READ_TIMEOUT_MS);
    }

    IrcConnection(ServerAddress address, FloodControl flood, Listener listener, int readTimeoutMs) {
        this.address = address;
        this.flood = flood;
        this.listener = listener;
        this.readTimeoutMs = readTimeoutMs;
    }

    public ServerAddress address() {
        return address;
    }

    /** Connects (and does the TLS handshake), then starts the reader and writer. Blocks; don't call on the EDT. */
    public void open() throws IOException {
        Socket plain = new Socket();
        socket = plain;
        try {
            plain.connect(new InetSocketAddress(address.host(), address.port()), CONNECT_TIMEOUT_MS);
            plain.setSoTimeout(readTimeoutMs);
            plain.setKeepAlive(true);
            socket = address.tls() ? startTls(plain) : plain;
            if (closeRequested) {
                throw new SocketException("Connection closed");
            }
        } catch (IOException | RuntimeException e) {
            closeSocket();
            throw e;
        }
        writerThread = Thread.ofVirtual().name("irc-writer " + address.host()).start(this::writeLoop);
        Thread.ofVirtual().name("irc-reader " + address.host()).start(this::readLoop);
    }

    /** Queues a line, paced by flood control. */
    public void send(String line) {
        enqueue(new Outgoing(checkLine(line), true, false), false);
    }

    /** Queues a line without flood pacing, keeping its order (used during registration). */
    public void sendUnthrottled(String line) {
        enqueue(new Outgoing(checkLine(line), false, false), false);
    }

    /** Sends a line ahead of everything queued, without pacing (e.g. PONG). */
    public void sendFirst(String line) {
        enqueue(new Outgoing(checkLine(line), false, false), true);
    }

    /** Sends a QUIT line ahead of everything queued, then closes; the server gets a moment to close first. */
    public void quit(String quitLine) {
        closeRequested = true;
        enqueue(new Outgoing(checkLine(quitLine), false, true), true);
        Thread.ofVirtual().name("irc-quit " + address.host()).start(() -> {
            try {
                Thread.sleep(QUIT_GRACE);
            } catch (InterruptedException ignored) {
                // close now
            }
            closeSocket();
        });
    }

    /** Closes immediately, without saying goodbye. Safe to call at any time, also while {@link #open()} runs. */
    public void close() {
        closeRequested = true;
        closeSocket();
        Thread writer = writerThread;
        if (writer != null) {
            writer.interrupt();
        }
    }

    static String checkLine(String line) {
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\r' || c == '\n' || c == '\0') {
                throw new IllegalArgumentException("IRC lines cannot contain CR, LF or NUL");
            }
        }
        return line;
    }

    private void enqueue(Outgoing outgoing, boolean first) {
        if (first) {
            queue.offerFirst(outgoing);
        } else {
            queue.offerLast(outgoing);
        }
    }

    private Socket startTls(Socket plain) throws IOException {
        SSLSocketFactory factory = address.acceptInvalidCertificates()
                ? trustAllFactory()
                : (SSLSocketFactory) SSLSocketFactory.getDefault();
        SSLSocket ssl = (SSLSocket) factory.createSocket(plain, address.host(), address.port(), true);
        if (!address.acceptInvalidCertificates()) {
            SSLParameters params = ssl.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS"); // check the certificate matches the host name
            ssl.setSSLParameters(params);
        }
        ssl.startHandshake();
        return ssl;
    }

    private static SSLSocketFactory trustAllFactory() throws IOException {
        TrustManager trustAll = new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
        try {
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[] {trustAll}, null);
            return context.getSocketFactory();
        } catch (GeneralSecurityException e) {
            throw new IOException("TLS is unavailable: " + e.getMessage(), e);
        }
    }

    private void readLoop() {
        Exception error = null;
        try {
            InputStream in = new BufferedInputStream(socket.getInputStream());
            LineDecoder decoder = new LineDecoder();
            byte[] buffer = new byte[MAX_LINE_BYTES];
            int length = 0;
            boolean overflow = false;
            boolean pingSent = false;
            while (true) {
                int b;
                try {
                    b = in.read();
                } catch (SocketTimeoutException e) {
                    // Quiet for a while: check the server is still there, give up if it stays quiet.
                    if (pingSent) {
                        throw new SocketTimeoutException("Ping timeout: no reply from the server");
                    }
                    pingSent = true;
                    sendFirst("PING :wirc");
                    continue;
                }
                if (b < 0) {
                    if (!closeRequested) {
                        error = new EOFException("The server closed the connection");
                    }
                    break;
                }
                pingSent = false;
                if (b == '\n') {
                    if (!overflow) {
                        deliver(decoder, buffer, length);
                    }
                    length = 0;
                    overflow = false;
                } else if (length < buffer.length) {
                    buffer[length++] = (byte) b;
                } else {
                    overflow = true; // absurdly long line: drop it
                }
            }
        } catch (IOException e) {
            error = e;
        }
        finish(error);
    }

    private void deliver(LineDecoder decoder, byte[] buffer, int length) {
        if (length > 0 && buffer[length - 1] == '\r') {
            length--;
        }
        if (length == 0) {
            return;
        }
        String line = decoder.decode(buffer, length);
        try {
            listener.onLine(line);
        } catch (RuntimeException e) {
            // A bug handling one line must not take the whole connection down.
            System.err.println("wIRC: error handling line: " + line);
            e.printStackTrace();
        }
    }

    private void writeLoop() {
        try {
            OutputStream out = new BufferedOutputStream(socket.getOutputStream());
            while (true) {
                Outgoing outgoing = queue.take();
                if (outgoing.throttled()) {
                    long wait = flood.reserve();
                    if (wait > 0) {
                        TimeUnit.NANOSECONDS.sleep(wait);
                    }
                }
                out.write(outgoing.line().getBytes(StandardCharsets.UTF_8));
                out.write(CRLF);
                out.flush();
                if (outgoing.closeAfter()) {
                    return;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            closeSocket(); // the reader notices and reports the error
        }
    }

    private void finish(Exception error) {
        if (!finished.compareAndSet(false, true)) {
            return;
        }
        closeSocket();
        Thread writer = writerThread;
        if (writer != null) {
            writer.interrupt();
        }
        listener.onClosed(closeRequested ? null : error);
    }

    private void closeSocket() {
        Socket s = socket;
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
                // already closed
            }
        }
    }
}
