"""Wrap the reviewed Core private-world export in the separately updatable distribution."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
PREFIX = "Spoiled Milk Private"


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def write_launchers(component, role):
    title = "Start Server" if role == "server" else "Play Spoiled Milk"
    shell = "start-server.sh" if role == "server" else "play-spoiled-milk.sh"
    script = f'''#!/bin/sh
set -eu
cd "$(dirname "$0")"
if ! command -v java >/dev/null 2>&1; then
  echo "Install Java 17 or newer and try again." >&2
  exit 1
fi
exec java -jar private-launcher.jar {role}
'''
    for name in (shell, title + ".command"):
        (component / name).write_text(script)
        (component / name).chmod(0o755)
    cmd = f'''@echo off
setlocal EnableExtensions DisableDelayedExpansion
pushd "%~dp0." || exit /b 1
"runtime\\bin\\java.exe" -jar private-launcher.jar {role}
set "result=%errorlevel%"
popd
if not "%result%"=="0" pause
exit /b %result%
'''
    (component / (title + ".cmd")).write_bytes(cmd.replace("\n", "\r\n").encode())


def assemble(source, version, output):
    if not re.fullmatch(r"v\d+(?:\.\d+){2,3}", version):
        raise ValueError("Expected a private release tag such as v0.3.41")
    output.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output) as tmp:
        work = Path(tmp)
        classes = work / "classes"
        classes.mkdir()
        subprocess.run(["javac", "--release", "17", "-d", classes, *sorted((ROOT / "launcher").glob("*.java"))], check=True)
        jar = work / "private-launcher.jar"
        subprocess.run(["jar", "--create", "--file", jar, "--main-class", "PrivateLauncher", "-C", classes, "."], check=True)
        root = work / PREFIX
        with zipfile.ZipFile(source) as archive:
            for role in ("client", "server"):
                component = root / role
                live = component / "installed"
                live.mkdir(parents=True)
                prefix = f"{PREFIX}/{role}/" + ("game-files/" if role == "client" else "")
                for entry in archive.infolist():
                    if entry.is_dir() or not entry.filename.startswith(prefix):
                        continue
                    name = entry.filename[len(prefix):]
                    if role == "server" and name in ("Start Server.cmd", "Start Server.command", "start-server.sh", "SETUP.txt"):
                        continue
                    if name.startswith("/") or ".." in Path(name).parts or ":" in name or "\\" in name:
                        raise ValueError("Invalid package path")
                    dest = (component if name.startswith("runtime/") else live) / name
                    dest.parent.mkdir(parents=True, exist_ok=True)
                    with archive.open(entry) as incoming, dest.open("xb") as outgoing:
                        shutil.copyfileobj(incoming, outgoing)
                if role == "client":
                    # Keep exactly the JVM flags shipped by the official desktop launchers.
                    unix = archive.read(f"{PREFIX}/client/play-spoiled-milk.sh").decode()
                    windows = archive.read(f"{PREFIX}/client/Play Spoiled Milk.cmd").decode()
                    flags = re.findall(r"^\s*(-(?:D|X)\S+)\s+\\$", unix, re.M)
                    win_flags = re.findall(r"^\s*(-(?:D|X)\S+)\s+\^\r?$", windows, re.M)
                    if not flags or flags != win_flags:
                        raise ValueError("Review the changed platform launch arguments before publishing")
                    (live / "client.args").write_text("\n".join([*flags, "-jar", "Spoiled_Milk_Client.jar", ""]))
                if (live / "VERSION.txt").read_text().strip() != ".".join(version.split(".")[:3]):
                    raise ValueError("Game and distribution versions disagree")
                (live / "BUILD.txt").write_text(version + "\n")
                if role == "server":
                    shutil.copy2(live / "connections.conf", live / "connections.defaults")
                files = sorted(p for p in live.rglob("*") if p.is_file())
                (live / "PACKAGE.sha256").write_text("".join(
                    f"{digest(p)}  {p.relative_to(live).as_posix()}\n" for p in files))
                write_launchers(component, role)
                shutil.copy2(jar, component / jar.name)
        shutil.copy2(ROOT / "README.md", root / "START-HERE.md")
        shutil.copy2(ROOT / "LICENSE", root / "LICENSE")
        sums = [f"{digest(jar)}  {jar.name}\n"]
        for role in ("server", "client"):
            subprocess.run(["java", "-cp", jar, "PrivateConfig", root, role], check=True)
            name = f"spoiled-milk-private-{role}.zip"
            with zipfile.ZipFile(work / name, "w", zipfile.ZIP_DEFLATED, compresslevel=5) as packed:
                for path in sorted(root.rglob("*")):
                    if path.is_file() and not (role == "client" and path.is_relative_to(root / "server")):
                        packed.write(path, path.relative_to(work))
            sums.append(f"{digest(work / name)}  {name}\n")
        (work / "SHA256SUMS.txt").write_text("".join(sums))
        (work / "private-version.txt").write_text(version + "\n")
        for name in ("spoiled-milk-private-server.zip", "spoiled-milk-private-client.zip", "SHA256SUMS.txt", "private-version.txt", jar.name):
            os.link(work / name, output / name)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("core_bundle", type=Path)
    parser.add_argument("version")
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    assemble(args.core_bundle, args.version, args.output.resolve())
