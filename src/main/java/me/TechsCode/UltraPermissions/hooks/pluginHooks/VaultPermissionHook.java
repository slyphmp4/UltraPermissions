package me.TechsCode.UltraPermissions.hooks.pluginHooks;

import com.google.common.base.Preconditions;
import java.util.List;
import java.util.Optional;
import me.TechsCode.UltraPermissions.CachedPlayerPermissionProvider;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.networking.NServer;
import me.TechsCode.UltraPermissions.internal.lookup.LookupCheck;
import me.TechsCode.UltraPermissions.internal.lookup.PermissionLookup;
import me.TechsCode.UltraPermissions.internal.lookup.checks.DefinedPermissionCheck;
import me.TechsCode.UltraPermissions.storage.collection.PermissionList;
import me.TechsCode.UltraPermissions.storage.objects.Group;
import java.util.Objects;
import me.TechsCode.UltraPermissions.storage.objects.PermissionHolder;
import me.TechsCode.UltraPermissions.storage.objects.User;
import net.milkbowl.vault.permission.Permission;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class VaultPermissionHook extends Permission {
   private final UltraPermissions plugin;
   private final CachedPlayerPermissionProvider permissionProvider;

   public VaultPermissionHook(UltraPermissions var1) {
      super();
      this.plugin = var1;
      this.permissionProvider = new CachedPlayerPermissionProvider(var1);
   }

   public void clearCache() {
      this.permissionProvider.clearCache();
   }

   public String getName() {
      return "UltraPermissions";
   }

   public boolean isEnabled() {
      return true;
   }

   public boolean hasSuperPermsCompat() {
      return true;
   }

   public boolean playerHas(String world, String name, String node) {
      if (name == null || node == null) return false;
      // Name-based Bukkit lookups may do network I/O. Use the stored identity when available.
      Optional<User> stored = this.user(name);
      OfflinePlayer profile = stored.isPresent() ? Bukkit.getOfflinePlayer(stored.get().getUuid()) : Bukkit.getPlayerExact(name);
      return this.checkPlayer(world, profile, stored.orElse(null), node);
   }

   public boolean playerHas(String world, OfflinePlayer player, String node) {
      if (player == null || node == null) return false;
      return this.checkPlayer(world, player, this.plugin.getUsers().uuid(player.getUniqueId()).orElse(null), node);
   }

   private boolean checkPlayer(String world, OfflinePlayer profile, User user, String node) {
      return this.permissionProvider.check(profile, user, world, node);
   }

   public boolean playerHas(Player var1, String var2) {
      return var1.hasPermission(var2);
   }

   public boolean playerAdd(String var1, String var2, String var3) {
      return this.add(var1, this.user(var2).orElse(null), var3);
   }

   public boolean playerAdd(String var1, OfflinePlayer var2, String var3) {
      return this.add(var1, this.storedPlayer(var2).orElse(null), var3);
   }

   public boolean playerAdd(Player var1, String var2) {
      return this.playerAdd(var1.getWorld().getName(), var1, var2);
   }

   public boolean playerRemove(String var1, String var2, String var3) {
      return this.remove(var1, this.user(var2).orElse(null), var3);
   }

   public boolean playerRemove(String var1, OfflinePlayer var2, String var3) {
      return this.remove(var1, this.storedPlayer(var2).orElse(null), var3);
   }

   public boolean playerRemove(Player var1, String var2) {
      return this.playerRemove(var1.getWorld().getName(), var1, var2);
   }

   public boolean groupHas(String world, String groupName, String permission) {
      Preconditions.checkArgument(groupName != null, "Group Name has to be defined");
      if (permission == null) {
         return false;
      }

      Optional<Group> group = this.group(world, groupName);
      if (group.isEmpty()) {
         return false;
      }

      PermissionLookup lookup = new PermissionLookup(permission) {
         @Override
         public LookupCheck[] getChecks() {
            return new LookupCheck[]{new DefinedPermissionCheck() {
               @Override
               public List<me.TechsCode.UltraPermissions.storage.objects.Permission> getDefinedPermissions() {
                  // These are fresh lists; do not change the group's stored permissions.
                  PermissionList defined = group.get().getPermissions();
                  defined.addAll(group.get().getInheritedPermissions());
                  return defined
                     .servers(true, VaultPermissionHook.this.plugin.getThisServer().map(NServer::getName).orElse(null))
                     .worlds(true, normalizeWorld(world));
               }
            }};
         }
      };
      return this.plugin.readRegionalModel(() -> lookup.perform().getResult());
   }

   public boolean groupHas(World world, String groupName, String permission) {
      return this.groupHas(world == null ? null : world.getName(), groupName, permission);
   }

   public boolean groupAdd(String var1, String var2, String var3) {
      return this.add(var1, this.group(var1, var2).orElse(null), var3);
   }

   public boolean groupAdd(World var1, String var2, String var3) {
      return this.groupAdd(var1 == null ? null : var1.getName(), var2, var3);
   }

   public boolean groupRemove(String var1, String var2, String var3) {
      return this.remove(var1, this.group(var1, var2).orElse(null), var3);
   }

   public boolean groupRemove(World var1, String var2, String var3) {
      return this.groupRemove(var1 == null ? null : var1.getName(), var2, var3);
   }

   private Optional<User> storedPlayer(OfflinePlayer player) {
      return player == null ? Optional.empty() : this.plugin.getUsers().uuid(player.getUniqueId());
   }

   private static String normalizeWorld(String world) {
      return world == null || world.isEmpty() ? null : world;
   }

   private boolean inGroup(String world, Optional<User> user, String name) {
      return user.isPresent() && this.group(world, name).filter(user.get().getActiveGroups()::contains).isPresent();
   }

   public boolean playerInGroup(String world, String player, String group) {
      return this.inGroup(world, this.user(player), group);
   }

   public boolean playerInGroup(World world, String player, String group) {
      return this.playerInGroup(world == null ? null : world.getName(), player, group);
   }

   public boolean playerInGroup(String world, OfflinePlayer player, String group) {
      return this.inGroup(world, this.storedPlayer(player), group);
   }

   public boolean playerInGroup(Player player, String group) {
      return this.playerInGroup(player.getWorld().getName(), player, group);
   }

   private boolean changeGroup(String world, Optional<User> user, String groupName, boolean add) {
      Optional<Group> group = this.group(world, groupName);
      if (user.isEmpty() || group.isEmpty()) return false;
      if (add) {
         // An idempotent Vault add must not upgrade a timed membership to permanent.
         if (!user.get().getActiveGroups().contains(group.get())) user.get().addGroup(group.get());
      } else {
         if (!user.get().getActiveGroups().contains(group.get())) return false;
         user.get().removeGroup(group.get());
      }
      return true;
   }

   public boolean playerAddGroup(String world, String player, String group) {
      return this.changeGroup(world, this.user(player), group, true);
   }

   public boolean playerAddGroup(String world, OfflinePlayer player, String group) {
      return this.changeGroup(world, this.storedPlayer(player), group, true);
   }

   public boolean playerAddGroup(Player player, String group) {
      return this.playerAddGroup(player.getWorld().getName(), player, group);
   }

   public boolean playerRemoveGroup(String world, String player, String group) {
      return this.changeGroup(world, this.user(player), group, false);
   }

   public boolean playerRemoveGroup(String world, OfflinePlayer player, String group) {
      return this.changeGroup(world, this.storedPlayer(player), group, false);
   }

   public boolean playerRemoveGroup(Player player, String group) {
      return this.playerRemoveGroup(player.getWorld().getName(), player, group);
   }

   private String[] groupsFor(String world, Optional<User> user) {
      return user.map(value -> value.getActiveGroups()
            .servers(true, this.plugin.getThisServer().map(NServer::getName).orElse(null))
            .worlds(true, normalizeWorld(world)).stream().map(Group::getName).toArray(String[]::new))
         .orElseGet(() -> new String[0]);
   }

   public String[] getPlayerGroups(String world, String name) {
      return this.groupsFor(world, this.user(name));
   }

   public String[] getPlayerGroups(String world, OfflinePlayer player) {
      return this.groupsFor(world, this.storedPlayer(player));
   }

   public String[] getPlayerGroups(Player player) {
      return this.getPlayerGroups(player.getWorld().getName(), player);
   }

   public String getPrimaryGroup(String world, String name) {
      String[] groups = this.getPlayerGroups(world, name);
      return groups.length == 0 ? null : groups[0];
   }

   public String getPrimaryGroup(String world, OfflinePlayer player) {
      String[] groups = this.getPlayerGroups(world, player);
      return groups.length == 0 ? null : groups[0];
   }

   public String getPrimaryGroup(Player player) {
      return this.getPrimaryGroup(player.getWorld().getName(), player);
   }

   public String[] getGroups() {
      return this.plugin
         .getGroups()
         .servers(true, this.plugin.getThisServer().map(NServer::getName).orElse(null))
         .stream()
         .map(Group::getName)
         .toArray(String[]::new);
   }

   public boolean hasGroupSupport() {
      return true;
   }

   public boolean has(Player var1, String var2) {
      return var1.hasPermission(var2);
   }

   public boolean has(CommandSender var1, String var2) {
      return var1.hasPermission(var2);
   }

   public Optional<User> user(String var1) {
      return this.plugin.getUsers().name(var1);
   }

   public Optional<Group> group(String var1, String var2) {
      return this.plugin.getGroups().servers(true, this.plugin.getThisServer().map(NServer::getName).orElse(null)).worlds(true, normalizeWorld(var1)).name(var2);
   }

   private PermissionList exactScope(String world, PermissionHolder holder, String node) {
      String server = this.plugin.getThisServer().map(NServer::getName).orElse(null);
      PermissionList result = holder.getPermissions().name(node.startsWith("-") ? node.substring(1) : node);
      result.removeIf(permission -> !Objects.equals(server, permission.getServer().orElse(null))
         || !Objects.equals(normalizeWorld(world), permission.getWorld().orElse(null))
         || permission.isPositive() == node.startsWith("-"));
      return result;
   }

   public boolean add(String world, PermissionHolder holder, String node) {
      if (holder == null || node == null || node.isBlank() || node.equals("-")) return false;
      return this.plugin.writeModelResult(() -> {
         if (this.exactScope(world, holder, node).stream().anyMatch(p -> !p.isExpired())) return true;
         holder.newPermission(node).setWorld(normalizeWorld(world))
            .setServer(this.plugin.getThisServer().map(NServer::getName).orElse(null)).create();
         return true;
      });
   }

   public boolean remove(String world, PermissionHolder holder, String node) {
      if (holder == null || node == null || node.isBlank()) return false;
      return this.plugin.writeModelResult(() -> {
         PermissionList matches = this.exactScope(world, holder, node);
         matches.forEach(me.TechsCode.UltraPermissions.storage.objects.Permission::remove);
         return !matches.isEmpty() && matches.stream().noneMatch(p -> p.isLinkedToStorage());
      });
   }
}
