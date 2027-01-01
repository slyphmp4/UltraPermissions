package me.TechsCode.UltraPermissions.base.legacy.utils;

import com.mojang.authlib.GameProfile;
import org.bukkit.entity.Player;

public class PlayerUtils {
   public PlayerUtils() {
      super();
   }

   public static GameProfile getGameProfile(Player player) {
      if (player == null) return null;
      try {
         Object profile = player.getClass().getMethod("getProfile").invoke(player);
         return profile instanceof GameProfile gameProfile ? gameProfile : null;
      } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
         return null;
      }
   }
}
