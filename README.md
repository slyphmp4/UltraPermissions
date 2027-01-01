[English](README.md) · [Українська](README.uk.md) · [Русский](README.ru.md)

<p align="center"><img src="assets/cover.png" alt="UltraPermissions" width="920"></p>

<p align="center">
<a href="https://github.com/slyphmp4/UltraPermissions/actions/workflows/ci.yml"><img src="https://github.com/slyphmp4/UltraPermissions/actions/workflows/ci.yml/badge.svg" alt="Build and verify"></a>
<a href="https://github.com/slyphmp4/UltraPermissions/releases"><img src="https://img.shields.io/github/v/release/slyphmp4/UltraPermissions" alt="Release"></a>
<img src="https://img.shields.io/badge/Minecraft-up%20to%2026.4.1-268c84" alt="Minecraft 26.4.1">
<img src="https://img.shields.io/badge/build-JDK%2021-268c84" alt="JDK 21">
</p>

# UltraPermissions

Manage Minecraft permissions, groups and ranks with commands and the original TechsCode graphical editor. **[UltraPermissions 5.6.22](docs/releases/5.6.22.md)** adds Minecraft 26.4.1 support, fixes scoped inheritance and protects new records when several servers write to one database.

**Minecraft 26.4.1 requires Java 25.** The [compatibility matrix](docs/COMPATIBILITY.md) lists the tested versions of Paper, Cardboard and Folia, plus separate Spigot and BungeeCord checks. Test Paper build 94 (BETA) on a copy of your server before deploying it.

## Features

- Per-user permissions and groups: grants, denials using `-permission.node`, wildcard nodes and inheritance.
- Multiple groups per player, priorities, temporary group and permission assignments, and automatic expiration.
- World and server scopes, including separate permissions for BungeeCord.
- GUIs for users, groups, permissions and rank paths, with icons and display settings.
- Prefixes, suffixes, colors, primary/secondary ranks and rank timers.
- Promotion and demotion along configurable Group Paths.
- Delegated assignment of approved groups with assignment-duration limits.
- Local JSON storage or MySQL, with signed synchronization between trusted nodes.
- Vault, PlaceholderAPI, MVdWPlaceholderAPI and NametagEdit integrations.
- Migration from LuckPerms/PermissionsEx, group copying, account transfers and File/MySQL storage transfers.
- Bundled offline Russian and Ukrainian interfaces (852 translated strings and 159 entity names each), a permission-node reference database and a permission-check logger.

## Download and install

1. Download **UltraPermissions.jar** from [Releases](https://github.com/slyphmp4/UltraPermissions/releases). The sources JAR and Gradle ZIP are for developers.
2. Stop the server and back up the UltraPermissions folder and any shared database. Keep one copy of the plugin JAR in `plugins` and restart the server.
3. After the player joins, run `upc AddSuperAdmin YourName` **in the console**. The player can then open `/uperms`.
4. On a network, update all nodes together. Check the [MySQL and proxy settings](docs/CONFIGURATION.md) before restarting.

## Commands and permissions

Main commands: `/uperms`, `/upc`, `/promote`, `/demote`.

- [Complete command list and examples](docs/COMMANDS.md)
- [Access model and permission nodes](docs/PERMISSIONS.md)
- [PlaceholderAPI and integrations](docs/PLACEHOLDERS.md)
- [Security changes and limitations](docs/SECURITY-CHANGES.md)

## Build in IntelliJ IDEA

Open the folder as a Gradle project and select **Gradle Wrapper** and **JDK 21** for the Gradle JVM.

```powershell
.\gradlew.bat clean build --offline
```

Linux/macOS:

```sh
bash ./gradlew clean build --offline
```

On its first run, the Wrapper downloads Gradle 9.9.4 and verifies its SHA-256. Plugin dependencies are pinned in `libs`; after the Wrapper distribution has been downloaded, building requires no external Maven repository. The resulting JARs are in `build/libs`.

## CI and component verification

GitHub Actions performs clean builds on **Ubuntu and Windows / JDK 21**. `verifyComponents` checks dependency hashes, JAR contents, exclusion of server APIs and test classes from the plugin, resources, version metadata, the Java target and **7085 API contracts**. `verifySecurityFixes` checks forged/replayed messages, SQL parameter binding, pool failure, GUI sessions, item codecs, TLS policy and administrative command branches. Network connections and OS process execution are blocked in the test JVM.

CI runs the same JAR on eight Paper versions, two Fabric + Cardboard combinations and Folia 26.3. Two local clients exercise menus, chat input and permissions on Paper and Cardboard for 26.4 and 26.4.1, and in separate Folia regions. The runtime containers have no external network access. A `v<version>` tag triggers publication of the verified JAR, sources, Gradle project, compatibility reports and SHA-256 checksums after all checks pass.

## Credits and licenses

UltraPermissions is by TechsCode; the original author attribution is retained. This community security build is prepared and maintained by **slyphmp4**. Repository license: [GPL-3.0](LICENSE). Third-party components retain their own licenses; see [THIRD-PARTY.md](THIRD-PARTY.md) and the distribution's `META-INF`.
