package me.TechsCode.UltraPermissions.base.storage.implementations;

import java.io.File;
import java.util.Map;
import java.util.HashMap;
import me.TechsCode.UltraPermissions.base.TechPlugin;
import me.TechsCode.UltraPermissions.base.fileconf.FileConfiguration;
import me.TechsCode.UltraPermissions.base.storage.ReadCallback;
import me.TechsCode.UltraPermissions.base.storage.StorageImplementation;
import me.TechsCode.UltraPermissions.base.storage.WriteCallback;
import me.TechsCode.UltraPermissions.dependencies.gson.JsonObject;

public class LocalFile extends StorageImplementation {
   private File file;
   private FileConfiguration configuration;

   public LocalFile(TechPlugin var1, String var2) {
      super(var1, var2, false);
      this.file = new File(var1.getPluginFolder().getAbsolutePath() + "/" + var2 + ".json");
      this.configuration = new FileConfiguration(var1, this.file);
   }

   @Override
   public void destroy(String var1, WriteCallback var2) {
      this.saveChange(var1, null, var2);
   }

   @Override
   public void create(String var1, JsonObject var2, WriteCallback var3) {
      this.update(var1, var2, var3);
   }

   @Override
   public void update(String var1, JsonObject var2, WriteCallback var3) {
      String encoded = StorageCodec.encode(var2);
      this.saveChange(var1, encoded, var3);
   }

   private void saveChange(String key, String value, WriteCallback callback) {
      synchronized (this) {
         Object previous = this.configuration.get(key);
         try {
            this.configuration.set(key, value);
            this.configuration.save();
         } catch (RuntimeException failure) {
            this.configuration.set(key, previous);
            callback.onFailure(failure);
            return;
         }
         callback.onSuccess();
      }
   }

   // Only for the offline transfer. Publish a whole table with one atomic file replacement.
   void replaceRows(Map<String, JsonObject> rows) {
      synchronized (this) {
         FileConfiguration next = new FileConfiguration(this.plugin, this.file);
         for (String key : java.util.Set.copyOf(next.getKeys(false))) next.set(key, null);
         rows.forEach((key, state) -> next.set(key, StorageCodec.encode(state)));
         next.save();
         this.configuration = next;
      }
   }

   HashMap<String, JsonObject> rows(String key) {
      synchronized (this) {
         HashMap<String, JsonObject> rows = new HashMap<>();
         try {
            java.util.Set<String> keys = "*".equals(key) ? this.configuration.getKeys(false)
               : this.configuration.get(key) == null ? java.util.Set.of() : java.util.Set.of(key);
            for (String id : keys) rows.put(id, StorageCodec.decode(this.configuration.getString(id)));
         } catch (RuntimeException malformed) {
            throw new IllegalStateException("Cannot load storage " + this.file + "; original data was not changed", malformed);
         }
         return rows;
      }
   }

   @Override
   public void read(String key, ReadCallback callback) {
      callback.onSuccess(rows(key));
   }
}
