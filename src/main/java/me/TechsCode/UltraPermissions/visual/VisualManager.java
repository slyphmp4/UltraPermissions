package me.TechsCode.UltraPermissions.visual;

import java.util.Optional;
import java.util.function.Supplier;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.legacy.task.UpdateEvent;
import me.TechsCode.UltraPermissions.base.legacy.task.UpdateTime;
import me.TechsCode.UltraPermissions.base.visual.Text;
import me.TechsCode.UltraPermissions.hooks.UpermsPlaceholder;
import me.TechsCode.UltraPermissions.migration.MigrationAssistant;
import me.TechsCode.UltraPermissions.storage.collection.GroupList;
import me.TechsCode.UltraPermissions.storage.objects.Group;
import me.TechsCode.UltraPermissions.storage.objects.User;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.Plugin;

public class VisualManager implements Listener {
   private final UltraPermissions plugin;
   private final Supplier<VisualRegistry> registry;

   public VisualManager(UltraPermissions plugin) {
      this(plugin, () -> plugin.getVisualRegistry().get());
   }

   public VisualManager(UltraPermissions var1, VisualRegistry var2) {
      this(var1, () -> var2);
   }

   private VisualManager(UltraPermissions var1, Supplier<VisualRegistry> var2) {
      this.plugin = var1;
      this.registry = var2;
      Bukkit.getPluginManager().registerEvents(this, (Plugin)var1.getBootstrap());
   }

   @EventHandler
   public void chat(AsyncPlayerChatEvent var1) {
      if (!MigrationAssistant.isMigrating()) {
         Player player = var1.getPlayer();
         GroupList active = this.plugin.getUsers().uuid(player.getUniqueId())
            .map(User::getActiveGroups).orElseGet(GroupList::new)
            .servers(true, this.plugin.getThisServer().map(server -> server.getName()).orElse(null))
            .worlds(true, player.getWorld().getName()).bestToWorst();
         String format = active.stream().map(Group::getFormat)
            .filter(value -> value != null && !"none".equalsIgnoreCase(value))
            .findFirst().orElseGet(() -> this.registry.get().getFormat(VisualType.CHAT));
         if (format != null) {
            String text = this.replacePlaceholders(player, format).replace("%", "%%").replace("{Message}", "%2$s");
            var1.setFormat(ChatColor.translateAlternateColorCodes('&', Text.hexColor(text)));
         }
      }
   }

   @EventHandler
   public void update(UpdateEvent var1) {
      if (!MigrationAssistant.isMigrating()) {
         if (var1.getUpdateTime() == UpdateTime.SLOWER) {
            if (this.registry.get().getFormat(VisualType.TABLIST) != null || this.registry.get().getFormat(VisualType.DISPLAY_NAME) != null) {
               for (Player player : Bukkit.getOnlinePlayers()) {
                  this.plugin.runForIfNeeded(player, () -> this.updateNames(player));
               }
            }
         }
      }
   }

   private void updateNames(Player player) {
      if (!player.isOnline() || MigrationAssistant.isMigrating()) return;
      String tabName = this.registry.get().getFormat(VisualType.TABLIST);
      String displayName = this.registry.get().getFormat(VisualType.DISPLAY_NAME);
      if (tabName != null) player.setPlayerListName(this.replacePlaceholders(player, tabName));
      if (displayName != null) player.setDisplayName(this.replacePlaceholders(player, displayName));
   }

   private String replacePlaceholders(Player var1, String var2) {
      Optional var3 = this.plugin.getUsers().uuid(var1.getUniqueId());
      if (!var3.isPresent()) {
         return var2;
      }

      for (UpermsPlaceholder var7 : UltraPermissions.placeholders) {
         var2 = var2.replace(var7.getNativePlaceholder(), var7.get((User)var3.get(), this.plugin.getThisServer().orElse(null)));
      }

      var2 = this.plugin.replacePlaceholders(var1, var2);
      var2 = var2.replace("{Player}", var1.getName());
      var2 = var2.replace("{DisplayName}", var1.getDisplayName());
      return var2.trim();
   }
}
