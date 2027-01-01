[English](THIRD-PARTY.md) · [Українська](THIRD-PARTY.uk.md) · [Русский](THIRD-PARTY.ru.md)

# Third-party components in UltraPermissions 5.6.22

TechsCode created UltraPermissions. slyphmp4 maintains this build. The [project license](LICENSE) applies to the project code. Third-party components retain their own licenses.

## What the plugin contains

The [runtime manifest](config/runtime-components.json) pins 14 upstream artifacts, their SHA-256 digests and package mappings. The two `runtime-libraries` JARs are byte-identical. The compiler uses the `compile-api` variant. Gradle packages the runtime variant once, alongside the classes compiled from `src/main/java`.

| Group:artifact | Version | License metadata |
|---|---|---|
| `com.google.code.gson:gson` | 2.15.0 | Apache-2.0 |
| `com.google.errorprone:error_prone_annotations` | 2.54.0 | Apache-2.0 |
| `com.zaxxer:HikariCP` | 7.1.0 | Apache-2.0 |
| `commons-codec:commons-codec` | 1.23.0 | Apache-2.0 |
| `commons-io:commons-io` | 2.22.0 | Apache-2.0 |
| `org.apache.commons:commons-lang3` | 3.22.0 | Apache-2.0 |
| `org.slf4j:slf4j-api` | 2.0.20 | MIT |
| `org.slf4j:slf4j-nop` | 2.0.20 | MIT |
| `org.bstats:bstats-base` | 3.2.1 | See upstream distribution |
| `org.bstats:bstats-bukkit` | 3.2.1 | See upstream distribution |
| `org.bstats:bstats-bungeecord` | 3.2.1 | See upstream distribution |
| `de.tr7zw:item-nbt-api` | 2.16.2 | See upstream distribution |
| `org.apache.httpcomponents:httpclient` | 4.5.14 | Apache-2.0 |
| `org.apache.httpcomponents:httpcore` | 4.4.16 | Apache-2.0 |

- **HTTP compatibility.** The 84 Apache HTTP classes preserve the public [HttpGetWithBody](src/main/java/me/TechsCode/UltraPermissions/base/update/customRequests/HttpGetWithBody.java) superclass, request bodies and supporting types. The updater uses `java.net.http.HttpClient`. The Apache network client, Commons Logging, unversioned JetBrains annotations and Kyori package metadata were removed.
- **Metrics.** The relocated bStats classes inside NBT API come from the same 3.2.1 inputs as the main plugin.
- **Attribution.** See the [license and NOTICE files](src/main/resources/META-INF/component-licenses) and [Maven metadata](src/main/resources/META-INF/maven). For components whose embedded metadata omits license terms, consult the corresponding upstream distribution before redistributing.

## Compile-time APIs and optional plugins

The [dependency checksums](config/dependencies.sha256) cover 19 JARs in `libs`, including the two runtime variants and 17 [compile-only inputs](libs/compile-only/provenance.json). The latter are excluded from `UltraPermissions.jar`.

The build uses Spigot API 26.4.1, BungeeCord 1.21-R0.4, Vault 1.7.3, PlaceholderAPI 2.12.3, MVdWPlaceholderAPI 3.1.1, LuckPerms API 5.5, PermissionsEx 1.23.4, Guava 33.8.0-jre, Authlib 10.0.77, JetBrains annotations 26.1.0, JSR-305 3.0.2 and Lombok 1.18.48. Authlib provides a Java 17-compatible `GameProfile` API for compilation. At runtime the server supplies Authlib. [NametagEdit](src/main/java/me/TechsCode/UltraPermissions/hooks/pluginHooks/NametagEditHook.java) is optional and its public methods are resolved at runtime.

Check the versions supplied by your server, proxy, plugins and JDBC driver separately. Checksums verify file integrity. See [build checks and dependency maintenance](docs/build-integrity.md).
