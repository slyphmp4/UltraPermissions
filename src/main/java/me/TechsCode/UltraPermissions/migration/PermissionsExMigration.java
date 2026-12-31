package me.TechsCode.UltraPermissions.migration;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.storage.objects.PermissionHolder;
import org.bukkit.Bukkit;
import ru.tehkode.permissions.PermissionEntity;
import ru.tehkode.permissions.PermissionGroup;
import ru.tehkode.permissions.PermissionManager;
import ru.tehkode.permissions.PermissionUser;
import ru.tehkode.permissions.PermissionsData;
import ru.tehkode.permissions.bukkit.PermissionsEx;

public class PermissionsExMigration extends MigrationAssistant {
   private static final Method GET_DATA_METHOD;

   public PermissionsExMigration() {
      super();
   }

   @Override
   public String getPluginName() {
      return "Permissions Ex";
   }

   @Override
   protected void migrate(UltraPermissions var1, Runnable var2) {
      PermissionManager source = PermissionsEx.getPermissionManager();
      MigrationData data = new MigrationData(var1);
      var groups = new java.util.ArrayList<>(source.getGroupList());
      for (PermissionGroup entity : groups) {
         var group = data.addGroup(entity.getName(), entity.isDefault("world") || entity.getName().equalsIgnoreCase("default"),
            entity.getOwnPrefix(), entity.getOwnSuffix(), entity.getRank() + 1);
         addPermissions(data, group, entity);
      }
      for (PermissionGroup entity : groups) {
         for (PermissionGroup parent : entity.getParents()) {
            data.group(entity.getName()).addInheritance(data.group(parent.getName()));
         }
      }

      for (PermissionUser entity : source.getUsers()) {
         UUID id;
         try {
            id = UUID.fromString(entity.getIdentifier());
         } catch (IllegalArgumentException nameBasedRecord) {
            id = Bukkit.getOfflinePlayer(entity.getName()).getUniqueId();
         }
         var user = data.addUser(id, entity.getName());
         for (PermissionGroup group : entity.getGroups()) user.addGroup(data.group(group.getName()));
         user.setPrefix(entity.getOwnPrefix());
         user.setSuffix(entity.getOwnSuffix());
         addPermissions(data, user, entity);
      }
      data.commit(var1);
      var2.run();
   }

   private static void addPermissions(MigrationData data, PermissionHolder target, PermissionEntity entity) {
      for (Entry<String, List<String>> entry : getPermanentPermissions(entity).entrySet()) {
         String world = entry.getKey() == null || entry.getKey().isEmpty() ? null : entry.getKey();
         for (String value : entry.getValue()) {
            if (value.isBlank()) continue;
            boolean positive = !value.startsWith("-");
            data.addRule(target, positive ? value : value.substring(1), positive, world, null, 0L);
         }
      }
   }

   private static Map<String, List<String>> getPermanentPermissions(PermissionEntity var0) {
      try {
         PermissionsData var1 = (PermissionsData)GET_DATA_METHOD.invoke(var0);
         return var1.getPermissionsMap();
      } catch (IllegalAccessException | InvocationTargetException var2) {
         throw new RuntimeException(var2);
      }
   }

   static {
      try {
         GET_DATA_METHOD = PermissionEntity.class.getDeclaredMethod("getData");
         GET_DATA_METHOD.setAccessible(true);
      } catch (NoSuchMethodException var1) {
         throw new ExceptionInInitializerError(var1);
      }
   }
}
