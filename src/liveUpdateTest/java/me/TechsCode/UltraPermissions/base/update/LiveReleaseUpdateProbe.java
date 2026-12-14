package me.TechsCode.UltraPermissions.base.update;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import me.TechsCode.UltraPermissions.base.update.responses.IsUpToDateResponse;

/** Optional internet-enabled probe. Never executes or installs the downloaded binary. */
public final class LiveReleaseUpdateProbe {
   private LiveReleaseUpdateProbe() {}

   public static void main(String[] args) throws Exception {
      if (args.length != 1) throw new IllegalArgumentException("Expected a local plugin JAR fixture");
      Path source = Path.of(args[0]);
      if (!Files.isRegularFile(source)) throw new IllegalArgumentException("Missing fixture JAR");
      IsUpToDateResponse release = latestRelease();
      if (!release.isSuccessFull() || release.isUpToDate() || release.getReleaseAsset() == null)
         throw new IllegalStateException("No published stable release with a verified production JAR (HTTP "
            + release.getStatusCode() + "): " + release.getMessage());
      Path fixture = Files.createTempDirectory("ultrapermissions-live-update-");
      Path plugins = Files.createDirectories(fixture.resolve("plugins"));
      Path original = plugins.resolve("UltraPermissions.jar");
      Files.copy(source, original);
      byte[] expectedOriginal = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(original));
      File updateFolder = plugins.resolve("update").toFile();
         VerifiedReleaseInstaller.Outcome outcome = VerifiedReleaseInstaller.downloadAndStageDetailed(
            release.getReleaseAsset(), release.getLatestVersion(), null, original.toFile(),
            updateFolder, fixture.resolve("data").toFile(), () -> true);
         if (outcome.result() != VerifiedReleaseInstaller.Result.STAGED)
            throw new IllegalStateException("Live GitHub asset download failed: " + outcome.detail());
         Path staged = updateFolder.toPath().resolve("UltraPermissions.jar");
         if (!Files.isRegularFile(staged) || Files.size(staged) != release.getReleaseAsset().getSize()
            || !Arrays.equals(expectedOriginal, MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(original))))
            throw new IllegalStateException("Staging changed the running plugin or produced the wrong JAR size");
         VerifiedReleaseInstaller.Outcome repeated = VerifiedReleaseInstaller.downloadAndStageDetailed(
            release.getReleaseAsset(), release.getLatestVersion(), null, original.toFile(),
            updateFolder, fixture.resolve("data").toFile(), () -> true);
         if (repeated.result() != VerifiedReleaseInstaller.Result.ALREADY_STAGED)
            throw new IllegalStateException("Verified existing update was not recognized");
      Path backup = fixture.resolve("data/auto-update-backups/UltraPermissions.jar.before-" + release.getLatestVersion() + ".bak");
      if (!Arrays.equals(expectedOriginal, MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(backup))))
         throw new IllegalStateException("Backup does not match the pre-update JAR");
      System.out.println("PASS live GitHub Release " + release.getLatestVersion()
         + ": verified download, stage, backup and idempotent reuse; temporary fixture: " + fixture);
   }

   private static IsUpToDateResponse latestRelease() throws Exception {
      String metadata = System.getenv("UPDATER_PROBE_METADATA");
      if (metadata == null) return new UpdateServer().isUpToDate("UltraPermissions", "0.0");
      // Shared runner IPs can exhaust GitHub's anonymous quota. CI fetches the same public
      // endpoint separately. Production validation and the actual JAR download still run here.
      Path file = Path.of(metadata);
      if (Files.size(file) > 512 * 1024) throw new IllegalStateException("Oversized GitHub response");
      String body = Files.readString(file);
      String tag = UpdateServer.publishedStableTag(body);
      if (tag == null) throw new IllegalStateException("Expected a published stable release");
      String version = tag.replaceFirst("^[vV]", "");
      return new IsUpToDateResponse(200, !UpdateServer.isNewerVersion(version, "0.0"),
         version, "GitHub Releases", UpdateServer.RELEASES_URL + "/tag/" + tag, UpdateServer.publishedVerifiedAsset(body, tag));
   }
}
