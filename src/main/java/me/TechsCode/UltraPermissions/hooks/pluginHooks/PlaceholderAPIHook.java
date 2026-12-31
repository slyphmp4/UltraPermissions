package me.TechsCode.UltraPermissions.hooks.pluginHooks;

import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import me.TechsCode.UltraPermissions.CachedPlayerPermissionProvider;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.legacy.Tools;
import me.TechsCode.UltraPermissions.base.translations.Words;
import me.TechsCode.UltraPermissions.hooks.UpermsPlaceholder;
import me.TechsCode.UltraPermissions.base.networking.NServer;
import me.TechsCode.UltraPermissions.storage.collection.GroupList;
import me.TechsCode.UltraPermissions.storage.objects.Permission;
import me.TechsCode.UltraPermissions.storage.objects.User;
import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

public class PlaceholderAPIHook {
   private final UltraPermissions plugin;
   private final CachedPlayerPermissionProvider permissionProvider;

   private final PlaceholderExpansion expansion;

   public PlaceholderAPIHook(final UltraPermissions var1) {
      super();
      this.plugin = var1;
      this.permissionProvider = new CachedPlayerPermissionProvider(var1);
      this.expansion = new PlaceholderExpansion() {
            public String getIdentifier() {
               return "uperms";
            }

            public String getAuthor() {
               return "TechsCode";
            }

            public String getVersion() {
               return "1.0.0";
            }

            public boolean persist() {
               return true;
            }

            public String onRequest(OfflinePlayer player, String parameters) {
               return resolve(player, parameters);
            }
         };
      if (!this.expansion.register()) throw new IllegalStateException("Could not register the uperms expansion");
   }

   public void unhook() {
      this.expansion.unregister();
   }

   private String resolve(OfflinePlayer player, String parameters) {
      if (player == null || parameters == null || parameters.isBlank()) return "";
      User subject = this.plugin.getUsers().uuid(player.getUniqueId()).orElse(null);
      if (subject == null) return "";
      NServer current = this.plugin.getThisServer().orElse(null);
      for (UpermsPlaceholder placeholder : UltraPermissions.placeholders) {
         if (placeholder.getName().equalsIgnoreCase(parameters)) return placeholder.get(subject, current);
      }

      String key = parameters.toLowerCase(Locale.ROOT);
      String server = current == null ? null : current.getName();
      String world = onlineWorld(player).orElse(null);
      if (key.startsWith("has_permission_")) {
         String node = parameters.substring("has_permission_".length());
         return Boolean.toString(this.permissionProvider.check(player, subject, world, node));
      }
      if (key.startsWith("permission_timer_")) {
         return permissionTimer(subject, parameters.substring("permission_timer_".length()), server, world, true);
      }
      int delimiter = key.indexOf("_permission_timer_");
      if (delimiter > 0) {
         User selected = this.user(parameters.substring(0, delimiter)).orElse(null);
         if (selected == null) return "";
         String node = parameters.substring(delimiter + "_permission_timer_".length());
         boolean detailed = node.regionMatches(true, 0, "detailed_", 0, "detailed_".length());
         if (detailed) node = node.substring("detailed_".length());
         return permissionTimer(selected, node, server, world, detailed);
      }

      GroupList active = subject.getActiveGroups().servers(true, server).worlds(true, world);
      if (key.startsWith("has_group_")) {
         return Boolean.toString(active.name(parameters.substring("has_group_".length())).isPresent());
      }
      if (key.startsWith("inherits_group_")) {
         String group = parameters.substring("inherits_group_".length());
         if (active.name(group).isPresent()) return "direct";
         return active.getWithRecursiveInherits().name(group).isPresent() ? "indirect" : "";
      }
      if (key.startsWith("rank_timer_")) {
         boolean detailed = key.startsWith("rank_timer_detailed_");
         String group = parameters.substring((detailed ? "rank_timer_detailed_" : "rank_timer_").length());
         return active.name(group).map(value -> timer(subject.getGroupExpiry(value.toStored()), detailed)).orElse("");
      }
      return "";
   }

   private static String permissionTimer(User user, String node, String server, String world, boolean detailed) {
      if (node.isEmpty()) return "";
      return user.getPermissions().name(node).servers(true, server).worlds(true, world).stream()
         .filter(rule -> !rule.isExpired())
         .max(Comparator.comparingInt((Permission rule) -> (rule.getWorld().isPresent() ? 2 : 0)
            + (rule.getServer().isPresent() ? 1 : 0)).thenComparingInt(Permission::getId))
         .map(rule -> timer(rule.getExpiration(), detailed)).orElse("");
   }

   private static String timer(long expiry, boolean detailed) {
      if (expiry == 0L) return Words.PERMANENT.firstUpper();
      long remaining = expiry - System.currentTimeMillis();
      if (remaining <= 0L) return "";
      return detailed ? Tools.getTimeString(remaining, TimeUnit.MILLISECONDS)
         : Tools.getTimeString(remaining, TimeUnit.MILLISECONDS, 2);
   }

   public void clearCache() {
      this.permissionProvider.clearCache();
   }

   /** World-scoped permissions cannot be inferred for an offline player. */
   public static Optional<String> onlineWorld(OfflinePlayer player) {
      if (player == null) return Optional.empty();
      org.bukkit.entity.Player online = player.getPlayer();
      return online == null || online.getWorld() == null
         ? Optional.empty() : Optional.of(online.getWorld().getName());
   }

   public String replace(OfflinePlayer var1, String var2) {
      return PlaceholderAPI.setPlaceholders(var1, var2);
   }

   public Optional<User> user(String var1) {
      return this.plugin.getUsers().name(var1);
   }
}
