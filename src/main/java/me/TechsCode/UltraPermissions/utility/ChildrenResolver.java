package me.TechsCode.UltraPermissions.utility;

import me.TechsCode.UltraPermissions.base.visual.Text;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ChildrenResolver {
   private static final ConcurrentHashMap<String, Set<String>> cache = new ConcurrentHashMap<>();

   public static Set<String> retrieveChildPermissions(String name) {
      return cache.computeIfAbsent(name, key -> {
         if (Text.isBungeeCord()) return Set.of(key);
         var children = BukkitChildrenResolver.getInstance().retrieveChildPermissions(key);
         children.add(key);
         return Set.copyOf(children);
      });
   }

   public static void clearCache() {
      cache.clear();
   }
}
