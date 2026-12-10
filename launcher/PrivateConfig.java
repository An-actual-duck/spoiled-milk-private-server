import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.StandardCopyOption.*;

/** User-facing configuration shared by the host and its local client. */
final class PrivateConfig {
    static final String NAME = "Config.txt";
    static final Map<String,String> SERVER_KEYS = Map.of(
        "server_bind_address", "ip", "server_port", "port", "server_name", "server_name",
        "server_name_welcome", "login_name", "welcome_text", "welcome_text", "max_players", "max_players");

    final Map<String,String> settings;
    final boolean automatic;
    final String address, port;
    final boolean server;

    private PrivateConfig(Path file, boolean server) throws IOException {
        this.server = server;
        settings = readSettings(file, '=');
        String updateKey = server ? "server_auto_update" : "client_auto_update";
        String updates = required(updateKey);
        if (!updates.equalsIgnoreCase("true") && !updates.equalsIgnoreCase("false"))
            throw new IOException(updateKey + " must be true or false");
        automatic = Boolean.parseBoolean(updates);
        String override = server ? "" : settings.getOrDefault("client_ip", "");
        String ip = override.isEmpty() ? required("ip") : override;
        address = !server && ip.equals("0.0.0.0") ? "127.0.0.1" : ip;
        if (address.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))
            || address.contains("/") || address.contains("#") || (server && address.contains(":")))
            throw new IOException("Enter a host address without a URL or port in the IP setting");
        override = server ? "" : settings.getOrDefault("client_port", "");
        port = positiveNumber(override.isEmpty() ? required("port") : override, 65535, "port");
        if (server) {
            positiveNumber(required("max_players"), Integer.MAX_VALUE, "max_players");
            for (String key : List.of("server_name", "login_name", "welcome_text")) {
                String value = required(key);
                if (value.contains("#") || value.indexOf(':') != value.lastIndexOf(':') || value.endsWith(":") || value.chars().anyMatch(Character::isISOControl))
                    throw new IOException(key + " cannot contain #, multiple colons, a trailing colon, or control characters");
            }
        }
    }

    private String required(String key) throws IOException {
        String value = settings.get(key);
        if (value == null || value.isBlank()) throw new IOException("Missing " + key);
        return value;
    }

    private static String positiveNumber(String value, int max, String name) throws IOException {
        try {
            int n = Integer.parseInt(value);
            if (n > 0 && n <= max) return Integer.toString(n);
        } catch (NumberFormatException ignored) {}
        throw new IOException(name + " must be a whole number from 1 to " + max);
    }

    static Map<String,String> readSettings(Path path, char delimiter) throws IOException {
        Map<String,String> values = new LinkedHashMap<>();
        for (String line : Files.readAllLines(path)) {
            line = line.replaceFirst("^\uFEFF", "").trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) continue;
            int separator = line.indexOf(delimiter);
            if (separator < 1) {
                if (delimiter == '=') throw new IOException("Expected setting=value in " + path);
                continue;
            }
            String key = line.substring(0, separator).trim(), value = line.substring(separator + 1).trim();
            if (delimiter == ':') value = value.split("#", -1)[0].trim();
            if (values.putIfAbsent(key, value) != null && delimiter == '=')
                throw new IOException("Duplicate " + key + " in " + path);
        }
        return values;
    }

    static Path location(Path component) {
        Path parent = component.getParent();
        if (Files.isRegularFile(component.resolve(NAME))) return component.resolve(NAME);
        if (parent != null && Set.of("server","client").contains(component.getFileName().toString())
            && (Files.isRegularFile(parent.resolve(NAME)) || Files.isRegularFile(parent.resolve("START-HERE.md"))
                || Files.isDirectory(parent.resolve("server/installed")) && Files.isDirectory(parent.resolve("client/installed"))))
            return parent.resolve(NAME);
        return component.resolve(NAME);
    }

    static PrivateConfig load(Path component, boolean server) throws IOException {
        Path file = location(component);
        if (!Files.exists(file)) {
            try (FileChannel gate = FileChannel.open(file.resolveSibling(".config-init.lock"),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE); var lock = gate.lock()) {
                if (!Files.exists(file)) {
                    Path base = file.getParent();
                    Path host = base.equals(component) ? (server ? component : null) : base.resolve("server");
                    Path player = base.equals(component) ? (server ? null : component) : base.resolve("client");
                    writeTemplate(file, host, player);
                }
            }
        }
        try { return new PrivateConfig(file, server); }
        catch (IOException invalid) { throw new IOException(file + ": " + invalid.getMessage(), invalid); }
    }

    private static String oldUpdate(Path folder) throws IOException {
        Path path = folder.resolve("launcher.conf");
        return Files.exists(path) ? readSettings(path, '=').getOrDefault("auto_update", "true") : "true";
    }

    static void writeTemplate(Path file, Path host, Path player) throws IOException {
        boolean hasHost = host != null && Files.isDirectory(host.resolve("installed"));
        boolean hasPlayer = player != null && Files.isDirectory(player.resolve("installed"));
        Map<String,String> conn = hasHost ? readSettings(host.resolve("installed/connections.conf"), ':') : Map.of();
        String clientIp = hasPlayer ? Files.readString(player.resolve("installed/Cache/ip.txt")).trim() : "";
        String clientPort = hasPlayer ? Files.readString(player.resolve("installed/Cache/port.txt")).trim() : "";
        String ip = hasHost ? conn.getOrDefault("server_bind_address", "127.0.0.1") : clientIp;
        String port = hasHost ? conn.getOrDefault("server_port", "43615") : clientPort;
        StringBuilder text = new StringBuilder("# Spoiled Milk Private\n# Save your changes and relaunch the affected server or client.\n\n");
        text.append(hasHost ? "# Host IP and TCP port. Use your LAN IPv4 address to host for friends.\n"
            : "# Enter the host IP or hostname and TCP port supplied by your host.\n");
        text.append("ip=").append(ip).append("\nport=").append(port).append('\n');
        if (hasHost) {
            Path profile = host.resolve("installed/local.conf");
            if (!Files.exists(profile)) profile = host.resolve("installed/myworld.conf");
            String limit = conn.get("max_players");
            if (limit == null) limit = readSettings(profile, ':').getOrDefault("max_players", "100");
            text.append("\n# Server name, login screen heading and welcome message\n")
                .append("server_name=").append(conn.getOrDefault("server_name", "Spoiled Milk Private")).append("\nlogin_name=")
                .append(conn.getOrDefault("server_name_welcome", "Spoiled Milk Private")).append("\nwelcome_text=").append(conn.getOrDefault("welcome_text", "Welcome to your private Spoiled Milk world."))
                .append("\nmax_players=").append(limit)
                .append("\n\n# Set false to keep a custom server build offline from the updater.\nserver_auto_update=")
                .append(oldUpdate(host)).append('\n');
        }
        if (hasPlayer) {
            if (hasHost) text.append("\n# Optional client destination. Blank values follow the host settings above.\nclient_ip=")
                .append(clientIp.equals(ip) || (ip.equals("0.0.0.0") && clientIp.equals("127.0.0.1")) ? "" : clientIp)
                .append("\nclient_port=").append(clientPort.equals(port) ? "" : clientPort).append('\n');
            text.append("\n# Set false to keep a custom client build offline from the updater.\nclient_auto_update=")
                .append(oldUpdate(player)).append('\n');
        }
        writeChanged(file, text.toString());
    }

    // Packaging uses the same native-to-friendly translation as an existing installation.
    public static void main(String[] args) throws IOException {
        Path bundle = Path.of(args[0]);
        writeTemplate(bundle.resolve(NAME), args[1].equals("server") ? bundle.resolve("server") : null,
            bundle.resolve("client"));
    }

    private static String nativeKey(String line) {
        int colon = line.indexOf(':');
        return colon < 0 ? "" : line.substring(0, colon).trim();
    }

    static List<String> unmanagedLines(Path path) throws IOException {
        return Files.readAllLines(path).stream().filter(line -> !SERVER_KEYS.containsKey(nativeKey(line))).toList();
    }

    void apply(Path live) throws IOException {
        if (!server) {
            writeChanged(live.resolve("Cache/ip.txt"), address + "\n");
            writeChanged(live.resolve("Cache/port.txt"), port + "\n");
            return;
        }
        Path destination = live.resolve("connections.conf");
        List<String> lines = new ArrayList<>(Files.readAllLines(destination));
        Set<String> missing = new TreeSet<>(SERVER_KEYS.keySet());
        for (int i = 0; i < lines.size(); i++) {
            String key = nativeKey(lines.get(i));
            if (SERVER_KEYS.containsKey(key)) {
                lines.set(i, key + ": " + settings.get(SERVER_KEYS.get(key)));
                missing.remove(key);
            }
        }
        for (String key : missing) lines.add(key + ": " + settings.get(SERVER_KEYS.get(key)));
        writeChanged(destination, String.join("\n", lines) + "\n");
    }

    static void writeChanged(Path destination, String content) throws IOException {
        if (Files.exists(destination) && Files.readString(destination).equals(content)) return;
        Path temp = Files.createTempFile(destination.getParent(), ".config-", ".tmp");
        try {
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            try { Files.move(temp, destination, ATOMIC_MOVE, REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temp, destination, REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temp); }
    }
}
