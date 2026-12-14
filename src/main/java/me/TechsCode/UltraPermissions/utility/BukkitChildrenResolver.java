package me.TechsCode.UltraPermissions.utility;

import java.util.ArrayDeque;
import java.util.HashSet;
import org.bukkit.Bukkit;
import org.bukkit.permissions.Permission;

public class BukkitChildrenResolver {
   private static final BukkitChildrenResolver INSTANCE = new BukkitChildrenResolver();

   public static BukkitChildrenResolver getInstance() {
      return INSTANCE;
   }

   public HashSet<String> retrieveChildPermissions(String name) {
      HashSet<String> children = new HashSet<>();
      ArrayDeque<String> pending = new ArrayDeque<>();
      pending.add(name);
      var manager = Bukkit.getPluginManager();
      while (!pending.isEmpty()) {
         Permission node = manager.getPermission(pending.removeFirst());
         if (node == null) continue;
         node.getChildren().forEach((child, granted) -> {
            if (Boolean.TRUE.equals(granted) && !name.equalsIgnoreCase(child) && children.add(child)) {
               pending.addLast(child);
            }
         });
      }
      return children;
   }
}
