import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public class UpdateTest {
    static void check(boolean value, String reason) {
        if (!value) throw new AssertionError(reason);
    }
    static void put(Path base, String name, String text) throws IOException {
        Path path = base.resolve(name);
        Files.createDirectories(path.getParent());
        Files.writeString(path, text);
    }
    static void fixture(Path live, String version, String role, String defaults) throws Exception {
        put(live, "BUILD.txt", version);
        put(live, role.equals("server") ? "core.jar" : "Spoiled_Milk_Client.jar", "game " + version);
        put(live, "settings.conf", defaults);
        var lines = new ArrayList<String>();
        try (var files = Files.list(live)) {
            for (Path p : files.toList()) lines.add(PrivateLauncher.hash(p) + "  " + p.getFileName());
        }
        Files.write(live.resolve("PACKAGE.sha256"), lines);
    }
    static void exercise(Path base, String role) throws Exception {
        Path feed = base.resolve("releases"), root = base.resolve(role), live = root.resolve("installed");
        String version = "v0.4.0";
        PrivateLauncher launcher = new PrivateLauncher(root, role);
        fixture(live, "v0.3.99", role, "default");
        put(live, "settings.conf", "my setting");
        String data = role.equals("server") ? "inc/sqlite/private_world.db" : "Cache/ip.txt";
        put(live, data, "personal data");
        put(root, "launcher.conf", "auto_update=false\n");
        check(!launcher.automatic(), "independent opt-out");
        Path future = base.resolve("future");
        fixture(future, version, role, "default");
        String asset = "spoiled-milk-private-" + role + ".zip";
        Path release = feed.resolve("download/" + version);
        Files.createDirectories(release);
        try (var archive = new ZipOutputStream(Files.newOutputStream(release.resolve(asset)));
             var files = Files.list(future)) {
            for (Path f : files.toList()) {
                archive.putNextEntry(new ZipEntry("Spoiled Milk Private/" + role + "/installed/" + f.getFileName()));
                Files.copy(f, archive);
                archive.closeEntry();
            }
        }
        put(feed, "latest/download/private-version.txt", version);
        String url = feed.toUri().toString();
        put(release, "SHA256SUMS.txt", "0".repeat(64) + "  " + asset);
        try { launcher.update(url); throw new AssertionError("accepted wrong checksum"); }
        catch (IOException expected) { check(expected.getMessage().contains("checksum"), "checksum failure"); }
        check(Files.readString(live.resolve("BUILD.txt")).equals("v0.3.99"), "failed upgrade preserves version");
        put(release, "SHA256SUMS.txt", PrivateLauncher.hash(release.resolve(asset)) + "  " + asset);
        // Pretend both the owner and this release changed the old setting.
        Path inventory = live.resolve("PACKAGE.sha256");
        String baseline = Files.readString(inventory);
        Files.writeString(inventory, baseline.replaceFirst("[a-f0-9]{64}  settings.conf", "1".repeat(64) + "  settings.conf"));
        try { launcher.update(url); throw new AssertionError("overwrote custom file"); }
        catch (IOException expected) { check(expected.getMessage().contains("overlap"), "conflicting owner edit detected"); }
        Files.writeString(inventory, baseline);
        launcher.update(url);
        check(Files.readString(live.resolve("BUILD.txt")).equals(version), "upgrade installed");
        for (Path install : List.of(live, launcher.previous)) {
            check(Files.readString(install.resolve(data)).equals("personal data"), "retains save or endpoint");
            check(Files.readString(install.resolve("settings.conf")).equals("my setting"), "retains configuration");
        }
        launcher.update(url); // repeat a successful release
        PrivateLauncher.remove(live);
        launcher.recover();
        check(Files.readString(live.resolve("BUILD.txt")).equals("v0.3.99"), "recovers interrupted swap");
        check(!PrivateLauncher.newer("v0.3.99", version), "no automatic downgrade");
        System.out.println("PASS " + role + " update, conflict and checksum fallback, personal data and recovery");
    }
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("private-updater-test");
        try {
            for (String role : List.of("client", "server")) exercise(directory.resolve(role), role);
        } finally { PrivateLauncher.remove(directory); }
    }
}
