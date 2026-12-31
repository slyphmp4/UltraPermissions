package me.TechsCode.UltraPermissions.base.storage.implementations;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.fileconf.AtomicFileSave;
import me.TechsCode.UltraPermissions.base.reflection.ClassInstanceCreator;
import me.TechsCode.UltraPermissions.base.storage.Storable;
import me.TechsCode.UltraPermissions.dependencies.gson.JsonObject;
import me.TechsCode.UltraPermissions.storage.objects.Group;
import me.TechsCode.UltraPermissions.storage.objects.GroupPath;
import me.TechsCode.UltraPermissions.storage.objects.Permission;
import me.TechsCode.UltraPermissions.storage.objects.User;

/** One offline transfer. Registry entries (including credentials) belong to the server. */
public final class StorageTransfer {
   private record Table(String name, Class<? extends Storable> type) {}
   private static final List<Table> TABLES = List.of(
      new Table("Groups", Group.class), new Table("GroupPaths", GroupPath.class),
      new Table("Users", User.class), new Table("Permissions", Permission.class));

   private StorageTransfer() {}

   public static boolean requiresRestart(Throwable failure) {
      for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
         if (cause.getSuppressed().length != 0 || cause instanceof UncertainCommit) return true;
      }
      return false;
   }

   private static final class UncertainCommit extends IllegalStateException {
      private UncertainCommit(SQLException problem) {
         super("Could not confirm a database commit", problem);
      }
   }

   public static void copy(UltraPermissions plugin, boolean toMySQL) {
      transfer(plugin, toMySQL, readFiles(plugin));
   }

   /** Import detached records only after all source accounts are available. */
   public static void replace(UltraPermissions plugin, Collection<Group> groups, Collection<GroupPath> paths,
                              Collection<User> users, Collection<Permission> permissions) {
      Map<Table, Map<String, JsonObject>> source = new LinkedHashMap<>();
      List<Collection<? extends Storable>> records = List.of(groups, paths, users, permissions);
      for (int i = 0; i < TABLES.size(); i++) {
         Table table = TABLES.get(i);
         Map<String, JsonObject> rows = new LinkedHashMap<>();
         for (Storable record : records.get(i)) {
            if (!table.type().isInstance(record) || rows.putIfAbsent(record.getKey(), record.getState()) != null) {
               throw new IllegalArgumentException("Invalid or duplicate record in " + table.name());
            }
         }
         source.put(table, rows);
      }
      if (plugin.getMySQLManager().isEnabled()) {
         transfer(plugin, true, source);
      } else {
         var before = readFiles(plugin);
         validate(plugin, source, before);
         try {
            writeFiles(plugin, before, source);
         } catch (IOException failure) {
            throw new IllegalStateException("Cannot replace local permissions", failure);
         }
      }
   }

   private static Map<Table, Map<String, JsonObject>> readFiles(UltraPermissions plugin) {
      Map<Table, Map<String, JsonObject>> files = new LinkedHashMap<>();
      for (Table table : TABLES) files.put(table, new LocalFile(plugin, table.name()).rows("*"));
      return files;
   }

   private static void transfer(UltraPermissions plugin, boolean toMySQL, Map<Table, Map<String, JsonObject>> files) {
      Map<Table, MySQL> sql = new LinkedHashMap<>();
      // DDL must finish before starting the transaction (it implicitly commits in MySQL).
      for (Table table : TABLES) sql.put(table, new MySQL(plugin, table.name()));
      try (Connection db = plugin.getMySQLManager().getConnection()) {
         if (db == null) throw new SQLException("No database connection");
         db.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
         db.setAutoCommit(false);
         Map<Table, Map<String, JsonObject>> remote = new LinkedHashMap<>();
         try {
            for (Table table : TABLES) {
               MySQL store = sql.get(table);
               store.requireTransactionalTable(db);
               remote.put(table, store.rows(db, "*", toMySQL));
            }
            validate(plugin, toMySQL ? files : remote, toMySQL ? remote : files);
            if (toMySQL) {
               for (Table table : TABLES) {
                  MySQL store = sql.get(table);
                  store.replaceRows(db, remote.get(table), files.get(table));
                  verify(table, files.get(table), store.rows(db, "*", false));
               }
            }
            try {
               db.commit();
            } catch (SQLException failure) {
               // A connection can be lost after the server has committed the changes.
               throw new UncertainCommit(failure);
            }
         } catch (SQLException | RuntimeException failure) {
            try {
               db.rollback();
            } catch (SQLException rollback) {
               failure.addSuppressed(rollback);
            }
            throw failure;
         }
         if (!toMySQL) writeFiles(plugin, files, remote);
      } catch (SQLException | IOException failure) {
         throw new IllegalStateException("Cannot complete storage transfer", failure);
      }
   }

   private static void validate(UltraPermissions plugin, Map<Table, Map<String, JsonObject>> source,
                                Map<Table, Map<String, JsonObject>> target) {
      if (source.values().stream().allMatch(Map::isEmpty) && target.values().stream().anyMatch(rows -> !rows.isEmpty())) {
         throw new IllegalStateException("Refusing to overwrite existing data from an empty source");
      }
      // Exercise the same deserialization as startup. Copy the original JSON, including
      // unknown fields, instead of re-serializing objects against the active group store.
      source.forEach((table, rows) -> rows.forEach((id, state) -> {
         if (!id.matches("[A-Za-z0-9_:-]{1,64}")) throw new IllegalArgumentException("Invalid key in " + table.name());
         Storable value = ClassInstanceCreator.create(table.type());
         value.onMount(plugin);
         value.setKey(id);
         value.setState(state.deepCopy(), plugin);
      }));
   }

   private static void verify(Table table, Map<String, JsonObject> expected, Map<String, JsonObject> actual) {
      if (!expected.equals(actual)) throw new IllegalStateException("Storage verification failed for " + table.name());
   }

   private static void writeFiles(UltraPermissions plugin, Map<Table, Map<String, JsonObject>> before,
                                  Map<Table, Map<String, JsonObject>> next) throws IOException {
      Map<Path, byte[]> backups = new LinkedHashMap<>();
      List<Path> written = new ArrayList<>();
      try {
         for (Table table : TABLES) {
            if (before.get(table).equals(next.get(table))) continue;
            Path path = plugin.getPluginFolder().toPath().resolve(table.name() + ".json");
            LocalFile destination = new LocalFile(plugin, table.name());
            verify(table, before.get(table), destination.rows("*"));
            backups.put(path, Files.notExists(path) ? null : Files.readAllBytes(path));
            destination.replaceRows(next.get(table));
            written.add(path);
            verify(table, next.get(table), new LocalFile(plugin, table.name()).rows("*"));
         }
      } catch (IOException | RuntimeException failure) {
         for (Path path : written) {
            try {
               byte[] original = backups.get(path);
               if (original == null) Files.deleteIfExists(path);
               else AtomicFileSave.save(path.toFile(), tmp -> Files.write(tmp.toPath(), original));
            } catch (IOException | RuntimeException restore) {
               failure.addSuppressed(restore);
            }
         }
         throw failure;
      }
   }
}
