# Build integrity and dependency policy (UltraPermissions)

This project retains the original TechsCode behavior and GUI. Build hardening must not silently replace the public Bukkit/Bungee API, the plugin's bundled dependency classes, or its supported Java 17 bytecode format.

## Toolchain

- Wrapper: **Gradle 8.14.9**, a stable maintenance release; its wrapper JAR SHA-256 is `ad16bca46cb71bb5887c546860d93992aeee35c1fdaf4a242b0a612375d937e0`.
- Distribution: `gradle-8.14.9-bin.zip`, SHA-256 `a74b0d619ee5e00f660528209c00d653b176ff2bdd98f449573c5817c74cb8ff`.
- Both values are listed by [Gradle's official release checksums](https://gradle.org/release-checksums/), recorded in `gradle/wrapper/provenance.json`, and checked in CI before executing the wrapper.
- CI pins **Eclipse Temurin 21.0.13+9** on both Linux and Windows to avoid compiler patch drift. Gradle uses Java 21 toolchains; compilation targets **Java 17** (`--release 17`). Minecraft 26.x tests run Java 25 in pinned containers. The 26.4 matrix pins Paper build 67 (ALPHA) and Cardboard 26.4.0 with Fabric Loader 0.20.1 and Fabric API 0.169.3+26.4.
- Keeping the verified Gradle 8.14.9 wrapper avoids an untested major-version migration. Revisit Gradle 9 only with its upgrade guide, a regenerated/authenticated wrapper JAR, and the full CI matrix.

## Offline dependency model

No dynamic/SNAPSHOT version resolution or public Maven repositories are used by the build:

- `compileOnly`: local Spigot/Bungee, Vault, PlaceholderAPI and other integration API JARs under `libs/compile-only/`. They must **not** be packaged into the plugin.
- `runtimeOnly`: `me.techscode.ultrapermissions:runtime-libraries:5.6.21` from the checked-in local Maven repository. Its contents are included in the production JAR, mostly relocated under `me/TechsCode/UltraPermissions/dependencies/`.
- `config/dependencies.sha256` pins **all 20 checked-in JARs** (18 API and 2 runtime/compile API artifacts). `verifyBuildInputs` verifies every SHA-256 and rejects missing, extra or duplicate JARs **before `compileJava`**. A negative GitHub Actions test changes one checksum and requires the precompile guard to reject it for exactly the expected reason.
- `ComponentChecks` independently validates the finished JAR's embedded library bytecode, provided API exclusions, Java target, plugin metadata, API contracts and resources.

An unused, outdated `snakeyaml-1.18.jar` was removed from the compile-only inventory after confirming that both Linux and Windows builds succeed without it. It was never a runtime library. The server's own YAML implementation and the remaining compatibility-only APIs still need their own version-specific integration/security checks.

### Runtime maintenance

`config/runtime-components.json` pins each refreshed upstream URL and SHA-256, relocation rules and the historical aggregate used only for unchanged internal subsets. `tools/refresh_runtime_bundle.py` is an explicit maintenance operation, never part of normal builds. The production and compile API JARs now contain identical refreshed bytecode; tests prefer the production runtime classpath. Updated license/NOTICE and Maven metadata are retained.

Apache HttpClient 4.5.14 / HttpCore 4.4.16 remain for the public legacy `HttpGetWithBody` superclass contract; the active updater uses the JDK HTTP client. Kyori/JetBrains internal subsets retain UNKNOWN version status and the exact baseline bytes. Removing or replacing these public/internal compatibility components requires separate evidence.

### 5.6.21 review

The [Gradle 8.14.9 release notes](https://docs.gradle.org/8.14.9/release-notes.html) document the security backports in this patch line. The unchanged Wrapper JAR and new distribution digest match the Gradle release registry. The relocated bundle updates [NBT API](https://github.com/tr7zw/Item-NBT-API/releases/tag/2.16.2), Commons Lang and Error Prone annotations. The immutable input URLs and digests are recorded in the component manifest.

The compile-only set updates Guava to 33.8.0-jre ([advisory](https://github.com/advisories/GHSA-xxph-c9ww-hj94)), JetBrains annotations to 26.1.0, Lombok to 1.18.48 and LuckPerms API to 5.5. Annotation processing stays disabled. The deployment JAR excludes these provided API JARs. The server controls its own Guava version. Spigot, BungeeCord, Authlib and legacy plugin APIs remain pinned as compatibility targets.

The OSV batch query on 2026-12-14 returned no matching advisories for the 27 checked Maven coordinates after the updates. Coverage excludes components without a reliable Maven version, server dependencies and the actual proxy or JDBC installation.

## Reproducibility and provenance

- JAR and sources JAR have deterministic entry ordering and no preserved source timestamps. Main Java sources are supplied to `javac` in sorted order: otherwise a generic bridge method in `GroupDeleteView$1.class` was emitted on Windows but not Linux.
- The Linux and Windows jobs independently run `clean build --offline --no-build-cache`. A separate job compares the two production JARs **and** the sources JARs byte-for-byte; an unexplained mismatch fails the gate.
- The Paper smoke test pins both the official Paper download SHA-256 and the Java 25 container digest. It tests the built Linux artifact in a disposable, network-disabled plugin runtime after the Paper bootstrap, including two healthy boots and a third configured-storage failure boot.
- Releases require both the runtime and reproducibility jobs, publish `SHA256SUMS.txt`, the source archive and the runtime verification report. These supply checksums and commit/tag traceability, **not** a cryptographically signed SLSA provenance attestation.
- `libs/compile-only/provenance.json` describes known origins and hashes without disclosing developers' local filesystem paths.
- `.github/dependabot.yml` requests weekly, separately reviewed updates of the pinned GitHub Actions versions. It does not automatically upgrade the vendored JARs or merge anything.

## Local verification

With Java 21 installed and the checked-in binaries available:

```bash
bash ./gradlew --no-daemon clean build --offline --no-build-cache --console=plain
python3 tools/check_localizations.py --jar build/libs/UltraPermissions.jar
```

Expected: `verifyBuildInputs`, component checks, security tests, resources and locale checks pass. For cross-platform byte identity and Paper Java 25 smoke, use the GitHub Actions workflow: local builds alone are not substitutes.

**Not implied by this document:** production-server load tests, older Spigot/Bungee combinations, real Vault integrations, a vulnerability-free third-party dependency graph, or automatic release authorization. Merges/releases remain manual decisions.
