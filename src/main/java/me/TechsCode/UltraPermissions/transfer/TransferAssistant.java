package me.TechsCode.UltraPermissions.transfer;

import java.util.concurrent.atomic.AtomicBoolean;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.migration.MigrationAssistant;
import org.bukkit.event.HandlerList;
import me.TechsCode.UltraPermissions.base.translations.Phrase;
import me.TechsCode.UltraPermissions.base.visual.Colors;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerLoginEvent.Result;
import org.bukkit.plugin.Plugin;

public class TransferAssistant implements Listener {
   private static final Phrase KICK_MESSAGE = Phrase.create(
      "transferAssistant.kickMessage", "UltraPermissions will now convert data. The server will shut down when complete", Colors.GRAY
   );
   private static final Phrase LOGIN_MESSAGE = Phrase.create(
      "transferAssistant.loginMessage", "Ultra Permissions is currently transferring. Wait until the server is stopped.", Colors.GRAY
   );

   private static final AtomicBoolean ACTIVE = new AtomicBoolean();

   public static boolean isTransferring() {
      return ACTIVE.get();
   }

   public TransferAssistant(UltraPermissions plugin, boolean toMySQL) {
      synchronized (MigrationAssistant.class) {
         if (MigrationAssistant.isMigrating() || !ACTIVE.compareAndSet(false, true)) {
            plugin.log("A migration or storage transfer is already in progress.");
            return;
         }
      }
      try {
         Bukkit.getPluginManager().registerEvents(this, (Plugin)plugin.getBootstrap());
         plugin.afterDisconnectingPlayers(KICK_MESSAGE.get(), () -> this.transfer(plugin, toMySQL));
      } catch (RuntimeException failure) {
         this.release();
         throw failure;
      }
   }

   private void transfer(UltraPermissions plugin, boolean toMySQL) {
      try {
         plugin.log("Transferring from " + (toMySQL ? "File to MySQL" : "MySQL to File"));
         new TransferStorageGroup(plugin, !toMySQL).copyTo(new TransferStorageGroup(plugin, toMySQL));
         plugin.log("Verified groups, group paths, users and permissions. Stopping server.");
         plugin.getScheduler().run(Bukkit::shutdown);
      } catch (RuntimeException failure) {
         // Never log row contents, JDBC URLs or credentials.
         plugin.log("Storage transfer failed (" + failure.getClass().getSimpleName() + "). Check both stores before retrying.");
         if (me.TechsCode.UltraPermissions.base.storage.implementations.StorageTransfer.requiresRestart(failure)) {
            plugin.log("Storage rollback could not be confirmed. Stopping server.");
            plugin.getScheduler().run(Bukkit::shutdown);
         } else {
            this.release();
         }
      }
   }

   private void release() {
      HandlerList.unregisterAll(this);
      ACTIVE.set(false);
   }

   @EventHandler
   public void login(PlayerLoginEvent var1) {
      var1.disallow(Result.KICK_OTHER, LOGIN_MESSAGE.get());
   }
}
