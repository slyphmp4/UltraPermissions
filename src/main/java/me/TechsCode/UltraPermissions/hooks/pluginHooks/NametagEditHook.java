package me.TechsCode.UltraPermissions.hooks.pluginHooks;

import java.lang.reflect.Method;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.networking.NServer;
import me.TechsCode.UltraPermissions.events.group.GroupPrefixChangeEvent;
import me.TechsCode.UltraPermissions.events.group.GroupSuffixChangeEvent;
import me.TechsCode.UltraPermissions.events.user.UserGroupAddedEvent;
import me.TechsCode.UltraPermissions.events.user.UserGroupRemovedEvent;
import me.TechsCode.UltraPermissions.events.user.UserPrefixChangeEvent;
import me.TechsCode.UltraPermissions.events.user.UserSuffixChangeEvent;
import me.TechsCode.UltraPermissions.hooks.placeholders.PrefixPlaceholder;
import me.TechsCode.UltraPermissions.hooks.placeholders.SuffixPlaceholder;
import me.TechsCode.UltraPermissions.storage.objects.User;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

public class NametagEditHook implements Listener {
   private final UltraPermissions plugin;
   private final Object api;
   private final Method setNametag;
   private volatile boolean available = true;

   public NametagEditHook(UltraPermissions plugin) {
      this.plugin = plugin;
      // Use the optional provider's public API from its own class loader. No old
      // NametagEdit implementation has to be bundled or loaded at compile time.
      Plugin provider = Bukkit.getPluginManager().getPlugin("NametagEdit");
      if (provider == null) throw new IllegalStateException("NametagEdit is unavailable");
      try {
         Method getter = provider.getClass().getMethod("getApi");
         this.api = getter.invoke(provider);
         if (this.api == null) throw new IllegalStateException("NametagEdit is not ready");
         this.setNametag = getter.getReturnType().getMethod("setNametag", Player.class, String.class, String.class);
      } catch (ReflectiveOperationException failure) {
         throw new IllegalStateException("Unsupported NametagEdit API", failure);
      }
      Bukkit.getPluginManager().registerEvents(this, plugin.getBootstrap());
      Bukkit.getOnlinePlayers().forEach(this::schedule);
   }

   public void unhook() {
      this.available = false;
      HandlerList.unregisterAll(this);
   }

   private void schedule(User user) {
      if (!this.available || user == null) return;
      Player player = Bukkit.getPlayer(user.getUuid());
      if (player != null) this.schedule(player);
   }

   private void schedule(Player player) {
      if (!this.available) return;
      this.plugin.getSpigotScheduler().runForLater(player, () -> {
         if (!this.available || !player.isOnline() || !Bukkit.getPluginManager().isPluginEnabled("NametagEdit")
               || !this.plugin.getVisualRegistry().get().isEditingNametags()) return;
         this.plugin.getUsers().uuid(player.getUniqueId()).ifPresent(user -> this.update(player, user));
      }, 5L);
   }

   private void update(Player player, User user) {
      try {
         NServer server = this.plugin.getThisServer().orElse(null);
         String prefix = ChatColor.translateAlternateColorCodes('&', new PrefixPlaceholder().get(user, server));
         String suffix = ChatColor.translateAlternateColorCodes('&', new SuffixPlaceholder().get(user, server));
         this.setNametag.invoke(this.api, player, prefix.isEmpty() ? "" : prefix + " ", suffix.isEmpty() ? "" : " " + suffix);
      } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
         this.available = false;
         this.plugin.log("NametagEdit integration disabled (" + unavailable.getClass().getSimpleName() + ").");
      }
   }

   @EventHandler public void onJoin(PlayerJoinEvent event) { this.schedule(event.getPlayer()); }
   @EventHandler public void onWorldChange(PlayerChangedWorldEvent event) { this.schedule(event.getPlayer()); }
   @EventHandler public void onUserPrefixChange(UserPrefixChangeEvent event) { this.schedule(event.getUser()); }
   @EventHandler public void onUserSuffixChange(UserSuffixChangeEvent event) { this.schedule(event.getUser()); }
   @EventHandler public void onGroupPrefixChange(GroupPrefixChangeEvent event) { event.getGroup().getUsers().forEach(this::schedule); }
   @EventHandler public void onGroupSuffixChange(GroupSuffixChangeEvent event) { event.getGroup().getUsers().forEach(this::schedule); }
   @EventHandler public void onGroupAdd(UserGroupAddedEvent event) { this.schedule(event.getUser()); }
   @EventHandler public void onGroupRemove(UserGroupRemovedEvent event) { this.schedule(event.getUser()); }
}
