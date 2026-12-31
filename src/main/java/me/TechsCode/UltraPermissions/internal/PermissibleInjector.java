package me.TechsCode.UltraPermissions.internal;

import java.lang.reflect.Field;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissibleBase;

public class PermissibleInjector {
   private static final String CRAFTBUKKIT_PREFIX = "org.bukkit.craftbukkit";
   private static final String VERSION;
   protected static final String className;
   protected static final String fieldName;

   public PermissibleInjector() {
      super();
   }

   public static String getCBClassName(String var0) {
      return VERSION == null ? null : "org.bukkit.craftbukkit" + VERSION + var0;
   }

   private static final ClassValue<java.util.Optional<Field>> FIELDS = new ClassValue<>() {
      @Override
      protected java.util.Optional<Field> computeValue(Class<?> playerType) {
         for (Class<?> type = playerType; type != null; type = type.getSuperclass()) {
            try {
               Field field = type.getDeclaredField(fieldName);
               if (field.getType().isAssignableFrom(ModifiedPermissible.class)
                     && org.bukkit.permissions.Permissible.class.isAssignableFrom(field.getType())
                     && !java.lang.reflect.Modifier.isStatic(field.getModifiers()) && field.trySetAccessible()) {
                  return java.util.Optional.of(field);
               }
            } catch (NoSuchFieldException ignored) {
               // The field normally belongs to CraftHumanEntity, not CraftPlayer.
            }
         }
         return java.util.Optional.empty();
      }
   };

   public static PermissibleBase current(Player player) throws IllegalAccessException {
      Field field = FIELDS.get(player.getClass()).orElse(null);
      if (field == null) return null;
      Object current = field.get(player);
      return current instanceof PermissibleBase base ? base : null;
   }

   public static void inject(Player player, PermissibleBase replacement) throws IllegalAccessException {
      Field field = FIELDS.get(player.getClass()).orElse(null);
      if (field == null) {
         if (className != null) throw new IllegalAccessException("No writable player permission field for " + player.getClass().getName());
         return;
      }
      field.set(player, replacement);
      if (field.get(player) != replacement) throw new IllegalAccessException("Bukkit did not install the requested permissions");
   }

   public static ModifiedPermissible install(Player player, me.TechsCode.UltraPermissions.UltraPermissions plugin,
         me.TechsCode.UltraPermissions.permissionlogger.PermissionLogger logger) throws IllegalAccessException {
      PermissibleBase previous = current(player);
      if (previous instanceof ModifiedPermissible active && active.belongsTo(plugin)) {
         active.clearCache();
         return active;
      }
      ModifiedPermissible replacement = new ModifiedPermissible(player, plugin, logger);
      replacement.remember(previous);
      inject(player, replacement);
      if (current(player) != replacement) {
         plugin.log("Cannot install UltraPermissions on unsupported Player implementation " + player.getClass().getName());
      }
      return replacement;
   }

   static {
      Class var0 = Bukkit.getServer().getClass();
      if (!var0.getSimpleName().equals("CraftServer") || !var0.getName().startsWith(CRAFTBUKKIT_PREFIX + ".")) {
         VERSION = null;
      } else if (var0.getName().equals("org.bukkit.craftbukkit.CraftServer")) {
         VERSION = ".";
      } else {
         String var1 = var0.getName();
         var1 = var1.substring("org.bukkit.craftbukkit".length());
         var1 = var1.substring(0, var1.length() - "CraftServer".length());
         VERSION = var1;
      }

      className = getCBClassName("entity.CraftHumanEntity");
      fieldName = "perm";
   }
}
