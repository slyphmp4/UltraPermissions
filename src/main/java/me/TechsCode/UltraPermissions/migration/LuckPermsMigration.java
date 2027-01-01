package me.TechsCode.UltraPermissions.migration;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.storage.objects.PermissionHolder;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.PermissionNode;

public class LuckPermsMigration extends MigrationAssistant {
   @Override
   public void migrate(UltraPermissions plugin, Runnable complete) {
      LuckPerms source = LuckPermsProvider.get();
      MigrationData data = new MigrationData(plugin);
      await(source.getGroupManager().loadAllGroups());
      var groups = new ArrayList<>(source.getGroupManager().getLoadedGroups());
      groups.sort(Comparator.comparingInt((Group group) -> group.getWeight().orElse(0)).reversed()
         .thenComparing(Group::getName));
      int priority = 1;
      for (Group group : groups) {
         var meta = group.getCachedData().getMetaData();
         var target = data.addGroup(group.getName(), "default".equalsIgnoreCase(group.getName()),
            meta.getPrefix(), meta.getSuffix(), priority++);
         addNodes(data, target, group.getNodes(NodeType.PERMISSION));
      }
      for (Group group : groups) {
         var target = data.group(group.getName());
         for (var link : group.getNodes(NodeType.INHERITANCE)) {
            if (link.hasExpired()) continue;
            if (link.isNegated() || !link.getContexts().isEmpty() || link.getExpiry() != null) {
               throw new UnsupportedOperationException("Unsupported conditional group inheritance");
            }
            if (!group.getName().equalsIgnoreCase(link.getGroupName())) target.addInheritance(data.group(link.getGroupName()));
         }
      }

      // This method runs on the migration worker. Bound the outstanding provider
      // operations instead of firing off one asynchronous database request per user.
      var manager = source.getUserManager();
      for (UUID id : await(manager.getUniqueUsers())) {
         boolean loaded = manager.getUser(id) != null;
         var account = await(manager.loadUser(id));
         try {
            var user = data.addUser(account.getUniqueId(), account.getUsername());
            addNodes(data, user, account.getNodes(NodeType.PERMISSION));
            for (var link : account.getNodes(NodeType.INHERITANCE)) {
               if (link.hasExpired()) continue;
               if (link.isNegated() || !link.getContexts().isEmpty()) {
                  throw new UnsupportedOperationException("Unsupported conditional player membership");
               }
               user.addGroup(data.group(link.getGroupName()), link.getExpiry() == null ? 0L : link.getExpiry().toEpochMilli());
            }
         } finally {
            if (!loaded) manager.cleanupUser(account);
         }
      }
      data.commit(plugin);
      complete.run();
   }

   private static <T> T await(CompletableFuture<T> request) {
      try {
         return request.get(60, TimeUnit.SECONDS);
      } catch (InterruptedException stopped) {
         Thread.currentThread().interrupt();
         throw new IllegalStateException("Import interrupted", stopped);
      } catch (ExecutionException | TimeoutException failure) {
         throw new IllegalStateException("Cannot read all LuckPerms data", failure);
      }
   }

   private static void addNodes(MigrationData data, PermissionHolder holder, Collection<PermissionNode> nodes) {
      for (PermissionNode node : nodes) {
         if (node.hasExpired()) continue;
         var contexts = node.getContexts();
         String server = contexts.getAnyValue("server").orElse(null);
         String world = contexts.getAnyValue("world").orElse(null);
         if (contexts.size() != (server == null ? 0 : 1) + (world == null ? 0 : 1)) {
            // Dropping conditions would turn a limited permission into a broader grant.
            throw new UnsupportedOperationException("Unsupported LuckPerms contexts");
         }
         data.addRule(holder, node.getPermission(), !node.isNegated(), world, server,
            node.getExpiry() == null ? 0L : node.getExpiry().toEpochMilli());
      }
   }

   @Override public String getPluginName() { return "Luck Perms"; }
}
