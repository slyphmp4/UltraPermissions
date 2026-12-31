package me.TechsCode.UltraPermissions.base.reflection.utility;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Numeric Minecraft release, independent of CraftBukkit packages and Paper build suffixes. */
public final class MinecraftRelease {
   private static final Pattern RELEASE = Pattern.compile("^(\\d+)\\.(\\d+)(?:\\.(\\d+))?(?=[.-]|$)");
   private final int feature;
   private final int drop;
   private final int patch;

   private MinecraftRelease(int feature, int drop, int patch) {
      this.feature = feature;
      this.drop = drop;
      this.patch = patch;
   }

   public static MinecraftRelease parse(String version) {
      Matcher match = RELEASE.matcher(version);
      if (!match.find()) {
         throw new IllegalArgumentException("Unrecognized Minecraft version: " + version);
      }
      int major = Integer.parseInt(match.group(1));
      int minor = Integer.parseInt(match.group(2));
      // Legacy 1.x.y uses x as the feature version. Calendar releases use
      // year.drop.hotfix, e.g. 26.4.1 and 26.1.1 must remain distinguishable.
      int feature = major == 1 ? minor : major;
      int drop = major == 1 ? 0 : minor;
      int patch = match.group(3) == null ? 0 : Integer.parseInt(match.group(3));
      return new MinecraftRelease(feature, drop, patch);
   }

   public int feature() { return feature; }
   public int drop() { return drop; }
   public int patch() { return patch; }
}
