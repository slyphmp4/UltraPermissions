package me.TechsCode.UltraPermissions.utility;

import java.io.File;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ChildrenResolver {
   private static final ConcurrentHashMap<String, Set<String>> cache = new ConcurrentHashMap<>();
   private static final boolean isSpigot = new File("server.properties").exists() && new File("bukkit.yml").exists();

   public static Set<String> retrieveChildPermissions(String name) {
      return cache.computeIfAbsent(name, key -> {
         if (!isSpigot) return Set.of(key);
         var children = BukkitChildrenResolver.getInstance().retrieveChildPermissions(key);
         children.add(key);
         return Set.copyOf(children);
      });
   }

   public static void clearCache() {
      cache.clear();
   }
}
