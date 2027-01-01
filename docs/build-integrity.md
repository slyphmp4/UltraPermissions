# Build integrity and dependency maintenance for UltraPermissions 5.6.22

## Toolchain

[Gradle 9.9.4](../gradle/wrapper/provenance.json) replaces 8.14.9. The [CI workflow](../.github/workflows/ci.yml) verifies the Wrapper JAR and checks the configured distribution checksum before starting Gradle. The [Wrapper](../gradle/wrapper/gradle-wrapper.properties) verifies its distribution download.

| File | SHA-256 |
|---|---|
| `gradle-wrapper.jar` | `621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8` |
| `gradle-9.9.4-bin.zip` | `b2e9488498a2495d12f499d55c9a16fc48b1961ef051d384e13276e333de9f9b` |

The [build](../build.gradle) uses a JDK 21 toolchain with `--release 17` and annotation processing disabled. The Linux and Windows jobs use the same Temurin compiler release. The offline verification JVM also runs on Java 21. Minecraft 26.x runs on Java 25 in the [compatibility matrix](COMPATIBILITY.md).

## Offline dependencies

Gradle resolves plugin dependencies from the repository. The [checksum manifest](../config/dependencies.sha256) covers all 19 JARs under `libs`.

| Inputs | Count | Use |
|---|---:|---|
| [Compile-only libraries](../libs/compile-only/provenance.json) | 17 | Server and integration APIs, annotations and compiler inputs excluded from the installed plugin |
| `runtime-libraries-5.6.22-compile-api.jar` | 1 | Compiler classpath |
| `runtime-libraries-5.6.22.jar` | 1 | Runtime classpath and packaged library classes |

The two variants of `me.techscode.ultrapermissions:runtime-libraries:5.6.22` are byte-identical. Their SHA-256 is `88bc91ab777ef719593d73d1933ba3733bf6fa9ce50c57823e3556bccddb7d07`.

Before `compileJava`, `verifyBuildInputs` checks file paths, hashes, the complete JAR inventory, compile-only URL and size metadata, the bundle version and matching checksums for both variants. It compares all 14 components with their `pom.properties` files and rejects missing, duplicate or stale metadata. A separate CI test changes one digest and requires the expected checksum error.

[ComponentChecks](../src/verification/java/me/techscode/build/ComponentChecks.java) verifies the packaged library classes against the runtime JAR. It also checks Java 17 bytecode limits, duplicate entries, service providers, plugin descriptors, resources, excluded server and test packages and [7,085 API member contracts](../config/api-contracts.tsv).

## Library changes in 5.6.22

- The [runtime manifest](../config/runtime-components.json) pins the input URLs, checksums and package mappings. The bundle contains 1,620 classes from 14 upstream artifacts. Error Prone annotations move from 2.53.0 to 2.54.0. Both bStats namespaces use version 3.2.1.
- The [bundle tool](../tools/refresh_runtime_bundle.py) constructs a subset of 84 classes from HttpClient 4.5.14 and HttpCore 4.4.16. This preserves the `HttpEntityEnclosingRequestBase` superclass of [HttpGetWithBody](../src/main/java/me/TechsCode/UltraPermissions/base/update/customRequests/HttpGetWithBody.java), request bodies and supporting types. The updater uses the JDK HTTP client. The Apache network client and Commons Logging are excluded.
- Rebuilding the libraries no longer requires a historical aggregate. The unversioned JetBrains classes and Kyori package metadata were removed. JetBrains annotations 26.1.0 remain on the compile-only classpath.
- The compiler uses a pinned Spigot API snapshot for 26.4.1 and Authlib 10.0.77 for its Java 17-compatible `GameProfile` API. The server provides the runtime version. The optional NametagEdit integration resolves public methods at runtime, removing the old NametagEdit JAR from the build. The [component inventory](../THIRD-PARTY.md) lists the versions and license information.

## Local verification

Install JDK 21. The first Wrapper run needs the pinned Gradle distribution in its cache or network access to download it. Once cached, the following commands use local inputs.

```sh
bash ./gradlew --no-daemon clean build --offline --no-build-cache --console=plain
python3 tools/check_localizations.py --jar build/libs/UltraPermissions.jar
```

The bundle tool runs separately from Gradle. To fetch missing inputs into the default cache and check the existing bundle, run the following command at the repository root.

```sh
python3 tools/refresh_runtime_bundle.py --download --check
```

Omit `--download` to use cached inputs only. Use `--cache-dir` to select another cache. The tool verifies each upstream artifact against its SHA-256 and recorded upstream checksum. In check mode it compares uncompressed class entries, generated resources and the local Maven POM. Running without `--check` rewrites project files. Review any resulting changes and refresh the checksum manifest before building.

## Release verification and scope

The compiler receives sources in sorted order. Both output archives use deterministic ordering and omit source timestamps. CI compares the Linux and Windows plugin and sources JARs byte for byte.

The Linux plugin runs on eight pinned Paper versions, two Cardboard stacks and one Folia version. After server bootstrap, the test containers have no external network access. Each target must pass two normal starts and a configured-storage failure test. CI verifies that all 11 reports refer to the same plugin SHA-256. Separate synthetic performance runs cover Paper 26.2, 26.3, 26.4 and 26.4.1.

Pushing a matching version tag triggers publication after all required jobs pass. The release includes the plugin, sources, Gradle project, compatibility reports and `SHA256SUMS.txt`. Checksums record file identity. They cannot establish that a component is free of defects. Review the actual server, proxy, JDBC driver and optional plugin versions separately. [Dependabot](../.github/dependabot.yml) checks GitHub Actions weekly. The vendored JARs require a separate review.
