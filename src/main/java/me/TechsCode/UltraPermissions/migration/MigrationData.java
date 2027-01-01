package me.TechsCode.UltraPermissions.migration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.storage.implementations.StorageTransfer;
import me.TechsCode.UltraPermissions.storage.objects.Group;
import me.TechsCode.UltraPermissions.storage.objects.Holder;
import me.TechsCode.UltraPermissions.storage.objects.Permission;
import me.TechsCode.UltraPermissions.storage.objects.PermissionHolder;
import me.TechsCode.UltraPermissions.storage.objects.User;

/** Detached records. Reading the external provider must never modify the active permissions. */
final class MigrationData {
   private final Map<String, Group> groups = new HashMap<>();
   private final Map<String, String> previousKeys = new HashMap<>();
   private final Set<String> usedKeys = new HashSet<>();
   private final Map<UUID, User> users = new HashMap<>();
   private final Set<UUID> administrators = new HashSet<>();
   private final List<Permission> permissions = new ArrayList<>();

   MigrationData(UltraPermissions plugin) {
      for (Group group : plugin.getGroups()) {
         previousKeys.put(group.getName().toLowerCase(Locale.ROOT), group.getKey());
         usedKeys.add(group.getKey());
      }
      for (User user : plugin.getUsers()) {
         if (user.isSuperadmin()) administrators.add(user.getUuid());
      }
   }

   Group addGroup(String name, boolean defaultGroup, String prefix, String suffix, int priority) {
      if (name == null || name.isBlank()) throw new IllegalArgumentException("Missing source group name");
      String normalized = name.toLowerCase(Locale.ROOT);
      String key = previousKeys.get(normalized);
      if (key == null) {
         do {
            key = UUID.randomUUID().toString().substring(0, 8);
         } while (!usedKeys.add(key));
      }
      Group group = new Group(key, name, null, null, priority, Set.of(), defaultGroup, prefix, suffix,
         "YELLOW_STAINED_GLASS_PANE", Map.of());
      if (groups.putIfAbsent(normalized, group) != null) throw new IllegalArgumentException("Duplicate source group");
      return group;
   }

   Group group(String name) {
      Group result = groups.get(name.toLowerCase(Locale.ROOT));
      if (result == null) throw new IllegalArgumentException("Missing inherited group in source");
      return result;
   }

   User addUser(UUID id, String name) {
      if (id == null) throw new IllegalArgumentException("Missing source player UUID");
      User user = new User(id, name == null || name.isBlank() ? id.toString() : name,
         administrators.contains(id), Map.of(), null, null, null);
      if (users.putIfAbsent(id, user) != null) throw new IllegalArgumentException("Duplicate source user");
      return user;
   }

   void addRule(PermissionHolder target, String node, boolean grant, String world, String server, long expiry) {
      if (node == null || node.isBlank()) throw new IllegalArgumentException("Empty source permission");
      Holder owner = target instanceof User user ? Holder.fromUser(user) : Holder.fromGroup((Group)target);
      permissions.add(new Permission(permissions.size() + 1, owner, world, server, node, grant, expiry));
   }

   void commit(UltraPermissions plugin) {
      if (groups.isEmpty() && users.isEmpty()) throw new IllegalStateException("No accounts or groups in source");
      Set<String> keys = new HashSet<>();
      groups.values().forEach(group -> keys.add(group.getKey()));
      // Preserve rank paths when their entire sequence is still present. Never splice
      // out an intermediate rank, which could grant a higher one on the next promotion.
      var paths = plugin.getGroupPaths().stream()
         .filter(path -> path.getGroupPath().stream().allMatch(group -> keys.contains(group.getKey()))).toList();
      StorageTransfer.replace(plugin, groups.values(), paths, users.values(), permissions);
      plugin.log("Imported " + groups.size() + " groups, " + users.size() + " users and " + permissions.size() + " permissions.");
   }
}
