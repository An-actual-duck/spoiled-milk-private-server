import java.io.*;
import java.net.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.regex.*;
import java.util.stream.Stream;
import java.util.zip.*;
import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;

/** Launch-time updates for a single, self-contained private installation. Java 17. */
public final class PrivateLauncher {
    static final String FEED = "https://github.com/An-actual-duck/spoiled-milk-private-server/releases/";
    static final boolean WINDOWS = File.separatorChar == '\\';
    static final Pattern VERSION = Pattern.compile("v[0-9]{1,8}(?:\\.[0-9]{1,8}){2,3}");
    final Path root, live, previous;
    final boolean server;
    final String role;

    PrivateLauncher(Path root, String role) {
        if (!Set.of("server", "client").contains(role)) throw new IllegalArgumentException("Unknown component");
        this.role = role;
        this.server = role.equals("server");
        this.root = root.toAbsolutePath();
        this.live = root.resolve("installed");
        this.previous = root.resolve("previous-install");
    }

    static String read(Path path) throws IOException { return Files.readString(path).trim(); }

    static boolean newer(String next, String current) throws IOException {
        if (!VERSION.matcher(next).matches() || !VERSION.matcher(current).matches())
            throw new IOException("Unrecognized private release version");
        String[] a = next.substring(1).split("\\."), b = current.substring(1).split("\\.");
        for (int i = 0; i < 4; i++) {
            int diff = (i < a.length ? Integer.parseInt(a[i]) : 0) - (i < b.length ? Integer.parseInt(b[i]) : 0);
            if (diff != 0) return diff > 0;
        }
        return false;
    }

    static InputStream download(String url) throws IOException {
        URLConnection c = new URL(url).openConnection();
        c.setConnectTimeout(6000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "Spoiled-Milk-Private-Launcher");
        return new BufferedInputStream(c.getInputStream());
    }

    static String smallFile(String url) throws IOException {
        try (InputStream in = download(url)) {
            byte[] bytes = in.readNBytes(8193);
            if (bytes.length > 8192) throw new IOException("Unexpected release metadata size");
            return new String(bytes, StandardCharsets.UTF_8).trim();
        }
    }

