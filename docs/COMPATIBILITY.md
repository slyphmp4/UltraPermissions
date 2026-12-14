[English](COMPATIBILITY.md) · [Українська](COMPATIBILITY.uk.md) · [Русский](COMPATIBILITY.ru.md)

# Minecraft compatibility through 26.4

One **UltraPermissions.jar** is checked on each pinned server below. Every target runs two healthy boots plus a configured-storage failure boot: permission grants and denials, inheritance, rank paths, head profiles, localized update-GUI metadata, persistence and the native update folder.

| Server | Build | Java |
|---|---|---|
| Paper 1.20.1 | 196 | 17 |
| Paper 1.20.6 | 151 | 21 |
| Paper 1.21.11 | 132 | 21 |
| Paper 26.1.2 | 74 | 25 |
| Paper 26.2 | 135 | 25 |
| Paper 26.3 | 253 | 25 |
| Paper 26.4 | 67 (ALPHA) | 25 |
| Fabric + Cardboard 26.4 | 26.4.0 | 25 |
| Folia 26.3 | 28 | 25 |

The server downloads, SHA-256 checksums and Java container digests are pinned in [paper-targets.json](../config/paper-targets.json), [cardboard-targets.json](../config/cardboard-targets.json) and [folia-targets.json](../config/folia-targets.json). CI verifies that all nine reports describe the exact same plugin JAR; a missing or failed target blocks release. Paper 26.2, 26.3 and 26.4 also run the synthetic load gate with 512 profiles and at least 400,000 permission checks.

Minecraft 26.4 requires Java 25. CI pins Paper build 67 (ALPHA) and [Cardboard 26.4.0](https://github.com/slyphmp4/Cardboard/releases/tag/v26.4.0) with Fabric Loader 0.20.1 and Fabric API 0.169.3+26.4. Folia remains tested on 26.3.

On Cardboard 26.4.0, opening the expanded menu for the first time may stall the server while the bridge initializes legacy block materials for the settings icon. Allow for this in staging. The original icon is unchanged.

| Other platform | Compatibility scope |
|---|---|
| Earlier Bukkit/Spigot/Paper 1.13–1.21.11 | Existing compatibility targets retained; not every intermediate release is runtime tested. Java 17 or the server's higher requirement applies. |
| BungeeCord | Compiles against 1.21-R0.4; no complete real-proxy test. Java 17 minimum. |
| Velocity / Fabric | Velocity is unsupported. Fabric requires a Bukkit bridge. The test uses only the pinned Cardboard stack. |

All targets use synthetic player fixtures. Paper 26.4, Cardboard 26.4.0 and Folia 26.3 also run two connected loopback clients. Tests cover permissions, chat input and the original main menus. Client graphics, full modpacks, proxy chains, real MySQL TLS and every optional integration still require separate testing.

On current Paper the plugin uses the join event to avoid disabling connection reconfiguration. Early permission checks remain available for older servers and plugins that register a legacy login listener.

Current source version: 5.6.21. Build: Gradle 8.14.9 / JDK 21; application bytecode: Java 17. The compile API remains Spigot 1.21.11, and `api-version: 1.13` remains the API baseline; it is not proof of runtime support on every release.

Configured MySQL failure stops the server/proxy instead of loading old local rights. Each failure boot verifies that existing local permission files are unchanged.

```sh
python tools/verify_paper.py --paper-version 26.4 --plugin build/libs/UltraPermissions.jar --probe build/runtime-test/RuntimeProbe.jar --work-dir build/paper-runtime-26.4 --report-dir build/reports/runtime --accept-eula
```

For the Fabric test, use `--platform Cardboard --server-version 26.4` with a fresh work directory. Use `--platform Folia --server-version 26.3` to select Folia and use a fresh working directory. The EULA flag applies to the disposable server. The runtime container has no external network or published ports. Only the verified bootstrap can use the network to prepare dependencies.

The Folia test uses two loopback players in different regions. It verifies that both can open and navigate the original GUI, that chat input returns to the player's region, and that concurrent grants have distinct IDs and survive a restart.

Releases include `runtime-verification.json` for 26.4 and `compatibility-verification.json` for the complete matrix.

[Paper requirements](https://docs.papermc.io/paper/getting-started/#requirements) · [Minecraft EULA](https://aka.ms/MinecraftEULA)
