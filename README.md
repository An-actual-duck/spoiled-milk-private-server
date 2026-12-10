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

**Seeing the old six-button toolbar and blue chat tabs?** Close the client and reopen it with the launcher listed above for your system. Opening `installed/Spoiled_Milk_Client.jar` directly skips the settings that enable the updated interface. You can check before signing in: the updated login screen says **Create Account** and **Log In**. Once in game, the toolbar has separate Magic, Cleric, Prayer and Summoning buttons.

## Host for friends

**Host.** Open **Config.txt** at the top of the extracted folder, alongside **server** and **client**. Change `ip` to the host PC's LAN IPv4 address and choose a free TCP `port`. For example:

```properties
ip=192.168.1.50
port=43615
```

Save the file and start the server. Allow incoming connections to that port in the host firewall. Your bundled client automatically uses the same address and port.

**Players.** Download and extract the **private client ZIP**. Open its **Config.txt**, enter the address and port your host gives you, save, and launch the client. For internet play, the host needs a reachable public address and a TCP port forwarded to the host PC. Players outside the LAN use that public address. Share the client download with friends. The server folder contains your accounts and saves.

## Configure your world

Edit **Config.txt** with a text editor. Changes take effect the next time you start the affected server or client. For solo play the defaults work as shipped.

| Setting | What it does |
| --- | --- |
| `ip`, `port` | Host address and TCP port. Defaults to `127.0.0.1` and `43615` for play on one PC. In the client-only download, enter the server you want to join. |
| `server_name`, `login_name`, `welcome_text` | World name, welcome heading and welcome text supplied to the game client. |
| `max_players` | Maximum simultaneous players on the server. |
| `server_auto_update`, `client_auto_update` | Independently enable or disable launch-time updates. Both default to `true`. |
| `client_ip`, `client_port` | Optional overrides for the host's bundled client. Leave blank to follow `ip` and `port`. When the server binds to all interfaces with `0.0.0.0`, the local client connects to `127.0.0.1`. |

The client-only ZIP needs just three settings: `ip`, `port` and `client_auto_update`. Both launchers translate the root settings into the game's native formats. Use **Config.txt** for the settings above. Advanced gameplay options remain in `server/installed/myworld.conf`, Java options in `server/installed/server.args`, and accounts and characters in `server/installed/inc/sqlite/private_world.db`.

### Automatic updates and variant builds

The launcher checks this repository for a matching private release at startup. Start the server first after a release, then have players relaunch their clients. A failed download or checksum check leaves the installed version available.

For a custom build, set these options in **Config.txt** before modifying the game:

```properties
server_auto_update=false
client_auto_update=false
```

Friends joining that build should set `client_auto_update=false` in their own **Config.txt**. The affected launcher starts the installed version without contacting GitHub. Set the option back to `true` to resume checks.

**Upgrading an existing v0.3.41 installation.** That version updates game files only. Close the private server and client. Download the [updated private-launcher.jar](https://github.com/An-actual-duck/spoiled-milk-private-server/releases/latest/download/private-launcher.jar) and replace the file of that name inside both **server** and **client** (players need only **client**). Start either launcher. It creates **Config.txt** using your existing settings, including disabled updates and any separate client destination. Keep the existing installation and save database in place.

Updates carry local settings and saves forward. If both you and a release changed the same shipped file differently, the launcher names the file, defers the update and starts the existing version. Back up your changes, compare the file with the fresh ZIP, and reapply your edits to the new installation. A successful update keeps the installation it replaced in `previous-install` inside that component's folder. It holds the state **at update time**. Restoring that backup also restores saves to that point, so preserve newer saves before doing a rollback. Keep separate backups of important worlds.

## If you can't connect

**Hosting from the Core source repository?** If the client says **World Streaming is unavailable** at login, update Core and restart your private world using the updated `scripts/private-server/server.bat` or `server.sh`. Older Core launchers could accept a direct JAR login while declining the streaming connection used by **Play Spoiled Milk**. The client ZIP defaults work on the host PC. [Core private server setup guide](https://github.com/An-actual-duck/open-rsc-spoiled-milk/blob/main/docs/hosting/private-server-setup-guide.md)

Check for **Game world is now online** in the server window. Check the address and port in the host’s and player’s respective **Config.txt** files. If the server reports that it can't bind, the selected address must belong to the host machine and the port must be available. If login reports a version mismatch, check that the client and server use the same game release, especially if either has automatic updates disabled.

The [game source and release history](https://github.com/An-actual-duck/open-rsc-spoiled-milk) and [private package build instructions](BUILDING.md) are available for hosts maintaining their own builds. Game and asset license information is included with each component.
