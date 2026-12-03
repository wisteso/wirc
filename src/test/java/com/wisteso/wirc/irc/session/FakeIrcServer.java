package com.wisteso.wirc.irc.session;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** A scripted IRC server on localhost for session tests: expect what the client sends, send replies. */
final class FakeIrcServer implements AutoCloseable {

    private static final int TIMEOUT_MS = 5_000;

    private final ServerSocket server;
    private Socket client;
    private BufferedReader in;
    private Writer out;

    FakeIrcServer() throws IOException {
        server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        server.setSoTimeout(TIMEOUT_MS);
    }

    String host() {
        return server.getInetAddress().getHostAddress();
    }

    int port() {
        return server.getLocalPort();
    }

    void accept() throws IOException {
        client = server.accept();
        client.setSoTimeout(TIMEOUT_MS);
        in = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
        out = new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8);
    }

    String readLine() throws IOException {
        String line = in.readLine();
        if (line == null) {
            throw new EOFException("client closed the connection");
        }
        return line;
    }

    void expect(String line) throws IOException {
        assertEquals(line, readLine());
    }

    void send(String line) throws IOException {
        out.write(line + "\r\n");
        out.flush();
    }

    void dropClient() throws IOException {
        client.close();
    }

    @Override
    public void close() throws IOException {
        if (client != null) {
            client.close();
        }
        server.close();
    }
}
