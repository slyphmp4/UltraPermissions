package me.TechsCode.UltraPermissions.internal;

import java.util.LinkedHashMap;
import java.util.List;
import me.TechsCode.UltraPermissions.storage.objects.Holder;
import me.TechsCode.UltraPermissions.storage.collection.PermissionList;
import me.TechsCode.UltraPermissions.storage.objects.Permission;
import me.TechsCode.UltraPermissions.storage.objects.User;

/** Effective nodes are valid only until the first membership or node expires. */
public record PermissionSnapshot(PermissionList permissions, long validUntil) {
   /** Keep stable storage order within each holder, independent of the order rules were created. */
   public static PermissionList byHolder(PermissionList rules, List<Holder> priority) {
      var buckets = new LinkedHashMap<Holder, PermissionList>();
      for (Holder holder : priority) buckets.put(holder, new PermissionList());
      for (Permission rule : rules) {
         PermissionList bucket = buckets.get(rule.getHolder());
         if (bucket != null) bucket.add(rule);
      }
      PermissionList result = new PermissionList();
      buckets.values().forEach(result::addAll);
      return result;
   }

   public static PermissionSnapshot of(User user, PermissionList resolved, long now) {
      // Only filter the newly resolved list. Expired storage rows are still needed by maintenance.
      resolved.removeIf(node -> !node.isPermanent() && node.getExpiration() <= now);
      long next = Long.MAX_VALUE;
      for (var group : user.getGroups()) {
         long expiry = user.getGroupExpiry(group);
         if (expiry > now) next = Math.min(next, expiry);
      }
      for (Permission node : resolved) {
         if (!node.isPermanent()) next = Math.min(next, node.getExpiration());
      }
      return new PermissionSnapshot(resolved, next);
   }
}
