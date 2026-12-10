"""Start only an isolated Linux server from the finished archive and verify save retention."""
import hashlib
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
            for item in client.infolist():
                assert client.read(item) == (Path(tmp) / item.filename).read_bytes()
        config = server / "installed/connections.conf"
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            port = sock.getsockname()[1]
        config.write_text(config.read_text().replace("43615", str(port)))
        (server / "launcher.conf").write_text("auto_update=false\n")
        save = server / "installed/inc/sqlite/private_world.db"
        assert not save.exists()
        run_server(server, port)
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
