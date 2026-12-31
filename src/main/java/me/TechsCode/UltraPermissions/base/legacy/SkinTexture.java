package me.TechsCode.UltraPermissions.base.legacy;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import me.TechsCode.UltraPermissions.base.legacy.utils.PlayerUtils;
import me.TechsCode.UltraPermissions.base.security.BoundedInput;
import me.TechsCode.UltraPermissions.base.security.SafeJson;
import me.TechsCode.UltraPermissions.dependencies.gson.JsonElement;
import me.TechsCode.UltraPermissions.dependencies.gson.JsonObject;
import org.bukkit.entity.Player;

public class SkinTexture {
   private static final int MAX_PROFILE_BYTES = 64 * 1024;
   private final String url;
   private final long createdAt;

   public static SkinTexture fromPlayer(Player player) {
      if (player == null) return null;
      // A Bukkit bridge can expose the public profile without a CraftPlayer implementation.
      try {
         URL skin = player.getPlayerProfile().getTextures().getSkin();
         if (skin != null) return new SkinTexture(skin.toExternalForm(), System.currentTimeMillis());
      } catch (RuntimeException | LinkageError unavailable) {
         // Older Bukkit versions provide textures only through the server's Authlib.
      }
      try {
         return fromProfile(PlayerUtils.getGameProfile(player));
      } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
         return null;
      }
   }

   private static SkinTexture fromProfile(GameProfile profile) throws ReflectiveOperationException {
      if (profile == null) return null;
      PropertyMap properties = (PropertyMap)access(profile, "properties", "getProperties");
      for (Property property : properties.get("textures")) {
         String value = (String)access(property, "value", "getValue");
         SkinTexture texture = fromBase64(value);
         if (texture != null) return texture;
      }
      return null;
   }

   // Authlib changed GameProfile and Property to records in different releases.
   private static Object access(Object target, String accessor, String legacy) throws ReflectiveOperationException {
      try {
         return target.getClass().getMethod(accessor).invoke(target);
      } catch (NoSuchMethodException absent) {
         return target.getClass().getMethod(legacy).invoke(target);
      }
   }

   public static SkinTexture fromMojangAPI(String name) {
      if (name == null || !name.matches("[a-zA-Z0-9_]{1,16}")) return null;
      try {
         JsonObject response = getResponse("https://api.mojang.com/users/profiles/minecraft/" + name);
         String id = response.get("id").getAsString();
         if (!id.matches("[0-9a-fA-F]{32}")) return null;
         return fromMojangAPI(UUID.fromString(new StringBuilder(id)
            .insert(8, "-").insert(13, "-").insert(18, "-").insert(23, "-").toString()));
      } catch (IOException | RuntimeException unavailable) {
         return null;
      }
   }

   public static SkinTexture fromMojangAPI(UUID uuid) {
      if (uuid == null) return null;
      try {
         JsonObject response = getResponse("https://sessionserver.mojang.com/session/minecraft/profile/"
            + uuid.toString().replace("-", "") + "?unsigned=false");
         for (JsonElement element : response.getAsJsonArray("properties")) {
            JsonObject property = element.getAsJsonObject();
            if ("textures".equals(property.get("name").getAsString())) {
               return fromBase64(property.get("value").getAsString());
            }
         }
      } catch (IOException | RuntimeException unavailable) {
         return null;
      }
      return null;
   }

   private static JsonObject getResponse(String url) throws IOException {
      HttpURLConnection connection = (HttpURLConnection)new URL(url).openConnection();
      connection.setInstanceFollowRedirects(false);
      connection.setConnectTimeout(4000);
      connection.setReadTimeout(4000);
      try {
         if (connection.getResponseCode() != 200) throw new IOException("Profile not available");
         try (InputStream response = connection.getInputStream()) {
            return SafeJson.object(new String(BoundedInput.read(response, MAX_PROFILE_BYTES), StandardCharsets.UTF_8), MAX_PROFILE_BYTES);
         }
      } finally {
         connection.disconnect();
      }
   }

   public static SkinTexture fromBase64(String value) {
      if (value == null || value.length() > MAX_PROFILE_BYTES) return null;
      try {
         String text = value.strip();
         if (!text.startsWith("{")) {
            text = new String(Base64.getDecoder().decode(text.replaceAll("\\s", "")), StandardCharsets.UTF_8);
         }
         JsonObject textures = SafeJson.object(text, MAX_PROFILE_BYTES).getAsJsonObject("textures");
         String skin = textures.getAsJsonObject("SKIN").get("url").getAsString();
         if (skin.isBlank() || "null".equals(skin)) return null;
         return new SkinTexture(skin, System.currentTimeMillis());
      } catch (RuntimeException invalid) {
         // Profiles can be incomplete. Never print a player's raw texture to the server log.
         return null;
      }
   }

   public SkinTexture(String url, long createdAt) {
      this.url = url;
      this.createdAt = createdAt;
   }

   public SkinTexture(String serialized) {
      int separator = serialized.lastIndexOf(":split:");
      if (separator <= 0) throw new IllegalArgumentException("Invalid stored skin");
      this.url = serialized.substring(0, separator);
      this.createdAt = Long.parseLong(serialized.substring(separator + ":split:".length()));
   }

   public String getUrl() {
      return this.url;
   }

   public long getCreatedAt() {
      return this.createdAt;
   }

   @Override
   public String toString() {
      return this.url + ":split:" + this.createdAt;
   }
}
