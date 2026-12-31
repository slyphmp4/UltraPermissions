package me.TechsCode.UltraPermissions.hooks;

import java.util.HashMap;
import java.util.HashSet;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.hooks.pluginHooks.MvdwPlaceholderAPIHook;
import me.TechsCode.UltraPermissions.hooks.pluginHooks.NametagEditHook;
import me.TechsCode.UltraPermissions.hooks.pluginHooks.PlaceholderAPIHook;
import me.TechsCode.UltraPermissions.hooks.pluginHooks.VaultHook;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.event.server.PluginDisableEvent;
import me.TechsCode.UltraPermissions.utility.ChildrenResolver;
import org.bukkit.plugin.Plugin;

public class PluginHookManager implements Listener {
   private final UltraPermissions plugin;
   private final HashMap<String, Runnable> hooks;
   private volatile PlaceholderAPIHook placeholderAPIHook;
   private volatile MvdwPlaceholderAPIHook mvdwPlaceholderAPIHook;
   private volatile VaultHook vaultHook;
   private volatile NametagEditHook nametagEditHook;

   public PluginHookManager(UltraPermissions var1) {
      super();
      this.plugin = var1;
      this.hooks = new HashMap<>();
      this.prepareHooks();
      new HashSet<>(this.hooks.keySet()).forEach(var1x -> this.tryHook(false, var1x));
      Bukkit.getPluginManager().registerEvents(this, (Plugin)var1.getBootstrap());
   }

   private void prepareHooks() {
      if (this.nametagEditHook == null) this.hooks.put("NametagEdit", () -> this.nametagEditHook = new NametagEditHook(this.plugin));
      if (this.vaultHook == null) this.hooks.put("Vault", () -> this.vaultHook = new VaultHook(this.plugin));
      if (this.placeholderAPIHook == null) this.hooks.put("PlaceholderAPI", () -> this.placeholderAPIHook = new PlaceholderAPIHook(this.plugin));
      if (this.mvdwPlaceholderAPIHook == null) this.hooks.put("MVdWPlaceholderAPI", () -> this.mvdwPlaceholderAPIHook = new MvdwPlaceholderAPIHook(this.plugin));
   }

   public synchronized void tryHook(boolean var1, String var2) {
      Runnable hook = this.hooks.get(var2);
      if (hook == null || (!var1 && !Bukkit.getPluginManager().isPluginEnabled(var2))) return;
      try {
         hook.run();
         this.hooks.remove(var2);
         this.plugin.log("Hooked into " + var2);
      } catch (LinkageError | RuntimeException incompatible) {
         // Third-party APIs are optional. A missing/changed method must not disable permissions.
         // Keep the entry available for a possible plugin re-enable with a compatible provider.
         this.plugin.log("Optional hook " + var2 + " unavailable ("
            + incompatible.getClass().getSimpleName() + "); permissions continue without it.");
      }
   }

   @EventHandler(priority = EventPriority.LOWEST)
   public void onLoad(PluginEnableEvent var1) {
      ChildrenResolver.clearCache();
      this.tryHook(true, var1.getPlugin().getName());
   }

   @EventHandler(priority = EventPriority.MONITOR)
   public synchronized void onUnload(PluginDisableEvent event) {
      ChildrenResolver.clearCache();
      this.disconnect(event.getPlugin().getName());
      this.prepareHooks();
   }

   private void disconnect(String provider) {
      try {
         switch (provider) {
            case "PlaceholderAPI" -> {
               PlaceholderAPIHook hook = this.placeholderAPIHook;
               this.placeholderAPIHook = null;
               if (hook != null) hook.unhook();
            }
            case "Vault" -> {
               VaultHook hook = this.vaultHook;
               this.vaultHook = null;
               if (hook != null) hook.unhook();
            }
            case "NametagEdit" -> {
               NametagEditHook hook = this.nametagEditHook;
               this.nametagEditHook = null;
               if (hook != null) hook.unhook();
            }
            case "MVdWPlaceholderAPI" -> this.mvdwPlaceholderAPIHook = null;
         }
      } catch (RuntimeException | LinkageError failure) {
         this.plugin.log("Cannot unregister " + provider + " (" + failure.getClass().getSimpleName() + ").");
      }
   }

   public synchronized void close() {
      for (String provider : java.util.List.of("PlaceholderAPI", "Vault", "NametagEdit", "MVdWPlaceholderAPI")) {
         this.disconnect(provider);
      }
      this.hooks.clear();
   }

   public String replacePlaceholders(Player player, String text) {
      PlaceholderAPIHook placeholder = this.placeholderAPIHook;
      MvdwPlaceholderAPIHook mvdw = this.mvdwPlaceholderAPIHook;
      if (placeholder != null) text = placeholder.replace(player, text);
      if (mvdw != null) text = mvdw.replace(player, text);
      return text;
   }

   public void clearCaches() {
      PlaceholderAPIHook placeholder = this.placeholderAPIHook;
      VaultHook vault = this.vaultHook;
      if (placeholder != null) placeholder.clearCache();
      if (vault != null) vault.clearCache();
   }
}
