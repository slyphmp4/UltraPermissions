package me.TechsCode.UltraPermissions.hooks.pluginHooks;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Locale;
import org.bukkit.OfflinePlayer;
import me.TechsCode.UltraPermissions.storage.objects.PermissionHolder;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.networking.NServer;
import me.TechsCode.UltraPermissions.storage.objects.Group;
import me.TechsCode.UltraPermissions.storage.objects.User;
import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.permission.Permission;

public class VaultChatHook extends Chat {
   private final UltraPermissions plugin;
   private volatile Map<String, User> names = Map.of();
   private final AtomicBoolean refreshPending = new AtomicBoolean();
   private final AtomicBoolean refreshDirty = new AtomicBoolean();

   public VaultChatHook(Permission var1, UltraPermissions var2) {
      super(var1);
      this.plugin = var2;
      this.loadInCache().run();
   }

   public String getName() {
      return "UltraPermissions";
   }

   public boolean isEnabled() {
      return true;
   }

   public void clearCache() {
      // Bulk edits coalesce, while a change arriving DURING a rebuild queues one more pass.
      this.names = Map.of();
      refreshDirty.set(true);
      if (!refreshPending.compareAndSet(false, true)) return;
      try {
         this.plugin.getScheduler().run(() -> {
            try {
               refreshDirty.set(false);
               this.loadInCache().run();
            } finally {
               refreshPending.set(false);
               if (refreshDirty.get()) this.clearCache();
            }
         });
      } catch (RuntimeException rejected) {
         refreshPending.set(false);
         throw rejected;
      }
   }

   private Runnable loadInCache() {
      return () -> {
         Map<String, User> updated = new HashMap<>();
         this.plugin.getUsers().stream().filter(Objects::nonNull).filter(user -> user.getName() != null)
            .forEach(user -> updated.putIfAbsent(user.getName().toLowerCase(Locale.ROOT), user));
         this.names = Map.copyOf(updated);
      };
   }

   private String server() {
      return this.plugin.getThisServer().map(NServer::getName).orElse(null);
   }

   private Optional<Group> group(String world, String name) {
      return this.plugin.getGroups().servers(true, this.server()).worlds(true, world).name(name);
   }

   private Optional<User> byId(OfflinePlayer player) {
      return player == null ? Optional.empty() : this.plugin.getUsers().uuid(player.getUniqueId());
   }

   private String affix(String world, Optional<User> target, boolean prefix) {
      if (target.isEmpty()) return null;
      User user = target.get();
      return (prefix ? user.getPrefix() : user.getSuffix()).orElseGet(() ->
         user.getActiveGroups().servers(true, this.server()).worlds(true, world).bestToWorst().stream()
            .findFirst().flatMap(group -> prefix ? group.getPrefix() : group.getSuffix()).orElse(""));
   }

   @Override public String getPlayerPrefix(String world, String name) {
      return this.affix(world, this.user(name), true);
   }

   @Override public String getPlayerPrefix(String world, OfflinePlayer player) {
      return this.affix(world, this.byId(player), true);
   }

   @Override public void setPlayerPrefix(String world, String name, String prefix) {
      this.user(name).ifPresent(user -> user.setPrefix(prefix));
   }

   @Override public void setPlayerPrefix(String world, OfflinePlayer player, String prefix) {
      this.byId(player).ifPresent(user -> user.setPrefix(prefix));
   }

   @Override public String getPlayerSuffix(String world, String name) {
      return this.affix(world, this.user(name), false);
   }

   @Override public String getPlayerSuffix(String world, OfflinePlayer player) {
      return this.affix(world, this.byId(player), false);
   }

   @Override public void setPlayerSuffix(String world, String name, String suffix) {
      this.user(name).ifPresent(user -> user.setSuffix(suffix));
   }

   @Override public void setPlayerSuffix(String world, OfflinePlayer player, String suffix) {
      this.byId(player).ifPresent(user -> user.setSuffix(suffix));
   }

   @Override public String getGroupPrefix(String world, String name) {
      return this.group(world, name).flatMap(Group::getPrefix).orElse(null);
   }

   @Override public void setGroupPrefix(String world, String name, String prefix) {
      this.group(world, name).ifPresent(group -> group.setPrefix(prefix));
   }

   @Override public String getGroupSuffix(String world, String name) {
      return this.group(world, name).flatMap(Group::getSuffix).orElse(null);
   }

   @Override public void setGroupSuffix(String world, String name, String suffix) {
      this.group(world, name).ifPresent(group -> group.setSuffix(suffix));
   }

   private int integer(String world, Optional<? extends PermissionHolder> target, String node, int fallback) {
      if (target.isEmpty() || node == null || node.isBlank()) return fallback;
      String prefix = node + ".";
      Integer maximum = null;
      for (var permission : target.get().getPermissions().servers(true, this.server()).worlds(true, world)) {
         String name = permission.getName();
         if (!permission.isPositive() || permission.isExpired() || !name.regionMatches(true, 0, prefix, 0, prefix.length())) continue;
         try {
            int value = Integer.parseInt(name.substring(prefix.length()));
            maximum = maximum == null ? value : Math.max(maximum, value);
         } catch (NumberFormatException ignored) {
            // Non-numeric child nodes are not metadata values.
         }
      }
      return maximum != null ? maximum : fallback;
   }

   @Override public int getPlayerInfoInteger(String world, String name, String node, int fallback) {
      return this.integer(world, this.user(name), node, fallback);
   }

   @Override public int getPlayerInfoInteger(String world, OfflinePlayer player, String node, int fallback) {
      return this.integer(world, this.byId(player), node, fallback);
   }

   public void setPlayerInfoInteger(String var1, String var2, String var3, int var4) {
   }

   @Override public int getGroupInfoInteger(String world, String name, String node, int fallback) {
      return this.integer(world, this.group(world, name), node, fallback);
   }

   public void setGroupInfoInteger(String var1, String var2, String var3, int var4) {
   }

   public double getPlayerInfoDouble(String var1, String var2, String var3, double var4) {
      return var4;
   }

   public void setPlayerInfoDouble(String var1, String var2, String var3, double var4) {
   }

   public double getGroupInfoDouble(String var1, String var2, String var3, double var4) {
      return var4;
   }

   public void setGroupInfoDouble(String var1, String var2, String var3, double var4) {
   }

   public boolean getPlayerInfoBoolean(String var1, String var2, String var3, boolean var4) {
      return var4;
   }

   public void setPlayerInfoBoolean(String var1, String var2, String var3, boolean var4) {
   }

   public boolean getGroupInfoBoolean(String var1, String var2, String var3, boolean var4) {
      return var4;
   }

   public void setGroupInfoBoolean(String var1, String var2, String var3, boolean var4) {
   }

   public String getPlayerInfoString(String var1, String var2, String var3, String var4) {
      return var4;
   }

   public void setPlayerInfoString(String var1, String var2, String var3, String var4) {
   }

   public String getGroupInfoString(String var1, String var2, String var3, String var4) {
      return var4;
   }

   public void setGroupInfoString(String var1, String var2, String var3, String var4) {
   }

   public Optional<User> user(String var1) {
      if (var1 == null) return Optional.empty();
      User cached = this.names.get(var1.toLowerCase(Locale.ROOT));
      if (cached != null && var1.equalsIgnoreCase(cached.getName())) return Optional.of(cached);
      return this.plugin.getUsers().name(var1);
   }

   public Optional<Group> group(String var1) {
      return this.plugin.getGroups().name(var1);
   }
}
