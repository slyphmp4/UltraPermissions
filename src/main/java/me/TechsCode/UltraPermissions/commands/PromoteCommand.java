package me.TechsCode.UltraPermissions.commands;

import java.util.List;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.command.ArgumentValue;
import me.TechsCode.UltraPermissions.base.command.Command;
import me.TechsCode.UltraPermissions.base.command.CommandNode;
import me.TechsCode.UltraPermissions.base.command.EmptyReason;
import me.TechsCode.UltraPermissions.base.command.arguments.SpecificArgument;
import me.TechsCode.UltraPermissions.base.command.requirements.PermissionRequirement;
import me.TechsCode.UltraPermissions.base.translations.Phrase;
import me.TechsCode.UltraPermissions.base.visual.Colors;
import me.TechsCode.UltraPermissions.commands.arguments.GroupPathArgument;
import me.TechsCode.UltraPermissions.commands.arguments.UserArgument;
import me.TechsCode.UltraPermissions.storage.objects.Group;
import me.TechsCode.UltraPermissions.storage.objects.GroupPath;
import me.TechsCode.UltraPermissions.storage.objects.User;
import org.bukkit.command.CommandSender;

public class PromoteCommand extends Command {
   private final UltraPermissions plugin;
   private static final Phrase NOT_VALID = Phrase.create("PromoteCommand.notValid", "Invalid User", Colors.GRAY);
   private static final Phrase PROMOTED = Phrase.create(
      "PromoteCommand.promoted.success",
      "Successfully promoted **%user%** from **%oldGroup%** to **%newGroup%** (**Group Path: %groupPathName%**)",
      Colors.GRAY,
      Colors.AQUA,
      Colors.GREEN,
      Colors.GREEN,
      Colors.WHITE
   );
   private static final Phrase FAILED_NOT_IN_PATH = Phrase.create(
      "PromoteCommand.promoted.failed.notInPath",
      "User **%user%** does not own a group of group path **%groupPathName%**",
      Colors.GRAY,
      Colors.AQUA,
      Colors.YELLOW
   );
   private static final Phrase FAILED_ALREADY_IN_HIGHEST = Phrase.create(
      "PromoteCommand.promoted.failed.alreadyInHighest",
      "User **%user%** is already in the highest group of the group path **%groupPathName%**",
      Colors.GRAY,
      Colors.AQUA,
      Colors.YELLOW
   );

   public PromoteCommand(UltraPermissions var1) {
      super(var1, "promote", "ultrapermissions.commands.promote");
      this.plugin = var1;
   }

   @Override
   public void define(CommandSender var1, CommandNode<String, SpecificArgument> var2) {
      var2.require(new PermissionRequirement(this.plugin, "ultrapermissions.commands.promote"));
      var2.newNode(
         new UserArgument(this.plugin, EmptyReason.NO_MATCH),
         var1x -> var1x.newNode(
            new GroupPathArgument(this.plugin, EmptyReason.NO_MATCH),
            var2x -> var2x.action(
               (var3, var4, var5) -> {
                  ArgumentValue<User> target = var1x.getValue(var5);
                  ArgumentValue<GroupPath> argument = var2x.getValue(var5);
                  if (!target.isValid() || !argument.isValid()) {
                     var3.sendMessage(NOT_VALID.get());
                     return;
                  }
                  User user = target.get();
                  GroupPath path = argument.get();
                  List<Group> steps = List.copyOf(path.getGroupPath());
                  var active = user.getActiveGroups();
                  int current = steps.size() - 1;
                  while (current >= 0 && !active.contains(steps.get(current))) current--;
                  int next = current + 1;
                  String result;
                  if (current < 0 || !path.isEnabled()) {
                     result = FAILED_NOT_IN_PATH.get();
                  } else if (next < 0 || next >= steps.size()) {
                     result = FAILED_ALREADY_IN_HIGHEST.get();
                  } else if (user.moveGroup(steps.get(current), steps.get(next))) {
                     result = PROMOTED.get()
                        .replace("%oldGroup%", steps.get(current).getName())
                        .replace("%newGroup%", steps.get(next).getName());
                  } else {
                     result = FAILED_NOT_IN_PATH.get();
                  }
                  var3.sendMessage(this.plugin.getPrefix() + result
                     .replace("%user%", user.getName()).replace("%groupPathName%", path.getName()));
               }
            )
         )
      );
   }

   @Override
   public boolean isRegistered() {
      return true;
   }
}
