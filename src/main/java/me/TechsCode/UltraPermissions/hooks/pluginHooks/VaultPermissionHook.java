package me.TechsCode.UltraPermissions.hooks.pluginHooks;

import com.google.common.base.Preconditions;
import java.util.List;
import java.util.Optional;
import me.TechsCode.UltraPermissions.CachedPlayerPermissionProvider;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.networking.NServer;
import me.TechsCode.UltraPermissions.internal.lookup.LookupCheck;
import me.TechsCode.UltraPermissions.internal.lookup.PermissionLookup;
import me.TechsCode.UltraPermissions.internal.lookup.checks.BlankCheck;
import me.TechsCode.UltraPermissions.internal.lookup.checks.DefaultPermissionCheck;
import me.TechsCode.UltraPermissions.internal.lookup.checks.DefinedPermissionCheck;
import me.TechsCode.UltraPermissions.internal.lookup.checks.OperatorLookupCheck;
import me.TechsCode.UltraPermissions.storage.collection.PermissionList;
import me.TechsCode.UltraPermissions.storage.objects.Group;
import me.TechsCode.UltraPermissions.storage.objects.Holder;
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
      PermissionLookup lookup = new PermissionLookup(node) {
         @Override
         public LookupCheck[] getChecks() {
            return new LookupCheck[]{
               profile != null ? new OperatorLookupCheck(plugin, profile) : new BlankCheck(),
               profile != null && plugin.isDefaultPermissionsEnabled() ? new DefaultPermissionCheck(profile) : new BlankCheck(),
               new DefinedPermissionCheck() {
                  @Override
                  public List<me.TechsCode.UltraPermissions.storage.objects.Permission> getDefinedPermissions() {
                     if (user == null) return List.of();
                     PermissionList scoped = permissionProvider.retrieve(user.getUuid(), world);
                     // Keep Vault's exact-user then direct-group priority. The normal resolver
                     // also covers inherited, child and wildcard nodes when no exact rule exists.
                     PermissionList exact = scoped.name(node);
                     if (exact.isEmpty()) return scoped;
                     for (var permission : exact) {
                        if (permission.getHolder().isUser()) return List.of(permission);
                     }
                     for (Group group : user.getActiveGroups()) {
                        Holder holder = Holder.fromGroup(group);
                        for (var permission : exact) {
                           if (permission.getHolder().equals(holder)) return List.of(permission);
                        }
                     }
                     return scoped;
                  }
               }
            };
         }
      };
      return this.plugin.readRegionalModel(() -> lookup.perform().getResult());
   }

   public boolean playerHas(Player var1, String var2) {
      return var1.hasPermission(var2);
   }

   public boolean playerAdd(String var1, String var2, String var3) {
      return this.add(var1, this.user(var2).orElse(null), var3);
   }

   public boolean playerAdd(String var1, OfflinePlayer var2, String var3) {
      return this.playerAdd(var1, var2.getName(), var3);
   }

   public boolean playerAdd(Player var1, String var2) {
      return this.playerAdd(var1.getWorld().getName(), var1.getName(), var2);
   }

   public boolean playerRemove(String var1, String var2, String var3) {
      return this.remove(var1, this.user(var2).orElse(null), var3);
   }

   public boolean playerRemove(String var1, OfflinePlayer var2, String var3) {
      return this.playerRemove(var1, var2.getName(), var3);
   }

   public boolean playerRemove(Player var1, String var2) {
      return this.playerRemove(var1.getWorld().getName(), var1.getName(), var2);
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
                     .worlds(true, world);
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

   public boolean playerInGroup(String var1, String var2, String var3) {
      Optional var4 = this.user(var2);
      Optional var5 = this.group(var1, var3);
      return var4.isPresent() && var5.isPresent() ? ((User)var4.get()).getActiveGroups().contains(var5.get()) : false;
   }

   public boolean playerInGroup(World var1, String var2, String var3) {
      return this.playerInGroup(var1 == null ? null : var1.getName(), var2, var3);
   }

   public boolean playerInGroup(String var1, OfflinePlayer var2, String var3) {
      return this.playerInGroup(var1, var2.getName(), var3);
   }

   public boolean playerInGroup(Player var1, String var2) {
      return this.playerInGroup(var1.getWorld().getName(), var1.getName(), var2);
   }

   public boolean playerAddGroup(String var1, String var2, String var3) {
      Optional var4 = this.user(var2);
      Optional var5 = this.group(var1, var3);
      if (var4.isPresent() && var5.isPresent()) {
         ((User)var4.get()).addGroup((Group)var5.get());
         return true;
      } else {
         return false;
      }
   }

   public boolean playerAddGroup(String var1, OfflinePlayer var2, String var3) {
      return this.playerAddGroup(var1, var2.getName(), var3);
   }

   public boolean playerAddGroup(Player var1, String var2) {
      return this.playerAddGroup(var1.getWorld().getName(), var1.getName(), var2);
   }

   public boolean playerRemoveGroup(String var1, String var2, String var3) {
      Optional var4 = this.user(var2);
      Optional var5 = this.group(var1, var3);
      if (var4.isPresent() && var5.isPresent()) {
         if (!((User)var4.get()).getActiveGroups().contains(var5.get())) {
            return false;
         }

         ((User)var4.get()).removeGroup((Group)var5.get());
         return true;
      } else {
         return false;
      }
   }

   public boolean playerRemoveGroup(String var1, OfflinePlayer var2, String var3) {
      return this.playerRemoveGroup(var1, var2.getName(), var3);
   }

   public boolean playerRemoveGroup(Player var1, String var2) {
      return this.playerRemoveGroup(var1.getWorld().getName(), var1.getName(), var2);
   }

   public String[] getPlayerGroups(String var1, String var2) {
      Optional<User> var3 = this.user(var2);
      return var3.<String[]>map(
            var2x -> var2x.getActiveGroups()
               .servers(true, this.plugin.getThisServer().map(NServer::getName).orElse(null))
               .worlds(true, var1 != null && !var1.isEmpty() ? var1 : "world")
               .stream()
               .map(Group::getName)
               .toArray(String[]::new)
         )
         .orElseGet(() -> new String[0]);
   }

   public String[] getPlayerGroups(String var1, OfflinePlayer var2) {
      return this.getPlayerGroups(var1, var2.getName());
   }

   public String[] getPlayerGroups(Player var1) {
      return this.getPlayerGroups(var1.getWorld().getName(), var1.getName());
   }

   public String getPrimaryGroup(String var1, String var2) {
      String[] var3 = this.getPlayerGroups(var1, var2);
      return var3.length == 0 ? null : var3[0];
   }

   public String getPrimaryGroup(String var1, OfflinePlayer var2) {
      return this.getPrimaryGroup(var1, var2.getName());
   }

   public String getPrimaryGroup(Player var1) {
      return this.getPrimaryGroup(var1.getWorld().getName(), var1.getName());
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
      return this.plugin.getGroups().servers(true, this.plugin.getThisServer().map(NServer::getName).orElse(null)).worlds(true, var1).name(var2);
   }

   public boolean add(String var1, PermissionHolder var2, String var3) {
      if (var2 == null) {
         return false;
      }

      var2.newPermission(var3)
         .setWorld(var1 != null && !var1.isEmpty() ? var1 : "world")
         .setServer(this.plugin.getThisServer().map(NServer::getName).orElse(null))
         .create();
      return true;
   }

   public boolean remove(String var1, PermissionHolder var2, String var3) {
      if (var2 == null) {
         return false;
      }

      var2.getPermissions()
         .name(var3)
         .servers(true, this.plugin.getThisServer().map(NServer::getName).orElse(null))
         .worlds(true, var1 != null && !var1.isEmpty() ? var1 : "world")
         .forEach(me.TechsCode.UltraPermissions.storage.objects.Permission::remove);
      return true;
   }
}
