package me.TechsCode.UltraPermissions.transfer;

import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.storage.implementations.StorageTransfer;

class TransferStorageGroup {
   private final UltraPermissions plugin;
   private final boolean mysql;
   private long lastWrite = System.currentTimeMillis();

   public TransferStorageGroup(UltraPermissions plugin, boolean mysql) {
      this.plugin = plugin;
      this.mysql = mysql;
   }

   public void copyTo(TransferStorageGroup destination) {
      if (this.mysql == destination.mysql || this.plugin != destination.plugin) {
         throw new IllegalArgumentException("Transfer requires different backends of the same plugin");
      }
      StorageTransfer.copy(this.plugin, destination.mysql);
      destination.lastWrite = System.currentTimeMillis();
   }

   public long getLastWrite() {
      return this.lastWrite;
   }
}
