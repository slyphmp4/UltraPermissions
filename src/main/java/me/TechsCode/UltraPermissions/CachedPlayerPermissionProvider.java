package me.TechsCode.UltraPermissions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import me.TechsCode.UltraPermissions.internal.lookup.LookupCheck;
import me.TechsCode.UltraPermissions.internal.lookup.LookupOutcome;
import me.TechsCode.UltraPermissions.internal.lookup.PermissionLookup;
import me.TechsCode.UltraPermissions.internal.lookup.checks.BlankCheck;
import me.TechsCode.UltraPermissions.internal.lookup.checks.DefaultPermissionCheck;
import me.TechsCode.UltraPermissions.internal.lookup.checks.DefinedPermissionCheck;
import me.TechsCode.UltraPermissions.internal.lookup.checks.OperatorLookupCheck;
import me.TechsCode.UltraPermissions.storage.objects.Permission;
import org.bukkit.OfflinePlayer;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import me.TechsCode.UltraPermissions.base.networking.NServer;
import me.TechsCode.UltraPermissions.internal.PermissionSnapshot;
import me.TechsCode.UltraPermissions.storage.collection.GroupList;
import me.TechsCode.UltraPermissions.storage.collection.PermissionList;
import me.TechsCode.UltraPermissions.storage.objects.Holder;
import me.TechsCode.UltraPermissions.storage.objects.User;

public class CachedPlayerPermissionProvider {
   // Vault and PlaceholderAPI can query arbitrarily many offline players.
   // Keep only the 2048 most recently used users to avoid indefinite retention.
   private static final int MAX_ENTRIES = 2048;
   private Optional<NServer> thisServer;
   private final UltraPermissions plugin;
   private final Map<UUID, CacheEntry> cache = new LinkedHashMap<>(64, 0.75f, true) {
      @Override
      protected boolean removeEldestEntry(Map.Entry<UUID, CacheEntry> oldest) {
         return size() > MAX_ENTRIES;
      }
   };

   public CachedPlayerPermissionProvider(UltraPermissions plugin) {
      this.plugin = plugin;
      this.thisServer = plugin.getThisServer();
   }

   /** Keep Vault and PlaceholderAPI checks consistent, including offline/global queries. */
   public boolean check(OfflinePlayer profile, User user, String world, String node) {
      return this.lookup(profile, user == null ? null : user.getUuid(), world, node,
         this.plugin.isDefaultPermissionsEnabled(), new BlankCheck()).getResult();
   }

   public LookupOutcome lookup(OfflinePlayer profile, UUID uuid, String world, String node,
                               boolean defaults, LookupCheck attachment) {
      if (node == null || node.isBlank()) return new LookupOutcome(false, null);
      String scope = world == null || world.isEmpty() ? null : world;
      return this.plugin.readRegionalModel(() -> {
         PermissionLookup lookup = new PermissionLookup(node) {
            @Override
            public LookupCheck[] getChecks() {
               return new LookupCheck[]{
                  profile != null ? new OperatorLookupCheck(plugin, profile, scope) : new BlankCheck(),
                  attachment,
                  new DefinedPermissionCheck() {
                     @Override
                     public List<Permission> getDefinedPermissions() {
                        return uuid == null ? List.of() : retrieve(uuid, scope);
                     }
                  }
               };
            }
         };
         LookupOutcome explicit = lookup.perform();
         if (!explicit.hasSource() && defaults && profile != null) {
            LookupOutcome fallback = new DefaultPermissionCheck(profile).perform(node);
            if (fallback != null) return fallback;
         }
         return explicit;
      });
   }

   public PermissionList retrieve(UUID uuid, String world) {
      return this.plugin.readRegionalModel(() -> this.retrieveLocked(uuid, world));
   }

   private synchronized PermissionList retrieveLocked(UUID uuid, String world) {
      Optional<NServer> detected = this.plugin.getThisServer();
      if (!thisServer.map(NServer::getName).equals(detected.map(NServer::getName))) {
         thisServer = detected;
         cache.clear();
      }

      long now = System.currentTimeMillis();
      CacheEntry existing = cache.get(uuid);
      if (existing != null && now < existing.validUntil && Objects.equals(existing.world, world)) return existing.list;

      Optional<User> found = this.plugin.getUsers().uuid(uuid);
      if (!found.isPresent()) return new PermissionList();

      String server = thisServer.map(NServer::getName).orElse(null);
      GroupList groups = found.get().getActiveGroups()
         .servers(true, server).worlds(true, world)
         .getWithRecursiveInherits().servers(true, server).worlds(true, world);
      ArrayList<Holder> holders = new ArrayList<>(groups.size() + 1);
      holders.add(Holder.fromUser(found.get()));
      holders.addAll(groups.holders());
      PermissionList resolved = PermissionSnapshot.byHolder(this.plugin.getPermissions(), holders)
         .servers(true, server).worlds(true, world);
      PermissionSnapshot snapshot = PermissionSnapshot.of(found.get(), resolved, now);
      cache.put(uuid, new CacheEntry(snapshot.permissions(), world, snapshot.validUntil()));
      return snapshot.permissions();
   }

   public synchronized void clearCache() {
      cache.clear();
   }

   public class CacheEntry {
      final PermissionList list;
      final String world;
      private final long validUntil;

      public CacheEntry(PermissionList list, String world) {
         this(list, world, Long.MAX_VALUE);
      }

      private CacheEntry(PermissionList list, String world, long validUntil) {
         this.validUntil = validUntil;
         this.list = list;
         this.world = world;
      }
   }
}
