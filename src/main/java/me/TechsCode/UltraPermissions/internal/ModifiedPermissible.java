package me.TechsCode.UltraPermissions.internal;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Map;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import org.bukkit.Bukkit;
import org.bukkit.World;
import me.TechsCode.UltraPermissions.CachedPlayerPermissionProvider;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.internal.lookup.LookupOutcome;
import me.TechsCode.UltraPermissions.permissionlogger.PermissionLogger;
import me.TechsCode.UltraPermissions.storage.collection.PermissionList;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.permissions.PermissibleBase;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.plugin.Plugin;

public class ModifiedPermissible extends PermissibleBase implements Listener {
   private final Player p;
   private final UltraPermissions plugin;
   private final PermissionLogger permissionLogger;
   private final List<PermissionAttachment> attachments;
   private final CachedPlayerPermissionProvider permissionProvider;
   private volatile Map<String, PermissionAttachmentInfo> attached = Map.of();
   private PermissibleBase previous;

   public ModifiedPermissible(Player var1, UltraPermissions var2, PermissionLogger var3) {
      super(var1);
      this.p = var1;
      this.plugin = var2;
      this.permissionLogger = var3;
      this.attachments = new CopyOnWriteArrayList<>();
      this.permissionProvider = new CachedPlayerPermissionProvider(var2);
      // No event handlers: the Player owns this permissible until a successful join.
   }

   public void clearCache() {
      this.permissionProvider.clearCache();
   }

   public boolean belongsTo(UltraPermissions owner) {
      return this.plugin == owner;
   }

   void remember(PermissibleBase previous) {
      this.previous = previous;
      if (previous != null) {
         // Other plugins can attach values to a player before the join listener runs.
         for (PermissionAttachmentInfo info : previous.getEffectivePermissions()) {
            PermissionAttachment attachment = info.getAttachment();
            if (attachment != null && !this.attachments.contains(attachment)) this.attachments.add(attachment);
         }
         this.recalculatePermissions();
      }
   }

   public void restore() {
      if (this.previous == null) return;
      try {
         if (PermissibleInjector.current(this.p) == this) PermissibleInjector.inject(this.p, this.previous);
      } catch (IllegalAccessException failure) {
         this.plugin.log("Could not restore the player's original Bukkit permissions.");
      }
   }

   private String world() {
      World current = this.p.getWorld();
      return current == null ? null : current.getName();
   }

   private LookupOutcome attachedDecision(String node) {
      return attachedDecision(this.attached, node);
   }

   private static LookupOutcome attachedDecision(Map<String, PermissionAttachmentInfo> snapshot, String node) {
      PermissionAttachmentInfo info = snapshot.get(node.toLowerCase(Locale.ROOT));
      if (info == null) return null;
      return info.getValue() ? new LookupOutcome(true, "Allowed by Permission Attachment")
         : new LookupOutcome(false, "Negated by Permission Attachment");
   }

   @Override
   public boolean isPermissionSet(String name) {
      return this.permissionProvider.lookup(null, this.p.getUniqueId(), world(), name, false, this::attachedDecision).hasSource();
   }

   @Override
   public boolean isPermissionSet(Permission permission) {
      return permission != null && this.isPermissionSet(permission.getName());
   }

   @Override
   public boolean hasPermission(Permission permission) {
      return permission != null && this.hasPermission(permission.getName());
   }

   @Override
   public boolean hasPermission(String name) {
      if (name == null) return false;
      LookupOutcome result = this.permissionProvider.lookup(this.p, this.p.getUniqueId(), world(), name,
         this.plugin.isDefaultPermissionsEnabled(), this::attachedDecision);
      for (String excluded : this.plugin.getToggledPluginsRegistry()) {
         if (PermissionLogger.matchesFilter(name, excluded)) return result.getResult();
      }
      this.permissionLogger.log(this.p, name, result.getResult(), result.getSource());
      return result.getResult();
   }

   @Override
   public PermissionAttachment addAttachment(Plugin owner) {
      if (owner == null || !owner.isEnabled()) throw new IllegalArgumentException("Attachment owner must be enabled");
      PermissionAttachment attachment = new PermissionAttachment(owner, this);
      this.attachments.add(attachment);
      return attachment;
   }

   @Override
   public PermissionAttachment addAttachment(Plugin owner, String name, boolean value) {
      if (name == null) throw new IllegalArgumentException("Missing permission name");
      PermissionAttachment attachment = this.addAttachment(owner);
      attachment.setPermission(name, value);
      return attachment;
   }

