package me.TechsCode.UltraPermissions.base.registry;

import me.TechsCode.UltraPermissions.base.TechPlugin;
import me.TechsCode.UltraPermissions.base.storage.implementations.LocalFile;
import me.TechsCode.UltraPermissions.base.storage.implementations.MySQL;

public class Registry {
   private TechPlugin<?> plugin;
   private RegistryStorage local;
   private RegistryStorage global;

   public Registry(TechPlugin<?> var1) {
      super();
      this.plugin = var1;
      this.local = new RegistryStorage(var1, LocalFile.class);
   }

   private synchronized void startRemoteRegistry() {
      if (this.global == null) {
         this.global = this.plugin.getMySQLManager() != null && this.plugin.getMySQLManager().isEnabled()
            ? new RegistryStorage(this.plugin, MySQL.class)
            : null;
      }
   }

   private static <T extends RegistryStorable> T instantiate(Class<? extends T> type) {
      try {
         return type.getDeclaredConstructor().newInstance();
      } catch (ReflectiveOperationException failure) {
         throw new IllegalStateException("Cannot create registry " + type.getName(), failure);
      }
   }

   public <T extends RegistryStorable> BiRegistry<T> register(Class<? extends T> type) {
      this.startRemoteRegistry();
      T localValue = this.register(instantiate(type), RegistrationChoice.LOCAL);
      T globalValue = this.global == null ? null : this.register(instantiate(type), RegistrationChoice.GLOBAL);
      return new BiRegistry<>(localValue, globalValue);
   }

   public <T extends RegistryStorable> BiRegistry<T> register(T value) {
      this.startRemoteRegistry();
      T remote = null;
      if (this.global != null) {
         // Each storable owns one storage entry. Prepare a second instance before
         // loading the local state so it cannot become the global default.
         @SuppressWarnings("unchecked")
         Class<? extends T> type = (Class<? extends T>)value.getClass();
         remote = instantiate(type);
         remote.setState(value.getState().deepCopy());
      }
      T localValue = this.register(value, RegistrationChoice.LOCAL);
      return new BiRegistry<>(localValue, remote == null ? null : this.register(remote, RegistrationChoice.GLOBAL));
   }

   public <T extends RegistryStorable> T register(Class<? extends T> type, RegistrationChoice choice) {
      return this.register(instantiate(type), choice);
   }

   public <T extends RegistryStorable> T register(T value, RegistrationChoice choice) {
      if (choice != RegistrationChoice.LOCAL) this.startRemoteRegistry();
      RegistryStorage storage = switch (choice) {
         case LOCAL -> this.local;
         case GLOBAL -> this.global;
         case GLOBAL_IF_AVAILABLE -> this.global != null ? this.global : this.local;
      };
      if (storage == null) return null;
      RegistryStorageEntry entry = storage.retrieve(new RegistryStorageEntry(value.getKey(), value.getState()));
      value.setState(entry.getState().deepCopy());
      value.setStorageEntry(entry);
      return value;
   }
}
