package me.TechsCode.UltraPermissions.base.storage.implementations;

import java.sql.*;
import java.util.HashMap;
import java.util.Map;
import me.TechsCode.UltraPermissions.base.TechPlugin;
import me.TechsCode.UltraPermissions.base.storage.*;
import me.TechsCode.UltraPermissions.dependencies.gson.JsonObject;

public class MySQL extends StorageImplementation {
   private String tableName;
   private static final int QUERY_TIMEOUT_SECONDS = 5;
   private static final int MAX_VALUE_BYTES = StorageCodec.MAX_BYTES;
   private static final int MAX_ROWS = 100000;
   private static final long MAX_TOTAL_VALUE_BYTES = 64L * 1024 * 1024;

   public MySQL(TechPlugin plugin, String model) {
      super(plugin, model, true);
      this.tableName = plugin.getName() + "_" + model;
      table(); // Fixed application identifiers, never interpolated from message data.
      try (Connection connection = connection(); PreparedStatement statement = connection.prepareStatement(
            "CREATE TABLE IF NOT EXISTS " + table() + " (`key` VARCHAR(64) NOT NULL UNIQUE, `value` MEDIUMBLOB) ENGINE=InnoDB")) {
         statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
         statement.execute();
      } catch (SQLException failure) {
         throw new IllegalStateException("Cannot initialize MySQL storage " + model, failure);
      }
   }

   private String table() {
      if (tableName == null || !tableName.matches("[A-Za-z0-9_]{1,64}")) throw new IllegalArgumentException("Invalid SQL table identifier");
      return '`' + tableName + '`';
   }

   private Connection connection() throws SQLException {
      Connection connection = plugin.getMySQLManager().getConnection();
      if (connection == null) throw new SQLException("MySQL is unavailable");
      return connection;
   }

   private static void key(String key) {
      if (key == null || key.isEmpty() || key.length() > 64) throw new IllegalArgumentException("Invalid storage key");
   }

   @Override
   public void destroy(String key, WriteCallback callback) {
      key(key);
      write("DELETE FROM " + table() + " WHERE `key`=?", callback, key);
   }

   @Override
   public void update(String key, JsonObject state, WriteCallback callback) {
      // A remote delete between refresh and update must not silently discard local changes.
      key(key);
      write(upsert(), callback, key, StorageCodec.encode(state));
   }

   @Override
   public void create(String key, JsonObject state, WriteCallback callback) {
      key(key);
      // The UNIQUE key coordinates concurrent creators, even when no player can carry cache messages.
      write("INSERT INTO " + table() + " (`key`,`value`) VALUES (?,?)", callback, key, StorageCodec.encode(state));
   }

   @Override
   protected boolean isDuplicateKey(Exception failure) {
      return failure instanceof SQLException sql && sql.getErrorCode() == 1062 && "23000".equals(sql.getSQLState());
   }

   @Override
   protected int highestNumericKey() {
      // Only used following a collision. A new INSERT must still win the unique-key race.
      try (Connection connection = connection(); PreparedStatement statement = connection.prepareStatement(
            "SELECT COALESCE(MAX(CAST(`key` AS SIGNED)),0) FROM " + table())) {
         statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
         try (ResultSet result = statement.executeQuery()) {
            if (!result.next()) throw new SQLException("Cannot determine highest storage key");
            return result.getInt(1);
         }
      } catch (SQLException failure) {
         throw new IllegalStateException("Cannot allocate a numeric key for " + table(), failure);
      }
   }

   private String upsert() {
      return "INSERT INTO " + table() + " (`key`,`value`) VALUES (?,?) ON DUPLICATE KEY UPDATE `value`=VALUES(`value`)";
   }

   @Override
   public void read(String key, ReadCallback callback) {
      key(key);
      HashMap<String, JsonObject> found;
      try (Connection connection = connection()) {
         found = rows(connection, key, false);
      } catch (Exception failure) {
         callback.onFailure(failure);
         return;
      }
      callback.onSuccess(found);
   }

   HashMap<String, JsonObject> rows(Connection connection, String key, boolean forUpdate) throws SQLException {
      HashMap<String, JsonObject> rows = new HashMap<>();
      boolean all = key.equals("*");
      String sql = "SELECT `key`,`value` FROM " + table() + (all ? "" : " WHERE `key`=?")
         + " LIMIT " + (MAX_ROWS + 1) + (forUpdate ? " FOR UPDATE" : "");
      try (PreparedStatement statement = connection.prepareStatement(sql, ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
         statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
         // Connector/J otherwise buffers the complete result set before our limits run.
         statement.setFetchSize(Integer.MIN_VALUE);
         if (!all) statement.setString(1, key);
         try (ResultSet result = statement.executeQuery()) {
            long totalBytes = 0;
            while (result.next()) {
               if (rows.size() >= MAX_ROWS) throw new SQLException("Storage row limit exceeded");
               byte[] value = result.getBytes("value");
               if (value == null || value.length > MAX_VALUE_BYTES) throw new SQLException("Storage value limit exceeded");
               totalBytes += value.length;
               if (totalBytes > MAX_TOTAL_VALUE_BYTES) throw new SQLException("Storage aggregate byte limit exceeded (64 MiB)");
               rows.put(result.getString("key"), StorageCodec.decode(value));
            }
         }
      }
      return rows;
   }

   void requireTransactionalTable(Connection connection) throws SQLException {
      try (PreparedStatement check = connection.prepareStatement(
            "SELECT ENGINE FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=?")) {
         check.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
         check.setString(1, this.tableName);
         try (ResultSet result = check.executeQuery()) {
            if (!result.next() || !"InnoDB".equalsIgnoreCase(result.getString(1))) {
               throw new SQLException("Transfer requires transactional InnoDB tables");
            }
         }
      }
   }

   void replaceRows(Connection connection, Map<String, JsonObject> previous, Map<String, JsonObject> next) throws SQLException {
      try (PreparedStatement put = connection.prepareStatement(upsert());
           PreparedStatement remove = connection.prepareStatement("DELETE FROM " + table() + " WHERE `key`=?")) {
         put.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
         remove.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
         for (Map.Entry<String, JsonObject> row : next.entrySet()) {
            key(row.getKey());
            if (row.getValue().equals(previous.get(row.getKey()))) continue;
            put.setString(1, row.getKey());
            put.setString(2, StorageCodec.encode(row.getValue()));
            put.executeUpdate();
         }
         for (String id : previous.keySet()) {
            if (!next.containsKey(id)) {
               remove.setString(1, id);
               remove.executeUpdate();
            }
         }
      }
   }

   private void write(String sql, WriteCallback callback, String... values) {
      try (Connection connection = connection(); PreparedStatement statement = connection.prepareStatement(sql)) {
         statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
         for (int i = 0; i < values.length; i++) statement.setString(i + 1, values[i]);
         statement.executeUpdate();
      } catch (SQLException failure) {
         callback.onFailure(failure);
         return;
      }
      callback.onSuccess();
   }

   private void update(String sql, WriteCallback callback) {
      // Retained binary contract: reject legacy callers that supply executable SQL text.
      callback.onFailure(new SQLException("Raw SQL updates are disabled; use parameterized storage operations"));
   }
}
