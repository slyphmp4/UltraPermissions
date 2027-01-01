package me.TechsCode.UltraPermissions;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Optional;
import me.TechsCode.UltraPermissions.base.legacy.task.UpdateEvent;
import me.TechsCode.UltraPermissions.base.legacy.task.UpdateTime;
import me.TechsCode.UltraPermissions.internal.ModifiedPermissible;
import me.TechsCode.UltraPermissions.internal.PermissibleInjector;
import me.TechsCode.UltraPermissions.permissionlogger.PermissionLogger;
import me.TechsCode.UltraPermissions.base.update.Updater;
import me.TechsCode.UltraPermissions.storage.collection.GroupList;
import me.TechsCode.UltraPermissions.storage.collection.PermissionList;
import me.TechsCode.UltraPermissions.storage.collection.UserList;
import me.TechsCode.UltraPermissions.storage.objects.Permission;
import me.TechsCode.UltraPermissions.storage.objects.User;
import me.TechsCode.UltraPermissions.storage.objects.UserRankup;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerLoginEvent.Result;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;

public class PluginEvents implements Listener {
   private final UltraPermissions plugin;
   private final PermissionLogger permissionLogger;
   private boolean earlyLoginRegistered;
   private final Map<Player, ModifiedPermissible> permissibleHashMap;

   public PluginEvents(UltraPermissions var1, PermissionLogger var2) {
      super();
      this.plugin = var1;
      this.permissionLogger = var2;
      this.permissibleHashMap = new ConcurrentHashMap<>();
      Bukkit.getOnlinePlayers().forEach(player -> var1.runForIfNeeded(player, () -> this.login(player)));
      Bukkit.getPluginManager().registerEvents(this, (Plugin)var1.getBootstrap());
      // A PlayerLoginEvent listener forces modern Paper to construct a partial Player
      // before validation and disables connection reconfiguration for the entire server.
      if (!supportsReconfiguration() || PlayerLoginEvent.getHandlerList().getRegisteredListeners().length != 0) {
         this.registerEarlyLogin();
      }
      // Initial check also runs without any admin online; never block startup on HTTP.
      this.plugin.getScheduler().runTaskLater(() -> Updater.checkForUpdates(this.plugin), 40L);
   }

   public void login(Player var1) {
      Optional var2 = this.plugin.getUsers().uuid(var1.getUniqueId());
      if (var2.isPresent()) {
         if (!((User)var2.get()).getName().equals(var1.getName())) {
            ((User)var2.get()).setPlayerName(var1.getName());
         }
      } else {
         this.plugin.registerUser(var1.getUniqueId(), var1.getName(), this.plugin.getDefaultGroupAssignOption() == DefaultGroupAssignOption.FIRST_JOIN);
      }

      this.installPermissions(var1, true);
   }

   private void installPermissions(Player player, boolean joined) {
      try {
         ModifiedPermissible permissible = PermissibleInjector.install(player, this.plugin, this.permissionLogger);
         if (joined) this.permissibleHashMap.put(player, permissible);
      } catch (IllegalAccessException failure) {
         throw new IllegalStateException("Cannot install player permissions", failure);
      }
   }

   public Collection<ModifiedPermissible> getPermissibles() {
      return this.permissibleHashMap.values();
   }

   public void close() {
      this.permissibleHashMap.forEach((player, permissions) -> permissions.restore());
      this.permissibleHashMap.clear();
   }

   @EventHandler(priority = EventPriority.MONITOR)
   public void onPluginDisable(org.bukkit.event.server.PluginDisableEvent event) {
      Plugin owner = event.getPlugin();
      if (owner == this.plugin.getBootstrap()) return;
      this.permissibleHashMap.forEach((player, permissions) ->
         this.plugin.runForIfNeeded(player, () -> permissions.removeAttachments(owner)));
   }

