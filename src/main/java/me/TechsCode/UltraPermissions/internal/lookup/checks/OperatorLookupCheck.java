package me.TechsCode.UltraPermissions.internal.lookup.checks;

import me.TechsCode.UltraPermissions.base.networking.NServer;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.internal.lookup.LookupCheck;
import me.TechsCode.UltraPermissions.internal.lookup.LookupOutcome;
import org.bukkit.OfflinePlayer;

public class OperatorLookupCheck implements LookupCheck {
   private final OfflinePlayer offlinePlayer;
   private final UltraPermissions plugin;

   private final String world;

   public OperatorLookupCheck(UltraPermissions plugin, OfflinePlayer player) {
      this(plugin, player, player instanceof org.bukkit.entity.Player online && online.getWorld() != null
         ? online.getWorld().getName() : null);
   }

   public OperatorLookupCheck(UltraPermissions plugin, OfflinePlayer player, String world) {
      this.plugin = plugin;
      this.offlinePlayer = player;
      this.world = world;
   }

   @Override
   public LookupOutcome perform(String node) {
      if (!this.offlinePlayer.isOp()) return null;
      if (!this.plugin.isNegativePermsOverrideEnabled()) return new LookupOutcome(true, "Operator Rights");
      String server = this.plugin.getThisServer().map(NServer::getName).orElse(null);
      return this.plugin.getUsers().uuid(this.offlinePlayer.getUniqueId()).map(user -> {
         boolean denied = user.getPermissions().name(node).servers(true, server).worlds(true, this.world)
            .stream().anyMatch(rule -> !rule.isExpired() && !rule.isPositive());
         return new LookupOutcome(!denied, "Operator Rights");
      }).orElse(null);
   }
}
