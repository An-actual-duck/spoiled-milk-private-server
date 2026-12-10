"""Start only an isolated Linux server from the finished archive and verify save retention."""
import os
from pathlib import Path
import signal
import socket
import sqlite3
import subprocess
import sys
import tempfile
import time
import zipfile


def run_server(folder, port):
    log = folder / "smoke.log"
    with log.open("w") as output:
        process = subprocess.Popen(["sh", "start-server.sh"], cwd=folder, stdout=output,
                                   stderr=subprocess.STDOUT, start_new_session=True)
        try:
            for _ in range(240):
                if f"Game world is now online on 127.0.0.1:{port}" in log.read_text(errors="replace"):
                    with socket.create_connection(("127.0.0.1", port), timeout=2):
                        return
                if process.poll() is not None:
                    break
                time.sleep(.25)
            raise RuntimeError(log.read_text(errors="replace")[-4000:])
        finally:
            if process.poll() is None:
                os.killpg(process.pid, signal.SIGTERM)
            process.wait(timeout=20)


def check(dist):
    with tempfile.TemporaryDirectory() as tmp:
        with zipfile.ZipFile(dist / "spoiled-milk-private-server.zip") as package:
            assert package.testzip() is None
            package.extractall(tmp)
        root = Path(tmp) / "Spoiled Milk Private"
        server = root / "server"
        with zipfile.ZipFile(dist / "spoiled-milk-private-client.zip") as client:
            assert not any("/server/" in n.split("client/", 1)[0] for n in client.namelist())
            assert client.testzip() is None
            assert "Spoiled Milk Private/Config.txt" in client.namelist()
            for item in client.infolist():
                if item.filename == "Spoiled Milk Private/Config.txt":
                    keys = {line.split("=", 1)[0] for line in client.read(item).decode().splitlines()
                            if line and not line.startswith("#")}
                    assert keys == {"ip", "port", "client_auto_update"}
                    continue
                assert client.read(item) == (Path(tmp) / item.filename).read_bytes()
        config = root / "Config.txt"
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            port = sock.getsockname()[1]
        config.write_text(config.read_text().replace("port=43615", f"port={port}")
                          .replace("server_auto_update=true", "server_auto_update=false")
                          .replace("max_players=100", "max_players=12"))
        save = server / "installed/inc/sqlite/private_world.db"
        assert not save.exists()
        run_server(server, port)
        assert "max_players: 12" in (server / "installed/connections.conf").read_text().splitlines()
        with sqlite3.connect(save) as db:
            assert db.execute("select count(*) from players").fetchone() == (0,)
            db.execute("create table private_update_test(value)")
            db.execute("insert into private_update_test values (42)")
        run_server(server, port)
        with sqlite3.connect(save) as db:
            assert db.execute("select value from private_update_test").fetchone() == (42,)
            assert db.execute("pragma integrity_check").fetchone() == ("ok",)
    print("PASS finished downloads, private port, offline launch and retained SQLite save")


if __name__ == "__main__":
    check(Path(sys.argv[1]))