    static String hash(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new DigestInputStream(Files.newInputStream(path), digest)) {
            in.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    static void remove(Path directory) throws IOException {
        if (!Files.exists(directory)) return;
        try (Stream<Path> files = Files.walk(directory)) {
            for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
        }
    }

    static Map<String,String> hashes(Path file) throws IOException {
        Map<String,String> result = new HashMap<>();
        for (String line : Files.readAllLines(file)) {
            if (!line.matches("[0-9a-f]{64}  .+")) throw new IOException("Invalid package inventory");
            result.put(line.substring(66), line.substring(0, 64));
        }
        return result;
    }

    void unpack(Path archive, Path stage) throws IOException {
        String prefix = "Spoiled Milk Private/" + role + "/";
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements();) {
                ZipEntry e = entries.nextElement();
                if (e.isDirectory() || !e.getName().startsWith(prefix)) continue;
                String name = e.getName().substring(prefix.length());
                if (name.startsWith("installed/")) name = name.substring(10);
                else if (!(WINDOWS && name.startsWith("runtime/"))) continue;
                Path out = stage.resolve(name).normalize();
                if (!out.startsWith(stage) || name.contains("\\") || name.contains(":") || name.startsWith("/"))
                    throw new IOException("Invalid path in package");
                Files.createDirectories(out.getParent());
                try (InputStream in = zip.getInputStream(e)) { Files.copy(in, out); }
            }
        }
    }

    // Keep local additions (including saves) and edits. An upstream/local conflict
    // leaves the old world usable, with the original configuration still intact.
    void carryLocalFiles(Path stage) throws Exception {
        Map<String,String> old = hashes(live.resolve("PACKAGE.sha256"));
        Map<String,String> next = hashes(stage.resolve("PACKAGE.sha256"));
        try (Stream<Path> files = Files.walk(live)) {
            for (Path from : (Iterable<Path>) files::iterator) {
                String name = live.relativize(from).toString().replace(File.separatorChar, '/');
                if (name.isEmpty() || name.equals("PACKAGE.sha256") || name.startsWith("runtime/")) continue;
                if (Files.isSymbolicLink(from)) throw new IOException("Local symbolic link needs manual update: " + name);
                if (Files.isDirectory(from)) continue;
                Path to = stage.resolve(name);
                if (Files.isRegularFile(PrivateConfig.location(root)) && Files.isRegularFile(to)) {
                    if (!server && Set.of("Cache/ip.txt", "Cache/port.txt").contains(name)) continue;
                    if (server && name.equals("connections.conf")) {
                        Path baseline = live.resolve("connections.defaults");
                        if (PrivateConfig.unmanagedLines(from).equals(PrivateConfig.unmanagedLines(
                                Files.exists(baseline) ? baseline : to))) continue;
                    }
                }
                String before = old.get(name), after = next.get(name);
                if (before != null && hash(from).equals(before)) continue;
                if (!Objects.equals(before, after) && (after == null || !after.equals(hash(from))))
                    throw new IOException("Local and release edits overlap in " + name + ". See the README.");
                Files.createDirectories(to.getParent());
                Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
            }
        }
        for (String name : old.keySet()) {
            if (!Files.exists(live.resolve(name)) && next.containsKey(name)) {
                if (!old.get(name).equals(next.get(name))) throw new IOException("Release changed locally removed file " + name);
                Files.deleteIfExists(stage.resolve(name));
            }
        }
    }

    void recover() throws IOException {
        if (!Files.isDirectory(live) && Files.isDirectory(previous)) Files.move(previous, live, ATOMIC_MOVE);
        if (!Files.isDirectory(live)) throw new IOException("Missing installed folder. Extract the complete ZIP.");
    }

    void update(String feed) throws Exception {
        String current = read(live.resolve("BUILD.txt"));
        String version = smallFile(feed + "latest/download/private-version.txt");
        if (!newer(version, current)) return;
        String asset = "spoiled-milk-private-" + role + ".zip";
        String base = feed + "download/" + version + "/";
        Matcher checksum = Pattern.compile("(?m)^([0-9a-f]{64})  " + Pattern.quote(asset) + "$")
            .matcher(smallFile(base + "SHA256SUMS.txt"));
        if (!checksum.find()) throw new IOException("Missing checksum for " + asset);
        System.out.println("Preparing private " + role + " update " + current + " -> " + version);
        Path work = Files.createTempDirectory(root, ".update-");
        try {
            Path archive = work.resolve("download.zip"), stage = Files.createDirectory(work.resolve("staged"));
            try (InputStream in = download(base + asset)) { Files.copy(in, archive); }
            if (!hash(archive).equals(checksum.group(1))) throw new IOException("Download checksum mismatch");
            unpack(archive, stage);
            if (!read(stage.resolve("BUILD.txt")).equals(version) || !Files.isRegularFile(stage.resolve(server ? "core.jar" : "Spoiled_Milk_Client.jar")))
                throw new IOException("Release payload is incomplete");
            carryLocalFiles(stage);
            remove(previous);
            Files.move(live, previous, ATOMIC_MOVE);
            try {
                Files.move(stage, live, ATOMIC_MOVE);
            } catch (IOException failure) {
                recover();
                throw failure;
            }
            System.out.println("Updated. Previous installation saved in " + previous);
        } finally {
            remove(work);
        }
    }

    int run() throws Exception {
        // The lock covers save copying and the lifetime of the game process.
        try (FileChannel channel = FileChannel.open(root.resolve(".launch.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock lock = channel.tryLock()) {
            if (lock == null) throw new IOException("This copy of the " + role + " is already running.");
            Path pidFile = root.resolve(".game.pid");
            if (Files.exists(pidFile) && ProcessHandle.of(Long.parseLong(read(pidFile))).map(ProcessHandle::isAlive).orElse(false))
                throw new IOException("The previous game process is still running.");
            recover();
            PrivateConfig config = PrivateConfig.load(root, server);
            if (config.automatic) {
                try { update(FEED); }
                catch (Exception e) {
                    recover();
                    System.err.println("Update deferred: " + e.getMessage() + ". Starting the installed version.");
                }
            }
            config.apply(live);
            Path java = Path.of(System.getProperty("java.home"), "bin", WINDOWS ? "java.exe" : "java");
            if (WINDOWS && Files.exists(live.resolve("runtime/bin/java.exe"))) java = live.resolve("runtime/bin/java.exe");
            List<String> command = new ArrayList<>(List.of(java.toString()));
            if (server) {
                Path save = live.resolve("inc/sqlite/private_world.db");
                if (!Files.exists(save)) {
                    Path temp = Files.createTempFile(save.getParent(), ".new-world-", ".db");
                    try {
                        Files.copy(save.resolveSibling("myworld_seed.db"), temp, StandardCopyOption.REPLACE_EXISTING);
                        Files.move(temp, save, ATOMIC_MOVE);
                    } finally { Files.deleteIfExists(temp); }
                }
                command.addAll(List.of("@server.args", "-cp", String.join(File.pathSeparator,
                    "lib/*", "core-gameplay-overlay.jar", "core.jar"), "com.openrsc.server.Server", "myworld.conf"));
            } else {
                command.add("@client.args");
            }
            Process child = new ProcessBuilder(command).directory(live.toFile()).inheritIO().start();
            Files.writeString(pidFile, Long.toString(child.pid()));
            int result = child.waitFor();
            Files.delete(pidFile);
            return result;
        }
    }

    public static void main(String[] args) {
        try { System.exit(new PrivateLauncher(Path.of("").toAbsolutePath(), args[0]).run()); }
        catch (Exception e) { System.err.println("Could not launch: " + e.getMessage()); System.exit(1); }
    }
}
