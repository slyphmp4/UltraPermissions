[English](COMPATIBILITY.md) · [Українська](COMPATIBILITY.uk.md) · [Русский](COMPATIBILITY.ru.md)

# Minecraft compatibility through 26.4.1

**Run Minecraft 26.4.1 on Java 25.** UltraPermissions 5.6.22 builds with Gradle 9.9.4 and JDK 21 against Spigot API 26.4.1. Plugin classes target Java 17. The `api-version: 1.13` declaration preserves the Bukkit API baseline. The server may require a newer JVM.

## GitHub Actions matrix

| Minecraft server | Build | Java |
|---|---|---|
| Paper 1.20.1 | 196 | 17 |
| Paper 1.20.6 | 151 | 21 |
| Paper 1.21.11 | 132 | 21 |
| Paper 26.1.2 | 74 | 25 |
| Paper 26.2 | 135 | 25 |
| Paper 26.3 | 253 | 25 |
| Paper 26.4 | 67 (ALPHA) | 25 |
| Paper 26.4.1 | [94 (BETA)](https://fill.papermc.io/v3/projects/paper/versions/26.4.1/builds/94) | 25 |
| Fabric 26.4 | [Cardboard 26.4.3](https://github.com/slyphmp4/Cardboard/releases/tag/v26.4.3) · Fabric API 0.169.4+26.4 | 25 |
| Fabric 26.4.1 | [Cardboard 26.4.4](https://github.com/slyphmp4/Cardboard/releases/tag/v26.4.4) · Fabric API 0.170.1+26.4.1 | 25 |
| Folia 26.3 | 28 | 25 |

Both Fabric targets use Loader 0.20.1. For 26.4.1, the file `Cardboard-26.4.1.0.jar` identifies itself as Cardboard **26.4.4**. Paper 26.4 and 26.4.1 are pinned to preview builds. Check the original menus and your other plugins on a staging server before updating. Folia coverage is limited to 26.3.

The pinned download URLs, checksums and JVM container digests are in [paper-targets.json](../config/paper-targets.json) · [cardboard-targets.json](../config/cardboard-targets.json) · [folia-targets.json](../config/folia-targets.json).

- All 11 reports must match the same plugin JAR. The first boot checks grants, denials, inheritance, ranks, head profiles and localized menus. The second verifies persistence and the update staged in `plugins/update`. The third checks that an unavailable configured MySQL database stops the server and leaves local rights files intact.
- Two loopback clients exercise menus, chat input and permissions on Paper and Fabric + Cardboard for 26.4 and 26.4.1. On Folia they join separate regions and verify that concurrent grants receive unique IDs and survive restart.
- Paper 26.2, 26.3, 26.4 and 26.4.1 also run a synthetic load test with 512 profiles and at least 400,000 measured permission checks. These profiles do not connect to the server.

Releases include `runtime-verification.json` for Paper 26.4.1 and `compatibility-verification.json` for the full CI matrix.

## Separate local checks and limits

- [Spigot 26.4.1](https://hub.spigotmc.org/versions/26.4.1.json) build 4682 passed all three boots on Java 25 with two clients on the first boot. The server was built locally with BuildTools 203 and matched the published SHA-256.
- [BungeeCord b2122](https://github.com/SpigotMC/BungeeCord/releases/tag/build%2Fb2122) ran on Java 25 with Paper 26.4.1, two clients, MariaDB 11.8.10 and MySQL Connector/J 26.7.0. Checks covered server scope, cross-node grants and revocations, and creation of new records before clients joined. The proxy needs its own JDBC driver. See [network configuration](CONFIGURATION.md).
- These checks exclude remote MySQL over TLS, client rendering, complete modpacks, proxy chains and some optional integrations. Earlier Bukkit, Spigot and Paper releases have partial coverage. Velocity is unsupported. Fabric needs a Bukkit bridge.

## Reproduce a CI test

Build the project first. Use Docker, a fresh working directory per run and the EULA flag only if you accept the [Minecraft EULA](https://aka.ms/MinecraftEULA) for the temporary server.

```sh
python tools/verify_paper.py --platform Paper --server-version 26.4.1 --plugin build/libs/UltraPermissions.jar --probe build/runtime-test/RuntimeProbe.jar --work-dir build/paper-runtime-26.4.1 --report-dir build/reports/runtime --accept-eula
```

Select `--platform Cardboard --server-version 26.4.1` or `--platform Folia --server-version 26.3` for the other platforms. The bootstrap downloads prerequisites before plugin installation. The runtime container has no external network or published ports.

[Paper requirements](https://docs.papermc.io/paper/getting-started/#requirements)