   private static boolean supportsReconfiguration() {
      try {
         Class.forName("io.papermc.paper.event.connection.configuration.PlayerConnectionReconfigureEvent",
            false, Bukkit.getServer().getClass().getClassLoader());
         return true;
      } catch (ClassNotFoundException | LinkageError unavailable) {
         return false;
      }
   }

   @EventHandler
   public void onPluginEnable(PluginEnableEvent event) {
      // Retain early checks if another plugin explicitly relies on the legacy event.
      if (!this.earlyLoginRegistered && PlayerLoginEvent.getHandlerList().getRegisteredListeners().length != 0) {
         this.registerEarlyLogin();
      }
   }

   private void registerEarlyLogin() {
      Bukkit.getPluginManager().registerEvent(PlayerLoginEvent.class, this, EventPriority.LOW,
         (listener, event) -> this.login((PlayerLoginEvent)event), (Plugin)this.plugin.getBootstrap());
      this.earlyLoginRegistered = true;
   }

   public void login(PlayerLoginEvent var1) {
      if (var1.getResult() == Result.ALLOWED) {
         // Existing users retain early permission checks without retaining an unjoined Player
         // or writing a new account before the final login decision.
         this.installPermissions(var1.getPlayer(), false);
      }
   }

   @EventHandler(priority = EventPriority.LOWEST)
   public void join(PlayerJoinEvent event) {
      Player player = event.getPlayer();
      this.login(player);
      if (!this.plugin.getAppearanceRegistry().isUpdaterNotificationsEnabled()) {
         return;
      }
      this.plugin.getSpigotScheduler().runForLater(player, () -> {
         if (!player.isOnline() || !this.plugin.getAppearanceRegistry().isUpdaterNotificationsEnabled()) {
            return;
         }
         this.plugin.getUsers().uuid(player.getUniqueId())
            .filter(User::isSuperadmin)
            .ifPresent(user -> Updater.suggestUpdateIfAvailable(this.plugin, player, ignored -> {}, false));
      }, 40L);
   }

   @EventHandler
   public void quit(PlayerQuitEvent var1) {
      this.permissibleHashMap.remove(var1.getPlayer());
   }

   @EventHandler
   public void updateData(UpdateEvent var1) {
      if (me.TechsCode.UltraPermissions.transfer.TransferAssistant.isTransferring()
            || me.TechsCode.UltraPermissions.migration.MigrationAssistant.isMigrating()) return;
      if (var1.getUpdateTime() == UpdateTime.QUARTER_HOUR) {
         // Server-wide automatic checks do not depend on online superadmins.
         Updater.checkForUpdates(this.plugin);
      }
      if (var1.getUpdateTime() == UpdateTime.SEC) {
         this.plugin.getScheduler().run(() -> {
            if (me.TechsCode.UltraPermissions.transfer.TransferAssistant.isTransferring()
                  || me.TechsCode.UltraPermissions.migration.MigrationAssistant.isMigrating()) return;
            GroupList var1x = this.plugin.getGroups();
            UserList var2 = this.plugin.getUsers();
            PermissionList var3 = this.plugin.getPermissions();
            GroupList var4 = var1x.defaults(true);

            for (User var6 : var2) this.plugin.writeRegionalModel(() -> {
               DefaultGroupAssignOption var7 = this.plugin.getDefaultGroupAssignOption();
               boolean var8 = var6.getGroups().isEmpty() && var7 == DefaultGroupAssignOption.NO_GROUP;
               boolean var9 = var7 == DefaultGroupAssignOption.ALWAYS_ASSIGN;
               if (var8 || var9) {
                  var4.stream().filter(var1xx -> !var6.getGroups().contains(var1xx.toStored())).forEach(var6::addGroup);
               }

               var6.getRankups().stream().filter(UserRankup::isExpired).forEach(UserRankup::remove);
            });

            // Scope is evaluated while walking the graph. A scoped role may inherit a
            // global role, and temporarily incompatible links must survive maintenance.
            var3.expired().forEach(permission -> this.plugin.writeRegionalModel(() -> {
               if (permission.isExpired()) permission.remove();
            }));
         });
      }
   }
}
