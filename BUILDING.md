# Building a private release

The world and game client come from the same tagged [Core game release](https://github.com/An-actual-duck/open-rsc-spoiled-milk/releases). This repository owns the private distribution, update channel, launchers and setup guide. Java and the game data retain their bundled licenses.

The **Private server releases** workflow checks the official stable release every six hours and can also be run manually. For a new version it verifies the universal player ZIP's SHA-256, checks its source commit against the game tag, builds the matching server, and tests both ZIPs before publishing the private release. The server ZIP includes a client. The smaller client ZIP can be given to players. Both are on the same release channel. The launcher checks on start when enabled. The version pointer and both archive hashes are published together.

For a local build, use a Linux checkout of Core containing the game tag and the reviewed packaging script (commit `05c48d7d1e1ed69a65890abeb5ba1e6687f18e6a`), Python 3.12+ and a JDK 17 on PATH. Download the official universal client ZIP and verify it against that release's SHA256SUMS.txt. From this repository run:

```sh
python3 /path/to/Core-Framework/scripts/package-private-server.py spoiled-milk-client.zip --output "$PWD/base.zip"
python3 tools/distribute.py base.zip v0.3.41 dist
python3 tests/package_smoke.py dist
mkdir -p build/tests
javac --release 17 -d build/tests launcher/*.java tests/*.java
java -cp build/tests UpdateTest
java -cp build/tests ConfigTest
```

Use an empty output directory and replace the example version with the selected tag. The update server is the GitHub Releases area of this repository. Its version pointer is `private-version.txt`. An install accepts only a newer private tag and checks the version and SHA-256 of its component before switching directories. Private packaging revisions may use a fourth numeric component, such as `v0.3.41.1`. The underlying game version stays in `installed/VERSION.txt`.

The public download contains an empty account database seed. Build only from the reviewed export and official player ZIP. Local worlds, generated keys and user configuration belong to the host.
