import java.io.IOException;
import java.nio.file.*;

public class ConfigTest {
    static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    static void exercise(Path base) throws Exception {
        Path server = base.resolve("server"), client = base.resolve("client");
        Path host = server.resolve("installed"), player = client.resolve("installed");
        String nativeSettings = "server_bind_address: 0.0.0.0\nserver_port: 45000\ndb_type: sqlite\n";
        UpdateTest.put(host, "connections.conf", nativeSettings);
        UpdateTest.put(host, "local.conf", "max_players: 27\n");
        UpdateTest.put(server, "launcher.conf", "auto_update=false\n");
        UpdateTest.put(player, "Cache/ip.txt", "192.168.1.50\n");
        UpdateTest.put(player, "Cache/port.txt", "45200\n");

        PrivateConfig migrated = PrivateConfig.load(client, false);
        check(migrated.automatic && migrated.address.equals("192.168.1.50")
            && migrated.port.equals("45200"), "migrate separate client endpoint");
        PrivateConfig hostConfig = PrivateConfig.load(server, true);
        check(!hostConfig.automatic && hostConfig.settings.get("max_players").equals("27")
            && hostConfig.port.equals("45000"), "import legacy world options");
        Path config = base.resolve("Config.txt");
        String shared = Files.readString(config).replace("client_ip=192.168.1.50", "client_ip=")
            .replace("client_port=45200", "client_port=").replace("port=45000", "port=45454");
        Files.writeString(config, shared);
        PrivateConfig.load(client, false).apply(player);
        check(PrivateLauncher.read(player.resolve("Cache/ip.txt")).equals("127.0.0.1")
            && PrivateLauncher.read(player.resolve("Cache/port.txt")).equals("45454"), "shared endpoint");
        PrivateConfig.load(server, true).apply(host);
        String translated = Files.readString(host.resolve("connections.conf"));
        check(translated.contains("server_port: 45454") && translated.contains("max_players: 27")
            && translated.contains("db_type: sqlite"), "server translation retains advanced settings");
        Path stage = base.resolve("stage");
        UpdateTest.put(host, "connections.defaults", nativeSettings);
        UpdateTest.put(host, "PACKAGE.sha256", PrivateLauncher.hash(host.resolve("connections.defaults")) + "  connections.conf\n"
            + PrivateLauncher.hash(host.resolve("connections.defaults")) + "  connections.defaults\n");
        UpdateTest.put(stage, "connections.conf", nativeSettings + "new_field: yes\n");
        UpdateTest.put(stage, "PACKAGE.sha256", PrivateLauncher.hash(stage.resolve("connections.conf")) + "  connections.conf\n");
        new PrivateLauncher(server, "server").carryLocalFiles(stage);
        PrivateConfig.load(server, true).apply(stage);
        check(Files.readString(stage.resolve("connections.conf")).contains("new_field: yes")
            && Files.readString(stage.resolve("connections.conf")).contains("server_port: 45454")
            && Files.readString(config).equals(shared), "upgrade carries root settings onto new server defaults");
        Files.writeString(config, shared.replace("port=45454", "port=65536"));
        try {
            PrivateConfig.load(server, true).apply(host);
            throw new AssertionError("invalid port accepted");
        } catch (IOException expected) {
            check(expected.getMessage().contains("65535") && expected.getMessage().contains("Config.txt"), "actionable error");
        }
        check(Files.readString(host.resolve("connections.conf")).equals(translated), "bad input leaves game settings intact");
    }

    public static void main(String[] args) throws Exception {
        Path base = Files.createTempDirectory("private-config-test");
        try { exercise(base); }
        finally { PrivateLauncher.remove(base); }
        System.out.println("PASS root config, migration, endpoint overrides, update carry-forward and validation");
    }
}
