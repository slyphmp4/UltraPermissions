package me.TechsCode.UltraPermissions.migration;

import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.translations.Phrase;
import me.TechsCode.UltraPermissions.base.visual.Colors;
import me.TechsCode.UltraPermissions.transfer.TransferAssistant;
import org.bukkit.Bukkit;
import org.bukkit.event.HandlerList;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerLoginEvent.Result;
import org.bukkit.plugin.Plugin;

public abstract class MigrationAssistant implements Listener {
   private static volatile boolean migrating;
   private static final Phrase KICK_MESSAGE = Phrase.create(
      "migrationAssistant.kickMessage", "Please remove **%plugin%** after the server has stopped", Colors.GRAY, Colors.YELLOW
   );
   private static final Phrase LOGIN_MESSAGE = Phrase.create("migrationAssistant.loginMessage", "The Server will be back in a few minutes", Colors.GRAY);

   public MigrationAssistant() {
      super();
   }

   public static boolean isMigrating() {
      return migrating;
   }

   public abstract String getPluginName();

   protected abstract void migrate(UltraPermissions var1, Runnable var2);

   public void doMigration(UltraPermissions plugin) {
      synchronized (MigrationAssistant.class) {
         if (migrating || TransferAssistant.isTransferring()) {
            plugin.log("A migration or storage transfer is already in progress.");
            return;
         }
         migrating = true;
      }
      try {
         Bukkit.getPluginManager().registerEvents(this, (Plugin)plugin.getBootstrap());
         plugin.afterDisconnectingPlayers(KICK_MESSAGE.get().replace("%plugin%", this.getPluginName()), () -> {
            try {
               this.migrate(plugin, () -> plugin.getScheduler().run(Bukkit::shutdown));
            } catch (RuntimeException | LinkageError failure) {
               plugin.log("Import failed (" + failure.getClass().getSimpleName() + "). Check source data, storage and provider version.");
               if (failure instanceof UnsupportedOperationException) {
                  plugin.log("Conditional inheritance or unsupported contexts cannot be imported without changing access.");
               }
               if (me.TechsCode.UltraPermissions.base.storage.implementations.StorageTransfer.requiresRestart(failure)) {
                  plugin.log("Storage rollback could not be confirmed. Stopping server.");
                  plugin.getScheduler().run(Bukkit::shutdown);
               } else {
                  this.release();
               }
            }
         });
      } catch (RuntimeException failure) {
         this.release();
         throw failure;
      }
   }

   private void release() {
      HandlerList.unregisterAll(this);
      migrating = false;
   }

   @EventHandler
   public void login(PlayerLoginEvent var1) {
      var1.disallow(Result.KICK_WHITELIST, LOGIN_MESSAGE.get());
   }
}
