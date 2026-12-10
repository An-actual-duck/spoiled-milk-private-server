# Spoiled Milk Private Server

Run RuneScape Classic: Spoiled Milk Edition on your own computer, or host a world for friends. Your world starts fresh and keeps its own accounts, characters and settings.

**[Download the server and client ZIP](https://github.com/An-actual-duck/spoiled-milk-private-server/releases/latest/download/spoiled-milk-private-server.zip)** · **[Download just the private client](https://github.com/An-actual-duck/spoiled-milk-private-server/releases/latest/download/spoiled-milk-private-client.zip)**

## Play on one computer

1. Download the server and client ZIP and extract the entire **Spoiled Milk Private** folder to a writable location. On Windows x64, Java is included. On Linux and macOS, install Java 17 or newer and check that `java -version` reports it.
2. Open **server** and start the server using the launcher for your system. Wait until the console says **Game world is now online**. Keep that window open while playing.
3. Open **client** and launch the game. Choose **Create an account** on the login screen. This creates a character on your own world.
4. When you're done hosting, have everyone log out and let the server finish saving before closing it. Back up the server folder while it is stopped.

| System | In the server folder | In the client folder |
| --- | --- | --- |
| Windows x64 | Double-click **Start Server.cmd** | Double-click **Play Spoiled Milk.cmd** |
| macOS | **Start Server.command** | **Play Spoiled Milk.command** |
| Linux | `sh ./start-server.sh` | `sh ./play-spoiled-milk.sh` |

If your Mac doesn't open a downloaded command file, you can also open Terminal in its folder and use the Linux command above.

## Host for friends

**Host:** Stop the server and open `server/installed/connections.conf` in a text editor. Change `server_bind_address` from `127.0.0.1` to your computer's LAN IPv4 address, such as `192.168.1.50`. Keep `server_port: 43615` or choose a free TCP port. Start the server again and allow incoming connections to that port in your firewall.

**Players:** Download the private client ZIP. Before launching, put the host's address on a single line in `client/installed/Cache/ip.txt` and their port on a single line in `client/installed/Cache/port.txt`. The defaults, `127.0.0.1` and `43615`, connect to a server running on your own PC. The host must also change their client's address if they changed the server's bind address.

For play over the internet, the host needs a reachable public address and a TCP port forwarded to the host PC. Friends outside the LAN use the public address. Friends on the same LAN use the LAN address. Share the client ZIP with players. The host's server folder contains the world's accounts and saves.

## Configure or customize your world

| File | What it controls |
| --- | --- |
| `server/installed/connections.conf` | Bind address, TCP port, server name, login greeting and welcome text |
| `server/installed/myworld.conf` | Gameplay options such as XP, combat and world settings. Edit while stopped and keep a backup. |
| `server/installed/server.args` | Server Java options. The default maximum heap is 2 GB. |
| `server/installed/inc/sqlite/private_world.db` | Accounts and characters. The first launch creates this from the empty seed. |
| `client/installed/Cache/ip.txt` and `port.txt` | Which host this client joins |
| `server/launcher.conf` and `client/launcher.conf` | Independent switches for automatic updates |

### Automatic updates and variant builds

The normal launcher checks this repository for a matching private release at startup. Start the server first after a release, then have players relaunch their clients. The host updates on its next start. Players can keep playing throughout a running session. A failed download or checksum check leaves the installed version available.

To stay on the current version, change this line in `launcher.conf`:

```properties
auto_update=false
```

For a custom build, set this **in both folders** before changing the server or client. Friends joining that build should switch off updates in their clients too. The launcher then starts the installed files without contacting GitHub. Set it back to `true` to resume checks.

Updates carry local settings and saves forward. If both you and a release changed the same shipped file differently, the launcher names the file, defers the update and starts the existing version. Back up your changes, compare the file with the fresh ZIP, and reapply your edits to the new installation. A successful update keeps the installation it replaced in `previous-install` inside that component's folder. It holds the state **at update time**. Restoring that backup also restores saves to that point, so preserve newer saves before doing a rollback. Keep separate backups of important worlds.

## If you can't connect

Check for **Game world is now online** in the server window. Check the address and port in both folders. If the server reports that it can't bind, the selected address must belong to the host machine and the port must be available. If login reports a version mismatch, check that the client and server use the same game release, especially if either has automatic updates disabled.

The [game source and release history](https://github.com/An-actual-duck/open-rsc-spoiled-milk) and [private package build instructions](BUILDING.md) are available for hosts maintaining their own builds. Game and asset license information is included with each component.
