package me.TechsCode.UltraPermissions.storage.objects;

import java.io.IOException;
import java.util.ArrayList;
import me.TechsCode.UltraPermissions.UltraPermissionsAPI;
import me.TechsCode.UltraPermissions.base.visual.Text;
import java.util.UUID;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.TechPlugin;
import me.TechsCode.UltraPermissions.base.item.ItemSerializer;
import me.TechsCode.UltraPermissions.base.item.XMaterial;
import me.TechsCode.UltraPermissions.base.storage.Storable;
import me.TechsCode.UltraPermissions.dependencies.gson.JsonArray;
import me.TechsCode.UltraPermissions.dependencies.gson.JsonObject;
import org.bukkit.inventory.ItemStack;

public class GroupPath extends Storable {
   private volatile String uid;
   private volatile int priority;
   private volatile String name;
   private volatile String description;
   private volatile ArrayList<Group> groupPath;
   private volatile ItemStack icon;
   private volatile boolean enabled;

   private volatile String serializedIcon;

   private GroupPath() {}

   public GroupPath(String var1) {
      this.uid = UUID.randomUUID().toString().substring(0, 6);
      this.priority = UltraPermissions.getAPI().getGroupPaths().size() + 1;
      this.name = var1;
      this.description = "";
      this.groupPath = new ArrayList<>();
      this.icon = XMaterial.GREEN_STAINED_GLASS_PANE.getAsItemStack().get();
      this.enabled = true;
   }

   @Override
   public String getKey() {
      return this.uid;
   }

   @Override
   public void setKey(String var1) {
      this.mutate(() -> {
         this.uid = var1;
         this.sync();
      });
   }

   @Override
   public JsonObject getState() {
      JsonObject var1 = new JsonObject();
      var1.addProperty("name", this.name);
      var1.addProperty("description", this.description);
      var1.addProperty("priority", this.priority);
      JsonArray var2 = new JsonArray();
      this.groupPath.forEach(var1x -> var2.add(var1x.getKey()));
      var1.add("groupPath", var2);
      var1.addProperty("icon", this.icon == null ? this.serializedIcon : ItemSerializer.itemTo64(this.icon));
      var1.addProperty("enabled", this.enabled);
      return var1;
   }

   @Override
   public void setState(JsonObject var1, TechPlugin<?> var2) {
      this.name = var1.get("name").getAsString();
      this.description = var1.get("description").getAsString();
      this.priority = var1.has("priority") ? var1.get("priority").getAsInt() : 0;
      JsonArray var3 = var1.has("groupPath") ? var1.get("groupPath").getAsJsonArray() : new JsonArray();
      ArrayList<Group> groups = new ArrayList<>();
      var available = ((UltraPermissionsAPI)var2).getGroups();
      var3.forEach(key -> {
         if (key.isJsonPrimitive()) available.key(key.getAsString()).ifPresent(groups::add);
      });
      this.groupPath = groups;
      // The proxy shares the SQL rows but does not have Bukkit's item classes.
      this.serializedIcon = var1.get("icon").getAsString();
      if (!Text.isBungeeCord()) {
         try {
            this.icon = ItemSerializer.itemFrom64(this.serializedIcon);
         } catch (IOException invalid) {
            throw new IllegalArgumentException("Invalid group path icon", invalid);
         }
      }

      this.enabled = var1.get("enabled").getAsBoolean();
   }

   @Override
   public void onMount(TechPlugin<?> var1) {
   }

   public String getName() {
      return this.name;
   }

   public void setName(String var1) {
      this.mutate(() -> {
         this.name = var1;
         this.sync();
      });
   }

   public String getDescription() {
      return this.description;
   }

   public void setDescription(String var1) {
      this.mutate(() -> {
         this.description = var1;
         this.sync();
      });
   }

   public ArrayList<Group> getGroupPath() {
      return this.usesRegionThreads() ? new ArrayList<>(this.groupPath) : this.groupPath;
   }

   public void setGroupPath(ArrayList<Group> var1) {
      this.mutate(() -> {
         this.groupPath = new ArrayList<>(new java.util.LinkedHashSet<>(var1));
         this.sync();
      });
   }

   public void addGroupToGroupPath(Group group) {
      this.mutate(() -> {
         if (this.groupPath.contains(group)) return;
         ArrayList<Group> next = new ArrayList<>(this.groupPath);
         next.add(group);
         this.groupPath = next;
         this.sync();
      });
   }

   public void removeGroupFromGroupPath(Group group) {
      this.mutate(() -> {
         ArrayList<Group> next = new ArrayList<>(this.groupPath);
         if (!next.removeIf(group::equals)) return;
         this.groupPath = next;
         this.sync();
      });
   }

   private boolean usesRegionThreads() {
      return !Text.isBungeeCord() && UltraPermissions.getAPI() instanceof UltraPermissions plugin && plugin.isFolia();
   }

   public ItemStack getIcon() {
      return this.icon;
   }

   public void setIcon(ItemStack var1) {
      this.mutate(() -> {
         this.icon = var1;
         this.sync();
      });
   }

   public boolean isEnabled() {
      return this.enabled;
   }

   public void setEnabled(boolean var1) {
      this.mutate(() -> {
         this.enabled = var1;
         this.sync();
      });
   }

   public int getPriority() {
      return this.priority;
   }

   public void setPriority(int var1) {
      this.mutate(() -> {
         this.priority = var1;
         this.sync();
      });
   }

   public void delete() {
      this.destroy();
   }

   @Override
   public void sync() {
      super.sync();
   }
}
