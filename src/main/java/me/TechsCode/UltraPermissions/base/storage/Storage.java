package me.TechsCode.UltraPermissions.base.storage;

import java.lang.reflect.InvocationTargetException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import me.TechsCode.UltraPermissions.base.TechPlugin;
import me.TechsCode.UltraPermissions.base.reflection.ClassInstanceCreator;
import me.TechsCode.UltraPermissions.base.storage.syncing.SyncingAgent;
import me.TechsCode.UltraPermissions.dependencies.commons.lang3.function.TriConsumer;
import me.TechsCode.UltraPermissions.dependencies.gson.JsonObject;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public abstract class Storage<STORABLE extends Storable> {
   protected TechPlugin<?> plugin;
   private final me.TechsCode.UltraPermissions.base.security.SyncBudget syncBudget = new me.TechsCode.UltraPermissions.base.security.SyncBudget();
   private final Class<STORABLE> storable;
   private long revision;
   private boolean refreshScheduled;
   private int consecutiveFailures;
   private StorageImplementation implementation;
   private SyncingAgent syncingAgent;
   protected Map<String, STORABLE> instances;
   protected Map<String, STORABLE> instancesView;
   protected List<TriConsumer<@NotNull StorageChangeType, String, @Nullable STORABLE>> observers;

   public Storage(final TechPlugin<?> var1, String var2, final Class<STORABLE> var3, Class<? extends StorageImplementation> var4, boolean var5) {
      super();
      this.plugin = var1;
      this.storable = var3;

      try {
         this.implementation = (StorageImplementation)var4.getConstructor(TechPlugin.class, String.class).newInstance(var1, var2);
      } catch (InstantiationException | IllegalAccessException | NoSuchMethodException | InvocationTargetException var7) {
         throw new StorageStartupException("Cannot initialize storage " + var2, var7);
      }

      this.syncingAgent = this.implementation.hasMultiServerSupport() && var5 ? var1.getSyncingAgent() : new SyncingAgent.EmptyAgent();
      this.observers = new CopyOnWriteArrayList<>();
      this.instances = new java.util.concurrent.ConcurrentHashMap<>();
      this.instancesView = Collections.unmodifiableMap(this.instances);
      try {
         this.implementation.read("*", new ReadCallback() {
            @Override
            public void onSuccess(HashMap<String, JsonObject> var1x) {
               try {
                  Storage.this.createInstances(var1x);
               } catch (RuntimeException invalidState) {
                  throw new StorageStartupException("Invalid persisted state in storage " + var2, invalidState);
               }
            }

            @Override
            public void onFailure(Exception var1x) {
               throw new StorageStartupException("Cannot read configured storage " + var2, var1x);
            }
         });
      } catch (StorageStartupException failure) {
         throw failure;
      } catch (RuntimeException failure) {
         throw new StorageStartupException("Cannot load storage " + var2, failure);
      }
      this.syncingAgent.register(this);
   }

   protected void instancesChanged(StorageChangeType var1, String var2, @Nullable STORABLE var3) {
      for (TriConsumer var5 : this.observers) {
         var5.accept(var1, var2, var3);
      }
   }

   private void createInstances(Map<String, JsonObject> var1) {
      for (Entry var3 : var1.entrySet()) {
         Storable var4 = ClassInstanceCreator.create(this.storable);

         try {
            var4.onMount(this.plugin);
            var4.setKey((String)var3.getKey());
            var4.setState((JsonObject)var3.getValue(), this.plugin);
            var4.setLastSyncedState((JsonObject)var3.getValue());
            var4.setStorage(this);
            this.onMount((STORABLE)var4);
            String var5 = (String)var3.getKey();
            this.instances.put(var5, (STORABLE)var4);
            this.instancesChanged(StorageChangeType.ADDED, var5, (STORABLE)var4);
         } catch (Exception var6) {
            // Never dump storage state (which may include secrets) into diagnostics.
            this.plugin.log("Error with Storage " + this.getModelName() + " with key " + (String)var3.getKey() + ":");
            throw var6;
         }
      }
   }

   public void syncFromDatabase(String key) {
      if (!me.TechsCode.UltraPermissions.base.security.MessagePolicy.storageKey(key)) return;
      boolean accepted = this.syncBudget.submit(this.plugin.getScheduler()::runAsync, key, () -> {
         long beforeRead = this.plugin.writeModelResult(() -> this.revision);
         this.implementation.read(key, new ReadCallback() {
            @Override
            public void onSuccess(HashMap<String, JsonObject> rows) {
               Storage.this.plugin.getScheduler().run(() -> {
                  try {
                     Storage.this.applyRefresh(key, rows, beforeRead);
                  } catch (RuntimeException invalid) {
                     Storage.this.refreshFailed(invalid);
                  }
               });
            }

            @Override
            public void onFailure(Exception failure) {
               Storage.this.refreshFailed(failure);
            }
         });
      });
      // A burst of distinct user changes can exhaust the process-wide budget.
      // Coalesce overflow into one subsequent authoritative read per table.
      if (!accepted) this.scheduleRefresh(20L);
   }

   private synchronized void refreshFailed(Exception failure) {
      if (this.refreshScheduled) return;
      this.consecutiveFailures = Math.min(6, this.consecutiveFailures + 1);
      this.plugin.log("Cannot refresh " + this.getModelName() + " (" + failure.getClass().getSimpleName() + "). Retrying.");
      this.scheduleRefresh(20L << this.consecutiveFailures);
   }

   private synchronized void scheduleRefresh(long ticks) {
      if (this.refreshScheduled) return;
      this.refreshScheduled = true;
      try {
         this.plugin.getScheduler().runTaskLater(() -> {
            synchronized (Storage.this) {
               Storage.this.refreshScheduled = false;
            }
            this.syncFromDatabase("*");
         }, ticks);
      } catch (RuntimeException rejected) {
         this.refreshScheduled = false;
         throw rejected;
      }
   }

   private void applyRefresh(String key, Map<String, JsonObject> rows, long beforeRead) {
      this.plugin.writeModel(() -> {
         if (this.revision != beforeRead) {
            // A write or another refresh overlapped the read. Fetch the latest state before applying it.
            this.scheduleRefresh(1L);
            return;
         }

         // Validate every changed row before touching a live user, permission or
         // group. A malformed record must not leave the first half of a refresh applied.
         Map<String, JsonObject> changed = new HashMap<>();
         for (Entry<String, JsonObject> row : rows.entrySet()) {
            STORABLE existing = this.instances.get(row.getKey());
            if (existing != null && existing.getState().equals(row.getValue())) continue;
            STORABLE candidate = ClassInstanceCreator.create(this.storable);
            candidate.onMount(this.plugin);
            candidate.setKey(row.getKey());
            candidate.setState(row.getValue().deepCopy(), this.plugin);
            changed.put(row.getKey(), row.getValue());
         }
         for (Entry<String, JsonObject> row : changed.entrySet()) {
            STORABLE instance = this.instances.get(row.getKey());
            if (instance == null) {
               this.createInstances(Map.of(row.getKey(), row.getValue()));
            } else {
               instance.setState(row.getValue(), this.plugin);
               instance.setLastSyncedState(row.getValue());
            }
         }
         if ("*".equals(key)) {
            for (String current : List.copyOf(this.instances.keySet())) {
               if (!rows.containsKey(current)) this.removeRefreshedRow(current);
            }
         } else if (rows.isEmpty()) {
            this.removeRefreshedRow(key);
         }

         if ("*".equals(key)) {
            synchronized (this) { this.consecutiveFailures = 0; }
         }
         this.revision++;
         this.onDataSynchronization();
      });
   }

   private void removeRefreshedRow(String key) {
      STORABLE removed = this.instances.remove(key);
      if (removed != null) {
         removed.setStorage(null);
         this.instancesChanged(StorageChangeType.REMOVED, key, removed);
      }
   }

   public Collection<STORABLE> get() {
      return this.instances.values();
   }

   public final boolean containsKey(String key) {
      return this.instancesView.containsKey(key);
   }

   final STORABLE findByKey(String key) {
      return this.instancesView.get(key);
   }

   void update(final Storable var1, JsonObject var2) {
      this.revision++;
      JsonObject lastSynced = var1.getLastSyncedState();
      STORABLE previous = null;
      if (lastSynced != null) {
         Storable copy = ClassInstanceCreator.create(this.storable);
         copy.onMount(this.plugin);
         copy.setKey(var1.getKey());
         copy.setState(lastSynced.deepCopy(), this.plugin);
         previous = (STORABLE)copy;
      }
      final STORABLE beforeChange = previous;

      this.implementation.update(var1.getKey(), var2, new WriteCallback() {
         @Override
         public void onSuccess() {
            // Never acknowledge a stale asynchronous write as the newest state.
            if (var1.getState().toString().equals(var2.toString())) {
               var1.setLastSyncedState(var2);
            }
            if (beforeChange != null) {
               Storage.this.onChange(beforeChange, (STORABLE)var1);
            }
            Storage.this.syncingAgent.notifyNewDataChanges(Storage.this, var1.getKey());
         }

         @Override
         public void onFailure(Exception failure) {
            // The object has already changed in memory. Cached grants must reflect revocations
            // even while the last durable state is kept for a later retry.
            if (Storage.this.plugin instanceof me.TechsCode.UltraPermissions.StorageController controller) {
               controller.onDataModification();
            }
            Storage.this.plugin.log("Could not persist '" + var1.getKey() + "' of '" + Storage.this.storable.getName() + "': " + failure.getMessage());
            Storage.this.plugin.log("Changes remain in memory but are NOT saved. Fix storage and retry; do not restart until backed up.");
         }
      });
   }

   void destroy(final Storable var1) {
      this.revision++;
      this.implementation.destroy(var1.getKey(), new WriteCallback() {
         @Override
         public void onSuccess() {
            Storage.this.instances.remove(var1.getKey(), (STORABLE)var1);
            var1.setStorage(null);
            Storage.this.instancesChanged(StorageChangeType.REMOVED, var1.getKey(), null);
            Storage.this.onDestroy((STORABLE)var1);
            Storage.this.syncingAgent.notifyNewDataChanges(Storage.this, var1.getKey());
         }

         @Override
         public void onFailure(Exception failure) {
            Storage.this.plugin.log("Could not delete '" + var1.getKey() + "' of '" + Storage.this.storable.getName() + "': " + failure.getMessage());
            Storage.this.plugin.log("The object remains available in memory; no deletion was acknowledged.");
         }
      });
   }

   public STORABLE create(final STORABLE var1) {
      return this.plugin.writeModelResult(() -> this.createLocked(var1));
   }

   public STORABLE createWithNumericId(IntFunction<STORABLE> factory) {
      return this.plugin.writeModelResult(() -> {
         int candidate = this.getNextNumericId();
         for (int attempt = 0; attempt < 8; attempt++) {
            try {
               return this.createLocked(factory.apply(candidate));
            } catch (KeyConflict conflict) {
               int highest = Math.max(candidate, this.implementation.highestNumericKey());
               candidate = Math.addExact(highest, 1);
            }
         }
         throw new IllegalStateException("Could not reserve a unique ID for " + this.getModelName());
      });
   }

   protected static final class KeyConflict extends IllegalStateException {
      private KeyConflict(String key, Exception cause) {
         super("Storage key is already in use: " + key, cause);
      }
   }

   /** User and registry defaults are only applied by the node that won the initial INSERT. */
   protected STORABLE createOrLoad(STORABLE value, Consumer<STORABLE> onCreated) {
      return this.plugin.writeModelResult(() -> {
         String key = value.getKey();
         STORABLE present = this.instances.get(key);
         if (present != null) return present;
         STORABLE created;
         try {
            created = this.createLocked(value);
         } catch (KeyConflict conflict) {
            this.implementation.read(key, new ReadCallback() {
               @Override
               public void onSuccess(HashMap<String, JsonObject> rows) {
                  if (rows.size() != 1 || !rows.containsKey(key)) throw conflict;
                  Storage.this.createInstances(rows);
                  Storage.this.onDataSynchronization();
               }

               @Override
               public void onFailure(Exception failure) {
                  throw new IllegalStateException("Could not load an existing record for " + key, failure);
               }
            });
            STORABLE existing = this.instances.get(key);
            if (existing == null) throw conflict;
            return existing;
         }
         onCreated.accept(created);
         return created;
      });
   }

   private STORABLE createLocked(final STORABLE var1) {
      this.revision++;
      var1.onMount(this.plugin);
      var1.setStorage(this);
      this.onMount(var1);
      final String key = var1.getKey();
      final JsonObject state = var1.getState();
      this.implementation.create(key, state, new WriteCallback() {
         @Override
         public void onSuccess() {
            var1.setLastSyncedState(state);
            STORABLE previous = Storage.this.instances.put(key, var1);
            if (previous != null && previous != var1) previous.setStorage(null);
            Storage.this.instancesChanged(StorageChangeType.ADDED, key, var1);
            Storage.this.onCreation(var1);
            Storage.this.syncingAgent.notifyNewDataChanges(Storage.this, key);
         }

         @Override
         public void onFailure(Exception failure) {
            var1.setStorage(null);
            if (Storage.this.implementation.isDuplicateKey(failure)) throw new KeyConflict(key, failure);
            Storage.this.plugin.log("Could not create '" + key + "' of '" + Storage.this.storable.getName() + "': " + failure.getMessage());
            throw new IllegalStateException("Storage creation failed for " + key, failure);
         }
      });
      return var1;
   }

   public int getNextNumericId() {
      return Math.addExact(this.instancesView.keySet().stream().mapToInt(Integer::parseInt).max().orElse(0), 1);
   }

   public Class<STORABLE> getModel() {
      return this.storable;
   }

   public String getModelName() {
      return this.getModel().getName();
   }

   public abstract void onMount(STORABLE var1);

   public abstract void onCreation(STORABLE var1);

   public abstract void onChange(STORABLE var1, STORABLE var2);

   public abstract void onDestroy(STORABLE var1);

   public abstract void onDataSynchronization();
}
