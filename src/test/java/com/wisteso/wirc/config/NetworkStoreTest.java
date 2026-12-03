package com.wisteso.wirc.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wisteso.wirc.irc.session.AccountLogin;
import com.wisteso.wirc.irc.session.SessionConfig;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NetworkStoreTest {

    @TempDir
    Path dir;

    private static NetworkSettings libera() {
        return new NetworkSettings(null, null, new NetworkSettings.Server("irc.libera.chat", 6697, true, false),
                "Wisteso", null, null, null, new NetworkSettings.Login(AccountLogin.Method.AUTO, null, "hunter2"),
                true, List.of("#wirc", "##chat"));
    }

    @Test
    void savesAndLoadsNetworks() throws IOException {
        NetworkStore store = new NetworkStore(dir.resolve("sub").resolve("networks.json"));
        assertEquals(List.of(), store.load()); // no file yet

        NetworkSettings original = libera();
        assertNotNull(original.id());
        store.save(List.of(original));
        List<NetworkSettings> loaded = store.load();
        assertEquals(List.of(original), loaded);
        assertTrue(Files.readString(store.file()).contains("\"version\": 1"));
        try (Stream<Path> files = Files.list(store.file().getParent())) {
            assertEquals(List.of(store.file()), files.toList()); // the temporary file is gone
        }
    }

    @Test
    void onlyTheOwnerCanReadTheFile() throws IOException {
        NetworkStore store = new NetworkStore(dir.resolve("networks.json"));
        store.save(List.of(libera()));
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(store.file())));
        } else {
            var acl = Files.getFileAttributeView(store.file(), AclFileAttributeView.class).getAcl();
            assertEquals(1, acl.size());
            assertEquals(Files.getOwner(store.file()), acl.getFirst().principal());
        }
    }

    @Test
    void brokenFileIsSetAsideNotOverwritten() throws IOException {
        Path file = dir.resolve("networks.json");
        Files.writeString(file, "{ this is not json");
        NetworkStore store = new NetworkStore(file);
        IOException e = assertThrows(IOException.class, store::load);
        assertTrue(e.getMessage().contains("networks.json.broken-"), e.getMessage());
        assertFalse(Files.exists(file));
        try (Stream<Path> files = Files.list(dir)) {
            assertEquals(1, files.filter(p -> p.getFileName().toString().startsWith("networks.json.broken-")).count());
        }
    }

    @Test
    void handWrittenFileGetsDefaults() throws IOException {
        Path file = dir.resolve("networks.json");
        Files.writeString(file, """
                { "networks": [ { "server": { "host": "irc.oftc.net", "tls": true }, "nick": "me",
                                  "login": { "password": "pw" } } ] }
                """);
        NetworkSettings s = new NetworkStore(file).load().getFirst();
        assertNotNull(s.id());
        assertEquals(List.of(), s.channels());
        SessionConfig config = s.toSessionConfig();
        assertEquals(6697, config.server().port());
        assertEquals(new AccountLogin("me", "pw", AccountLogin.Method.AUTO), config.login());
    }

    @Test
    void noPasswordMeansNoLogin() {
        NetworkSettings s = new NetworkSettings("x", null, new NetworkSettings.Server("h", 6667, false, false), "me",
                null, null, null, new NetworkSettings.Login(AccountLogin.Method.SASL, "acct", ""), false, null);
        assertNull(s.toSessionConfig().login());
    }
}