   @Override
   public PermissionAttachment addAttachment(Plugin owner, int ticks) {
      PermissionAttachment attachment = this.addAttachment(owner);
      try {
         this.plugin.getSpigotScheduler().runForLater(this.p, owner, attachment::remove, null, ticks);
         return attachment;
      } catch (RuntimeException rejected) {
         this.removeAttachment(attachment);
         throw rejected;
      }
   }

   @Override
   public PermissionAttachment addAttachment(Plugin owner, String name, boolean value, int ticks) {
      if (name == null) throw new IllegalArgumentException("Missing permission name");
      PermissionAttachment attachment = this.addAttachment(owner, ticks);
      attachment.setPermission(name, value);
      return attachment;
   }

   public void removeAttachments(Plugin owner) {
      for (PermissionAttachment attachment : this.attachments) {
         if (attachment.getPlugin() != owner) continue;
         try {
            this.removeAttachment(attachment);
         } catch (RuntimeException | LinkageError failure) {
            // A third-party callback must not leave the rest of that plugin's grants active.
            this.plugin.log("Could not finish removing a permission attachment from " + owner.getName()
               + " (" + failure.getClass().getSimpleName() + ")");
         }
      }
   }

   @Override
   public void removeAttachment(PermissionAttachment attachment) {
      if (!this.attachments.remove(attachment)) throw new IllegalArgumentException("Unknown permission attachment");
      this.recalculatePermissions();
      if (this.previous != null && attachment.getPermissible() != this) {
         this.previous.removeAttachment(attachment);
      } else if (attachment.getRemovalCallback() != null) {
         attachment.getRemovalCallback().attachmentRemoved(attachment);
      }
   }

   @Override
   public synchronized void recalculatePermissions() {
      // The superclass constructor invokes this before our fields have been initialized.
      if (this.attachments == null) return;
      Map<String, PermissionAttachmentInfo> next = new LinkedHashMap<>();
      for (PermissionAttachment attachment : this.attachments) expand(attachment, next);
      this.attached = Map.copyOf(next);
   }

   private record AttachedNode(String name, boolean allowed) {}

   private void expand(PermissionAttachment attachment, Map<String, PermissionAttachmentInfo> result) {
      ArrayDeque<AttachedNode> pending = new ArrayDeque<>();
      Set<AttachedNode> seen = new HashSet<>();
      attachment.getPermissions().forEach((name, value) -> pending.add(new AttachedNode(name.toLowerCase(Locale.ROOT), value)));
      while (!pending.isEmpty()) {
         AttachedNode node = pending.removeFirst();
         if (!seen.add(node)) continue;
         if (!node.allowed() || !result.containsKey(node.name())) {
            result.put(node.name(), new PermissionAttachmentInfo(this, node.name(), attachment, node.allowed()));
         }
         Permission registered = Bukkit.getPluginManager().getPermission(node.name());
         if (registered != null) {
            // Bukkit inverts child flags when the attached parent is denied. Visit each sign once.
            registered.getChildren().forEach((child, value) ->
               pending.addLast(new AttachedNode(child.toLowerCase(Locale.ROOT), value == node.allowed())));
         }
      }
   }

   @Override
   public synchronized void clearPermissions() {
      this.attached = Map.of();
   }

   @Override
   public Set<PermissionAttachmentInfo> getEffectivePermissions() {
      return this.plugin.readRegionalModel(() -> {
         String world = this.world();
         PermissionList rules = this.permissionProvider.retrieve(this.p.getUniqueId(), world);
         Map<String, PermissionAttachmentInfo> attachedNow = this.attached;
         Set<String> names = new LinkedHashSet<>(attachedNow.keySet());
         for (var permission : rules) {
            if (!permission.isExpired()) {
               for (String key : permission.asNode().getSelfAndContainedPermissions()) names.add(key.toLowerCase(Locale.ROOT));
            }
         }
         boolean defaults = this.plugin.isDefaultPermissionsEnabled();
         if (defaults) {
            for (Permission permission : Bukkit.getPluginManager().getDefaultPermissions(this.isOp())) {
               names.add(permission.getName().toLowerCase(Locale.ROOT));
            }
         }
         Set<PermissionAttachmentInfo> result = new LinkedHashSet<>();
         var decisions = this.permissionProvider.lookupAll(this.p, world, defaults, node -> attachedDecision(attachedNow, node), names);
         for (var entry : decisions.entrySet()) {
            String name = entry.getKey();
            LookupOutcome decision = entry.getValue();
            if (!decision.hasSource()) continue;
            PermissionAttachmentInfo override = attachedNow.get(name);
            result.add(new PermissionAttachmentInfo(this, name, override == null ? null : override.getAttachment(), decision.getResult()));
         }
         return result;
      });
   }
}
