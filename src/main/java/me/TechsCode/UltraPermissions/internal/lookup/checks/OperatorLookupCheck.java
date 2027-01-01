package me.TechsCode.UltraPermissions.internal.lookup.checks;

import me.TechsCode.UltraPermissions.base.networking.NServer;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.internal.Node;
import me.TechsCode.UltraPermissions.internal.lookup.LookupCheck;
import me.TechsCode.UltraPermissions.internal.lookup.LookupOutcome;
import me.TechsCode.UltraPermissions.internal.lookup.PermissionLookup;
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
      return prepare(false).perform(node);
   }

   /** Scope the personal override once when enumerating a player's effective permissions. */
   public LookupCheck prepare(boolean batch) {
      if (!this.offlinePlayer.isOp()) return new BlankCheck();
      if (!this.plugin.isNegativePermsOverrideEnabled()) return node -> new LookupOutcome(true, "Operator Rights");
      var user = this.plugin.getUsers().uuid(this.offlinePlayer.getUniqueId());
      if (user.isEmpty()) return new BlankCheck();
      String server = this.plugin.getThisServer().map(NServer::getName).orElse(null);
      var personal = user.get().getPermissions().servers(true, server).worlds(true, this.world);
      LookupCheck defined = batch ? DefinedPermissionCheck.indexed(personal)
         : candidate -> DefinedPermissionCheck.evaluate(personal, candidate);
      return node -> {
         LookupOutcome rule = PermissionLookup.resolve(new Node(node), defined);
         return rule.hasSource() && !rule.getResult() ? rule : new LookupOutcome(true, "Operator Rights");
      };
   }
}
