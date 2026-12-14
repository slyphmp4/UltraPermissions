package me.TechsCode.UltraPermissions.commands.requirements;

import java.util.List;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.command.Requirement;
import me.TechsCode.UltraPermissions.base.command.requirements.PermissionRequirement;
import me.TechsCode.UltraPermissions.base.networking.NServer;
import me.TechsCode.UltraPermissions.storage.collection.GroupList;
import me.TechsCode.UltraPermissions.storage.objects.User;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class GrantGroupsRequirement implements Requirement {
   private final UltraPermissions plugin;

   public GrantGroupsRequirement(UltraPermissions var1) {
      super();
      this.plugin = var1;
   }

   @Override
   public boolean isMatching(CommandSender var1, Player var2, List<String> var3) {
      return var2 == null
         || this.plugin.getUsers().uuid(var2.getUniqueId())
            .map(user -> user.isSuperadmin() || activeGroups(this.plugin, user, var2).stream()
               .anyMatch(group -> !group.getGrantGroups().isEmpty()))
            .orElse(false);
   }

   public static GroupList activeGroups(UltraPermissions plugin, User user, Player player) {
      var world = player.getWorld();
      return user.getActiveGroups().servers(true, plugin.getThisServer().map(NServer::getName).orElse(null))
         .worlds(true, world == null ? null : world.getName());
   }

   @Override
   public void onUnmatched(CommandSender var1, Player var2) {
      var1.sendMessage(this.plugin.getPrefix() + PermissionRequirement.NO_PERMISSION_MESSAGE);
   }
}
