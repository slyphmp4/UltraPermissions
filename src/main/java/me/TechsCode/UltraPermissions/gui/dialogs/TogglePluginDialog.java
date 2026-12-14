package me.TechsCode.UltraPermissions.gui.dialogs;

import java.util.ArrayList;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.dialog.UserInput;
import me.TechsCode.UltraPermissions.base.translations.Phrase;
import me.TechsCode.UltraPermissions.base.visual.Colors;
import org.bukkit.entity.Player;

public abstract class TogglePluginDialog extends UserInput {
   private UltraPermissions plugin;
   private Player p;
   private static final Phrase TITLE = Phrase.create("togglePluginDialog.title", "Toggle Plugin");
   private static final Phrase SUB_TITLE = Phrase.create("togglePluginDialog.subtitle", "Type in the **Plugin Name**", Colors.GRAY, Colors.YELLOW);
   private static final Phrase TOGGLED_EXCLUDE = Phrase.create(
      "togglePluginDialog.plugin.exclude", "**%PluginName%** is now excluded from the Permissions Log", Colors.GRAY, Colors.YELLOW
   );
   private static final Phrase TOGGLED_INCLUDE = Phrase.create(
      "togglePluginDialog.plugin.include", "**%PluginName%** is now included again in the Permissions Log", Colors.GRAY, Colors.YELLOW
   );

   public TogglePluginDialog(Player var1, UltraPermissions var2) {
      super(var1, var2, TITLE.get(), SUB_TITLE.get());
      this.plugin = var2;
      this.p = var1;
   }

   public abstract void reopen();

   @Override
   public boolean onResult(String var1) {
      ArrayList<String> current = new ArrayList<>(this.plugin.getToggledPluginsRegistry());
      String existing = current.stream().filter(var1::equalsIgnoreCase).findFirst().orElse(null);
      if (existing != null) {
         current.removeIf(existing::equalsIgnoreCase);
         this.plugin.setToggledPluginsRegistry(current);
         this.p.sendMessage(this.plugin.getPrefix() + TOGGLED_INCLUDE.get().replace("%PluginName%", existing));
      } else {
         current.add(var1);
         this.plugin.setToggledPluginsRegistry(current);
         this.p.sendMessage(this.plugin.getPrefix() + TOGGLED_EXCLUDE.get().replace("%PluginName%", var1));
         this.plugin.getPermissionLogger().clearManually(this.p, var1);
      }
      this.reopen();
      return true;
   }

   @Override
   public void onClose(Player var1) {
      this.reopen();
   }
}
