package me.techscode.compatibility;

import java.nio.file.Files;
import java.nio.file.Path;
import java.net.URL;
import java.util.UUID;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import me.TechsCode.UltraPermissions.base.translations.TranslationManager;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.TechPlugin;
import me.TechsCode.UltraPermissions.base.fileconf.impl.SpigotFileConfiguration;
import me.TechsCode.UltraPermissions.base.dialog.UserInput;
import me.TechsCode.UltraPermissions.base.item.CustomItem;
import me.TechsCode.UltraPermissions.base.item.XMaterial;
import me.TechsCode.UltraPermissions.base.gui.Button;
import me.TechsCode.UltraPermissions.base.gui.Model;
import me.TechsCode.UltraPermissions.base.update.Updater;
import me.TechsCode.UltraPermissions.base.views.settings.CustomisationPane;
import me.TechsCode.UltraPermissions.base.views.settings.UpdateSettingsView;
import me.TechsCode.UltraPermissions.base.legacy.SkinTexture;
import me.TechsCode.UltraPermissions.base.reflection.utility.ReflectionUtil;
import me.TechsCode.UltraPermissions.base.reflection.utility.MinecraftRelease;
import me.TechsCode.UltraPermissions.base.security.SafeItems;
import me.TechsCode.UltraPermissions.internal.ModifiedPermissible;
import me.TechsCode.UltraPermissions.dependencies.nbt.utils.MinecraftVersion;
import me.TechsCode.UltraPermissions.storage.objects.Group;
import me.TechsCode.UltraPermissions.storage.objects.User;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType.SlotType;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;

/** Test-server companion only. Never install on a production server. */
public final class RuntimeProbe extends JavaPlugin {
    private UltraPermissions permissions;
    private final AtomicInteger assertions = new AtomicInteger();
    private boolean failed;
    private boolean distinctPlayerRegions;
    private boolean connectedPlayersVerified;
    private boolean connectedProbe;

    @Override public void onEnable() {
        if (Boolean.getBoolean("ultrapermissions.performanceProbe")) {
            new PerformanceLoad(this).start();
            return;
        }
        permissions = (UltraPermissions) TechPlugin.getInstance();
        if (permissions == null) throw new IllegalStateException("UltraPermissions did not initialize");
        connectedProbe = permissions.isFolia() || Boolean.getBoolean("ultrapermissions.connectedProbe");
        boolean secondBoot = Files.exists(getDataFolder().toPath().resolve("phase-one.marker"));
        permissions.getScheduler().runTaskLater(() -> run(() -> {
            check(permissions.getPluginEvents() != null, "plugin initialized on the real server");
            check(Bukkit.getPluginManager().isPluginEnabled("UltraPermissions"), "plugin enabled on real server");
            if (secondBoot) {
                verifyPersistenceAfterRestart();
                if (connectedProbe) verifyConnectedPlayerPersistence();
                verifyLanguages();
                check(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "upc ListGroups"),
                    "console command works after plugin reload on a fresh JVM");
                report("passed", 2);
            } else {
                corruptYamlRecovery();
                var release = MinecraftRelease.parse(Bukkit.getBukkitVersion());
                boolean modernLogin;
                try {
                    Class.forName("io.papermc.paper.event.connection.configuration.PlayerConnectionReconfigureEvent",
                        false, Bukkit.getServer().getClass().getClassLoader());
                    modernLogin = true;
                } catch (ClassNotFoundException legacy) {
                    modernLogin = false;
                }
                var listeners = org.bukkit.event.player.PlayerLoginEvent.getHandlerList().getRegisteredListeners();
                boolean earlyLogin = java.util.Arrays.stream(listeners)
                    .anyMatch(listener -> listener.getPlugin() == permissions.getBootstrap());
                check(earlyLogin == !modernLogin, "the permission plugin uses the appropriate login lifecycle");
                if (release.feature() == 26 && release.drop() == 4) {
                    if (Bukkit.getBukkitVersion().startsWith("26.4.1")) {
                        check(release.patch() == 1, "Minecraft 26.4.1 patch is independent of the platform build");
                    }
                    check(MinecraftVersion.getVersion() == MinecraftVersion.MC26_4,
                        "the bundled NBT API recognizes the 26.4 server family");
                }
                check(XMaterial.getVersion() == release.feature(), "material mapping matches the actual server release");
                check(ReflectionUtil.MINOR_VERSION == release.feature() && ReflectionUtil.PATCH_VERSION == release.patch(),
                    "reflection mapping matches the release without interpreting a Paper build as a patch");
                CustomItem item = new CustomItem(Material.DIAMOND).name("Compatibility probe").lore("metadata round trip");
                var source = item.get().clone();
                var sourceMeta = source.getItemMeta();
                sourceMeta.setUnbreakable(true);
                source.setItemMeta(sourceMeta);
                // Test the real inventory representation. Paper 1.20.6 intentionally
                // discards flags for absent components when a Bukkit item becomes native.
                var inventory = Bukkit.createInventory(null, 27, "Compatibility probe");
                inventory.setItem(0, source);
                var runtimeItem = inventory.getItem(0).clone();
                var runtimeMeta = runtimeItem.getItemMeta();
                check(runtimeItem.getType() == Material.DIAMOND && runtimeItem.getAmount() == source.getAmount()
                        && runtimeMeta.getDisplayName().equals(sourceMeta.getDisplayName())
                        && runtimeMeta.getLore().equals(sourceMeta.getLore())
                        && runtimeMeta.isUnbreakable()
                        && runtimeMeta.hasItemFlag(org.bukkit.inventory.ItemFlag.HIDE_UNBREAKABLE),
                    "actual inventory preserves the icon, text, lore and a flag for a present component");
                item = new CustomItem(runtimeItem, false);
                var decoded = SafeItems.decode(SafeItems.encode(item.get()));
                check(decoded.isSimilar(item.get()), "real item metadata codec preserves the complete item");
                check(CustomItem.deserialize(item.serialize()).get().isSimilar(item.get()), "GUI item codec");
                check(inventory.getSize() == 27, "inventory creation");
                verifyStablePlayerHeads();
                verifyUpdateSettings();
                User user = permissions.registerUser(UUID.nameUUIDFromBytes("runtime-probe".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "StorageProbe", false);
                Group group = permissions.getGroupStorage().newGroup("compatibility_probe").create();
                user.addGroup(group);
                user.setPrefix("Admin");
                user.setPrefix("admin");
                check("admin".equals(user.getPrefix().orElse(null)), "case-only prefix change applied");
                group.newPermission("compatibility.allowed").create();
                Group localized = permissions.getGroupStorage().newGroup("probe_scoped")
                    .setWorld(Bukkit.getWorlds().get(0).getName()).create();
                localized.addInheritance(group);
                check(localized.getActiveInheritedGroups().contains(group), "world-specific group can inherit a global group");
                check(user.getActiveGroups().contains(group), "group membership");
                check(!user.getAdditionalPermissions().isEmpty(), "inherited permission storage");
                check(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "upc ListGroups"), "console command dispatch");
                playerPermissions();
                rankPathIsolation();
                commandValidation(user, group);
                verifyLanguages();
                if (connectedProbe) {
                    waitForPlayers(System.nanoTime() + TimeUnit.SECONDS.toNanos(90));
                    return;
                }
                finishFirstBoot();
            }
            Bukkit.shutdown();
        }), 80L);
    }

    private void waitForPlayers(long deadline) throws Exception {
        Player first = Bukkit.getPlayerExact(OfflineProbeClient.FIRST_PLAYER);
        Player second = Bukkit.getPlayerExact(OfflineProbeClient.SECOND_PLAYER);
        if (first == null || second == null || permissions.getUsers().uuid(first.getUniqueId()).isEmpty()
                || permissions.getUsers().uuid(second.getUniqueId()).isEmpty()) {
            if (System.nanoTime() >= deadline) throw new AssertionError("Both loopback clients did not join in time");
            permissions.getScheduler().runTaskLater(() -> run(() -> waitForPlayers(deadline)), 10L);
            return;
        }
        check(permissions.getUsers().uuid(first.getUniqueId()).isPresent()
            && permissions.getUsers().uuid(second.getUniqueId()).isPresent(), "both clients joined through the player lifecycle");
        permissions.getUsers().uuid(first.getUniqueId()).orElseThrow().setSuperadmin(true);
        permissions.getUsers().uuid(second.getUniqueId()).orElseThrow().setSuperadmin(true);

        CompletableFuture<Void> asynchronous = new CompletableFuture<>();
        permissions.getScheduler().runAsync(() -> {
            try {
                check(!Bukkit.isPrimaryThread(), "background work runs on the asynchronous scheduler");
                asynchronous.complete(null);
            } catch (Throwable failure) {
                asynchronous.completeExceptionally(failure);
            }
        });

        CompletableFuture<Void> ready = CompletableFuture.completedFuture(null);
        if (permissions.isFolia()) {
            ready = onPlayer(second, 1L, () -> {
                var location = new Location(second.getWorld(), 2048.5, second.getLocation().getY(), 2048.5);
                return Entity.class.getMethod("teleportAsync", Location.class).invoke(second, location);
            }).thenCompose(teleport -> (CompletableFuture<?>) teleport).thenAccept(success ->
                check(Boolean.TRUE.equals(success), "second client teleported to an independent region"));
        }
        ready.thenCompose(done -> CompletableFuture.allOf(verifyLiveViewer(first, second),
            verifyLiveViewer(second, first), asynchronous)).thenCompose(ignored -> CompletableFuture.allOf(verifyLiveMainMenus(first), verifyLivePermissionEditor(second)))
            .thenCompose(ignored -> verifyLiveDialog(first)).whenComplete((ignored, error) ->
            permissions.getScheduler().run(() -> run(() -> {
                if (error != null) throw new AssertionError("Live player verification failed", error);
                verifyConnectedPlayerPersistence();
                distinctPlayerRegions = permissions.isFolia();
                connectedPlayersVerified = true;
                finishFirstBoot();
                Bukkit.shutdown();
            })));
    }

    private CompletableFuture<Void> verifyLiveViewer(Player player, Player other) {
        return onPlayer(player, 1L, () -> {
            var scheduler = permissions.getSpigotScheduler();
            check(scheduler.owns(player), "permission checks execute on the owning thread");
            if (permissions.isFolia()) check(!scheduler.owns(other), player.getName() + " owns only its own region");
            User user = permissions.getUsers().uuid(player.getUniqueId()).orElseThrow();
            Group group = permissions.getGroups().name("compatibility_probe").orElseThrow();
            user.addGroup(group);
            for (int i = 0; i < 8; i++) user.newPermission("compatibility.live.grant." + i).create();
            user.newPermission("compatibility.live.denied").setPositive(false).create();
            user.newPermission("compatibility.live.world").setWorld(player.getWorld().getName()).create();
            user.newPermission("compatibility.live.otherworld").setWorld("nonexistent_probe_world").create();
            check(player.hasPermission("compatibility.live.grant.0") && player.hasPermission("compatibility.allowed"),
                "live player permissions include direct and inherited grants");
            check(!player.hasPermission("compatibility.live.denied"), "live player explicit denial");
            check(player.isPermissionSet("compatibility.live.denied")
                && player.isPermissionSet(new org.bukkit.permissions.Permission("compatibility.live.denied"))
                && !player.isPermissionSet("compatibility.live.missing"), "explicit denial is distinguishable from an unset node");
            var negative = player.addAttachment(this, "compatibility.live.temporary", false);
            var callbacks = new java.util.concurrent.atomic.AtomicInteger();
            negative.setRemovalCallback(attachment -> callbacks.incrementAndGet());
            check(!player.hasPermission("compatibility.live.temporary") && player.isPermissionSet("compatibility.live.temporary"),
                "negative Bukkit attachment is set");
            check(player.getEffectivePermissions().stream().anyMatch(info -> info.getAttachment() == negative
                && info.getPermission().equals("compatibility.live.temporary") && !info.getValue()), "effective attachment and sign");
            negative.setPermission("compatibility.live.temporary", true);
            check(player.hasPermission("compatibility.live.temporary"), "changing attachment recalculates permissions");
            check(negative.remove() && !negative.remove() && callbacks.get() == 1
                && !player.isPermissionSet("compatibility.live.temporary"), "attachment removal and callback are idempotent");
            check(player.hasPermission("compatibility.live.world") && !player.hasPermission("compatibility.live.otherworld"),
                "live player permissions respect world scope");
            player.addAttachment(this, "compatibility.live.attachment", true, 16);
            check(player.hasPermission("compatibility.live.attachment"), "live player timed attachment applies");
            check(Bukkit.dispatchCommand(player, "uperms"), "live player can open UltraPermissions via command");
            return null;
        }).thenCompose(ignored -> onPlayer(player, 8L, () -> {
            var view = player.getOpenInventory();
            var top = view.getTopInventory();
            check(top.getSize() == 45 && top.getItem(20) != null && top.getItem(20).getType() == Material.PLAYER_HEAD,
                "overview retains the original size and user icon slot");
            check(view.getTitle().equals("Ultra Permissions v" + permissions.getVersion()), "overview retains its title format");
            clickMenu(player, 24);
            return null;
        })).thenCompose(ignored -> this.<Void>onPlayer(player, 18L, () -> {
            var top = player.getOpenInventory().getTopInventory();
            check(top.getSize() == 54 && top.getItem(52) != null, "navigation opens the original Groups inventory");
            check(!player.hasPermission("compatibility.live.attachment"), "timed attachment expires on the owning region");
            player.closeInventory();
            return null;
        }));
    }

    private CompletableFuture<Void> verifyLiveMainMenus(Player player) {
        return openFromOverview(player, 20, false, "Overview > Users")
            .thenCompose(ignored -> openFromOverview(player, 22, false, "Group Paths"))
            .thenCompose(ignored -> openFromOverview(player, 29, true, "Overview > Permission Log"))
            .thenCompose(ignored -> openFromOverview(player, 33, true, "Settings >"));
    }

    private CompletableFuture<Void> openFromOverview(Player player, int slot, boolean expanded, String title) {
        return onPlayer(player, 1L, () -> {
            player.closeInventory();
            check(Bukkit.dispatchCommand(player, "uperms"), "opened overview for " + title);
            return null;
        }).thenCompose(ignored -> onPlayer(player, 6L, () -> {
            if (expanded) clickMenu(player, 40);
            return null;
        })).thenCompose(ignored -> onPlayer(player, 6L, () -> {
            int expected = expanded ? 54 : 45;
            check(player.getOpenInventory().getTopInventory().getSize() == expected, "overview size before " + title);
            clickMenu(player, slot);
            return null;
        })).thenCompose(ignored -> this.<Void>onPlayer(player, 6L, () -> {
            check(player.getOpenInventory().getTitle().startsWith(title), "original menu title for " + title);
            check(player.getOpenInventory().getTopInventory().getSize() == 54, "original menu size for " + title);
            return null;
        }));
    }

    private CompletableFuture<Void> verifyLivePermissionEditor(Player player) {
        return onPlayer(player, 1L, () -> {
            check(Bukkit.dispatchCommand(player, "uperms " + player.getName()), "opened the original user profile");
            return null;
        }).thenCompose(ignored -> onPlayer(player, 6L, () -> {
            var item = player.getOpenInventory().getTopInventory().getItem(13);
            check(item != null && item.getType() == Material.WRITABLE_BOOK, "user permission button retains its original slot");
            clickMenu(player, 13);
            return null;
        })).thenCompose(ignored -> this.<Void>onPlayer(player, 6L, () -> {
            var inventory = player.getOpenInventory().getTopInventory();
            check(inventory.getSize() == 54 && inventory.getItem(49) != null, "permission editor and back button open correctly");
            player.closeInventory();
            return null;
        }));
    }

    private void clickMenu(Player player, int slot) {
        var view = player.getOpenInventory();
        var click = new InventoryClickEvent(view, SlotType.CONTAINER, slot, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        Bukkit.getPluginManager().callEvent(click);
        check(click.isCancelled(), "menu protects the inventory at slot " + slot);
    }

    private CompletableFuture<Void> verifyLiveDialog(Player player) {
        CompletableFuture<Void> completed = new CompletableFuture<>();
        return onPlayer(player, 1L, () -> {
            new UserInput(player, permissions, "Compatibility", "Chat input") {
                @Override public void onClose(Player ignored) {}

                @Override public boolean onResult(String input) {
                    try {
                        check(permissions.getSpigotScheduler().owns(player), "dialog handling returns to the owning region");
                        check("live-probe-input".equals(input), "dialog preserves the entered text");
                        completed.complete(null);
                    } catch (Throwable failure) {
                        completed.completeExceptionally(failure);
                    }
                    return true;
                }
            };
            permissions.getScheduler().runAsync(() -> {
                try {
                    var event = new AsyncPlayerChatEvent(true, player, "live-probe-input", Set.of());
                    Bukkit.getPluginManager().callEvent(event);
                    if (!event.isCancelled()) completed.completeExceptionally(new AssertionError("Dialog input was broadcast"));
                } catch (Throwable failure) {
                    completed.completeExceptionally(failure);
                }
            });
            return null;
        }).thenCompose(ignored -> completed);
    }

    private <T> CompletableFuture<T> onPlayer(Player player, long delay, CheckedSupplier<T> action) {
        CompletableFuture<T> future = new CompletableFuture<>();
        permissions.getSpigotScheduler().runForLater(player, this, () -> {
            try {
                future.complete(action.get());
            } catch (Throwable failure) {
                future.completeExceptionally(failure);
            }
        }, () -> future.completeExceptionally(new IllegalStateException("Test player disconnected")), delay);
        return future;
    }

    private void verifyConnectedPlayerPersistence() {
        var ids = new java.util.HashSet<Integer>();
        for (String name : List.of(OfflineProbeClient.FIRST_PLAYER, OfflineProbeClient.SECOND_PLAYER)) {
            User user = permissions.getUsers().name(name).orElseThrow();
            var checks = user.getPermissions().stream().filter(permission -> permission.getName().startsWith("compatibility.live.grant.")).toList();
            check(checks.size() == 8, "all concurrent grants present for " + name);
            for (var permission : checks) ids.add(permission.getId());
        }
        check(ids.size() == 16, "concurrent grants have distinct storage IDs");
    }

    private void finishFirstBoot() throws Exception {
        report("passed", 1);
        Files.writeString(getDataFolder().toPath().resolve("phase-one.marker"), "phase 1 passed\n");
    }

    private void verifyPersistenceAfterRestart() {
        UUID id = UUID.nameUUIDFromBytes("runtime-probe".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        User persisted = permissions.getUsers().uuid(id).orElseThrow(
            () -> new AssertionError("User was not restored after full server restart"));
        Group group = permissions.getGroups().name("compatibility_probe").orElseThrow(
            () -> new AssertionError("Group was not restored after full server restart"));
        Group scoped = permissions.getGroups().name("probe_scoped").orElseThrow();
        check(scoped.getActiveInheritedGroups().contains(group) && scoped.getInheritedPermissions()
            .name("compatibility.allowed").size() == 1, "maintenance and restart retain the scoped inheritance link");
        check(permissions.getGroupPaths().name("ProbePathA").orElseThrow().getPriority() == 2
            && permissions.getGroupPaths().name("ProbePathB").orElseThrow().getPriority() == 1,
            "custom group path priorities survived restart");
        check(permissions.getGroups().name("probe_copy").orElseThrow().getActiveInheritedGroups().name("probe_other").isPresent(),
            "copied inheritance survived restart");
        check(persisted.getActiveGroups().contains(group), "group membership persisted across full JVM restart");
        check("admin".equals(persisted.getPrefix().orElse(null)), "case-only prefix change persisted across restart");
        check(group.getPermissions().stream().anyMatch(p -> "compatibility.allowed".equals(p.getName())),
            "group permission persisted across server restart");
        check(persisted.getAdditionalPermissions().stream().anyMatch(p -> "compatibility.allowed".equals(p.getName())),
            "inherited permission resolves after restart");
        UUID permissionUser = UUID.nameUUIDFromBytes("permission-probe".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        User user = permissions.getUsers().uuid(permissionUser).orElseThrow(
            () -> new AssertionError("Direct-permission user was not restored"));
        check(user.getPermissions().stream().anyMatch(p -> "compatibility.direct".equals(p.getName())),
            "direct permission persisted across restart");
        check(user.getPermissions().stream().anyMatch(p -> "compatibility.denied".equals(p.getName()) && !p.isPositive()),
            "explicit deny persisted across restart");
    }

    private void verifyStablePlayerHeads() throws Exception {
        String firstSkin = "https://textures.minecraft.net/texture/b3fbd454b599df593f57101bfca34e67d292a8861213d2202bb575da7fd091ac";
        String secondSkin = "https://textures.minecraft.net/texture/b3fbd454b599df593f57101bfca34e67d292a8861213d2202bb575da7fd091ad";
        SkinTexture firstTexture = new SkinTexture(firstSkin, System.currentTimeMillis());
        var authlib = CustomItem.class.getDeclaredMethod("authlibHeadProfile", String.class);
        authlib.setAccessible(true);
        var decode = SkinTexture.class.getDeclaredMethod("fromProfile", authlib.getReturnType());
        decode.setAccessible(true);
        SkinTexture fromProfile = (SkinTexture)decode.invoke(null, authlib.invoke(null, firstSkin));
        check(fromProfile != null && firstSkin.equals(fromProfile.getUrl()), "server Authlib texture round trip");
        SkullMeta first = (SkullMeta) new CustomItem(Material.PLAYER_HEAD).setSkullTexture(firstTexture).get().getItemMeta();
        SkullMeta redrawn = (SkullMeta) new CustomItem(Material.PLAYER_HEAD).setSkullTexture(firstTexture).get().getItemMeta();
        SkullMeta changed = (SkullMeta) new CustomItem(Material.PLAYER_HEAD)
            .setSkullTexture(new SkinTexture(secondSkin, System.currentTimeMillis())).get().getItemMeta();
        SkullMeta fresh = (SkullMeta) new CustomItem(new org.bukkit.inventory.ItemStack(Material.PLAYER_HEAD), false)
            .setSkullTexture(firstTexture).get().getItemMeta();
        check(fresh.getOwnerProfile() != null && fresh.getOwnerProfile().getTextures().getSkin().equals(new URL(firstSkin)),
            "a fresh head receives its texture even without existing item metadata");
        check(first.getOwnerProfile() != null && redrawn.getOwnerProfile() != null && changed.getOwnerProfile() != null,
            "player-head profiles are applied through the runtime skull API");
        check(first.getOwnerProfile().getUniqueId().equals(redrawn.getOwnerProfile().getUniqueId()),
            "identical heads retain one profile identity across GUI redraws");
        check(first.getOwnerProfile().getTextures().getSkin().equals(new URL(firstSkin)),
            "runtime skull metadata preserves the intended skin URL");
        check(!first.getOwnerProfile().getUniqueId().equals(changed.getOwnerProfile().getUniqueId())
                && changed.getOwnerProfile().getTextures().getSkin().equals(new URL(secondSkin)),
            "changed skin URL produces a distinct profile with the new texture");
    }

    private void commandValidation(User user, Group group) {
        var console = Bukkit.getConsoleSender();
        Group scoped = permissions.getGroupStorage().newGroup("probe_scope").create();
        String world = Bukkit.getWorlds().get(0).getName();
        scoped.setWorld(world);
        Bukkit.dispatchCommand(console, "upc RestrictGroupToWorld probe_scope missing_probe_world");
        check(scoped.getWorld().orElse("").equals(world), "unknown world does not make a group global");
        Bukkit.dispatchCommand(console, "upc RestrictGroupToWorld probe_scope all");
        check(scoped.getWorld().isEmpty(), "explicit all clears the world restriction");
        Bukkit.dispatchCommand(console, "upc SetGroups StorageProbe probe_scope missing_probe_group");
        check(user.getActiveGroups().size() == 1 && user.getActiveGroups().contains(group),
            "an unknown group leaves every membership intact");
        scoped.setPriority(97);
        Bukkit.dispatchCommand(console, "upc SetGroupPriority probe_scope 99999");
        check(scoped.getPriority() == 97, "invalid priority does not renumber any group");
        Bukkit.dispatchCommand(console, "upc SetGroupPriority probe_scope 1");
        check(scoped.getPriority() == 1, "valid group priority still works");
        for (String invalid : List.of("deleteUser missing_probe", "DeleteGroup missing_probe",
                "PurgePlayerGroups missing_probe", "RestrictGroupToWorld missing_probe all",
                "RegisterUser 0cfd03b1-35a1-40ee-b385-58a43a54859f InvalidProbe maybe")) {
            Bukkit.dispatchCommand(console, "upc " + invalid);
        }
        check(permissions.getUsers().name("InvalidProbe").isEmpty(), "invalid registration does not create an account");
        Bukkit.dispatchCommand(console, "upc AddGroupPermission probe_scope probe.typo missing_probe_world");
        Bukkit.dispatchCommand(console, "upc AddPlayerPermission StorageProbe probe.typo 5unknown");
        check(scoped.getPermissions().name("probe.typo").isEmpty() && user.getPermissions().name("probe.typo").isEmpty(),
            "a mistyped world or duration does not grant permanent global rights");
        Bukkit.dispatchCommand(console, "upc AddGroupPermission probe_scope probe.duration 1h 30m");
        var duration = scoped.getPermissions().name("probe.duration").get(0);
        check(duration.getWorld().isEmpty() && duration.getExpiration() > System.currentTimeMillis() + 5300000L,
            "a duration without a world is still valid");
        Bukkit.dispatchCommand(console, "upc AddPlayerPermission StorageProbe -probe.scoped " + world + " 1h");
        var scopedNode = user.getPermissions().name("probe.scoped").get(0);
        long end = scopedNode.getExpiration();
        Bukkit.dispatchCommand(console, "upc AddPlayerPermission StorageProbe -probe.scoped " + world + " + 10m");
        check(scopedNode.getExpiration() == end + 600000L && !scopedNode.isPositive()
            && scopedNode.getWorld().orElse("").equals(world), "relative change preserves identity, scope and denial");
        Bukkit.dispatchCommand(console, "upc AddPlayerPermission StorageProbe probe.scoped all");
        check(user.getPermissions().name("probe.scoped").size() == 2, "world and global scopes remain separate");
        Bukkit.dispatchCommand(console, "upc AddPlayerPermission StorageProbe probe.scoped + 1h");
        check(user.getPermissions().name("probe.scoped").stream().anyMatch(p -> p.isPermanent() && p.isPositive()),
            "relative time cannot remove a permanent permission");
    }

    private void rankPathIsolation() {
        Group low = permissions.getGroupStorage().newGroup("probe_low").create();
        Group high = permissions.getGroupStorage().newGroup("probe_high").create();
        Group other = permissions.getGroupStorage().newGroup("probe_other").create();
        var first = new me.TechsCode.UltraPermissions.storage.objects.GroupPath("ProbePathA");
        first.setGroupPath(new java.util.ArrayList<>(List.of(low, high)));
        permissions.getGroupPathStorage().create(first);
        var second = new me.TechsCode.UltraPermissions.storage.objects.GroupPath("ProbePathB");
        second.setGroupPath(new java.util.ArrayList<>(List.of(other)));
        permissions.getGroupPathStorage().create(second);
        first.setPriority(2);
        second.setPriority(1);
        low.addInheritance(other);
        low.setDamage(4);
        low.setModelId(18);
        low.setFormat("{Player} {Message}");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "upc copyGroup probe_low probe_copy");
        Group copy = permissions.getGroups().name("probe_copy").orElseThrow();
        check(copy.getModelId() == 18 && copy.getDamage() == 4 && copy.getPriority() == low.getPriority()
            && "{Player} {Message}".equals(copy.getFormat()), "copyGroup preserves group format, icon metadata and priority");
        check(permissions.getGroups().name("probe_copy").orElseThrow().getActiveInheritedGroups().contains(other),
            "copyGroup includes inherited groups");
        low.removeInheritance(other);
        low.setFormat(null);
        check(low.getFormat() == null, "null format resets the override safely");
        User alice = permissions.registerUser(UUID.nameUUIDFromBytes("rank-audit-alice".getBytes()), "RankAlice", false);
        User bob = permissions.registerUser(UUID.nameUUIDFromBytes("rank-audit-bob".getBytes()), "RankBob", false);
        alice.addGroup(low); bob.addGroup(low);
        first.setEnabled(false);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "promote RankAlice ProbePathA");
        check(alice.getActiveGroups().contains(low) && !alice.getActiveGroups().contains(high),
            "disabled path cannot grant a rank");
        first.setEnabled(true);
        long expiry = System.currentTimeMillis() + 3600000L;
        alice.addGroup(low, expiry);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "promote RankAlice ProbePathA");
        check(alice.getActiveGroups().contains(high) && alice.getGroupExpiry(high.toStored()) == expiry,
            "valid promotion retains expiry on real command path");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "promote RankBob ProbePathB");
        check(bob.getActiveGroups().contains(low) && !bob.getActiveGroups().contains(other), "cross-user/path promote rejected");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "demote RankAlice ProbePathA");
        check(alice.getActiveGroups().contains(low) && alice.getGroupExpiry(low.toStored()) == expiry,
            "valid demotion retains expiry on real command path");
        alice.addGroup(low);
        Group temporaryStep = permissions.getGroupStorage().newGroup("probe_remove").create();
        first.addGroupToGroupPath(temporaryStep);
        first.addGroupToGroupPath(temporaryStep);
        check(first.getGroupPath().size() == 3, "rank cannot be duplicated in path");
        temporaryStep.remove();
        check(first.getGroupPath().equals(List.of(low, high)), "deleting group cleans up rank paths");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "demote RankBob ProbePathB");
        check(bob.getActiveGroups().contains(low) && !bob.getActiveGroups().contains(other), "cross-user/path demote rejected");
    }

    private void verifyUpdateSettings() throws Exception {
        Model parent = new Model();
        new CustomisationPane(null, null, permissions).construct(parent);
        check(parent.getEntries().keySet().equals(java.util.Set.of(20, 23, 26)),
            "customisation keeps the unrelated settings and exposes one updates entry");
        java.lang.reflect.Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
        UpdateViewFixture view = (UpdateViewFixture) unsafe.allocateInstance(UpdateViewFixture.class);
        java.lang.reflect.Field pluginField = UpdateSettingsView.class.getDeclaredField("plugin");
        pluginField.setAccessible(true);
        pluginField.set(view, permissions);
        Model model = new Model();
        view.construct(model);
        check(view.getCurrentSlots() == 45 && model.getEntries().keySet().equals(java.util.Set.of(12, 14, 16, 41))
                && Bukkit.createInventory(null, view.getCurrentSlots(), view.getCurrentTitle()).getSize() == 45,
            "updates subview has five rows, unchanged content slots and Back at the bottom center");
        Button notices = new Button(), downloads = new Button();
        model.getEntries().get(12).button(notices);
        model.getEntries().get(14).button(downloads);
        check(notices.item().get().getType() == Material.PAPER
                && downloads.item().get().getType() == Material.WRITABLE_BOOK,
            "update controls retain their original materials on Paper");

        TranslationManager translations = permissions.getTranslationManager();
        String originalLanguage = translations.getSelectedLanguage();
        Class<?> statusType = Class.forName(Updater.class.getName() + "$Status");
        java.lang.reflect.Constructor<?> status = statusType.getDeclaredConstructor(Updater.State.class, String.class, int.class);
        status.setAccessible(true);
        java.lang.reflect.Field lastStatus = Updater.class.getDeclaredField("lastStatus");
        lastStatus.setAccessible(true);
        Object originalStatus = lastStatus.get(null);
        Updater.clearNotifications();
        try {
            for (String language : List.of("English", "Russian", "Ukrainian")) {
                translations.setSelectedLanguage(language);
                for (Updater.State state : Updater.State.values()) {
                    lastStatus.set(null, status.newInstance(state, "99.0.0", 200));
                    Button info = new Button();
                    model.getEntries().get(16).button(info);
                    var metadata = info.item().get().getItemMeta();
                    String text = org.bukkit.ChatColor.stripColor(metadata.getDisplayName() + " " + String.join(" ", metadata.getLore()));
                    String expected = language.equals("Russian") ? "Статус обновления"
                        : language.equals("Ukrainian") ? "Стан оновлення" : "Update Status";
                    check(info.getActions().isEmpty() && text.contains(expected)
                            && text.contains(permissions.getVersion()) && !text.contains("%version%")
                            && !text.contains("**") && (!language.equals("English") ? !text.contains("Installed version") : true),
                        "real status item metadata, localization and no-action behavior: " + language + "/" + state);
                }
            }
        } finally {
            translations.setSelectedLanguage(originalLanguage);
            Updater.clearNotifications();
            lastStatus.set(null, originalStatus);
        }
    }

    public static final class UpdateViewFixture extends UpdateSettingsView {
        public UpdateViewFixture() { super(null, null); }
        @Override public void construct(Model model) { super.construct(model); }
        @Override public void onBack() {}
    }

    private void verifyLanguages() {
        TranslationManager translations = permissions.getTranslationManager();
        List<String> languages = translations.getAvailableLanguages();
        check(languages.contains("Russian") && languages.contains("Ukrainian"),
            "Russian and Ukrainian translations loaded on real server");
        Map<String, String> russian = translations.getPhrases("Russian");
        Map<String, String> ukrainian = translations.getPhrases("Ukrainian");
        check(russian != null && russian.size() >= 800 && ukrainian != null && ukrainian.size() >= 800,
            "both bundled localizations fully populated at runtime");
        check(russian.containsKey("Updater.noUpdate") && ukrainian.containsKey("Updater.noUpdate"),
            "automatic updater status is localized in both languages");
        check(russian.containsKey("updateSettingsView.status.checkFailed")
                && ukrainian.containsKey("updateSettingsView.status.checkFailed"),
            "new update settings and failure status phrases are registered at runtime");
    }

    private void corruptYamlRecovery() throws Exception {
        Path folder = getDataFolder().toPath();
        Files.createDirectories(folder);
        Path malformed = folder.resolve("corrupt-config.yml");
        String original = "permissions: [unterminated";
        Files.writeString(malformed, original, java.nio.charset.StandardCharsets.UTF_8);
        boolean rejected = false;
        try {
            new SpigotFileConfiguration(malformed.toFile());
        } catch (IllegalStateException expected) {
            rejected = true;
        }
        check(rejected, "corrupt YAML rejected instead of silently loading empty defaults");
        check(original.equals(Files.readString(malformed)), "corrupt YAML preserved for manual recovery");
    }

    private void playerPermissions() throws Exception {
        UUID uuid = UUID.nameUUIDFromBytes("permission-probe".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        User user = permissions.registerUser(uuid, "PermissionProbe", false);
        user.newPermission("compatibility.direct").create();
        user.newPermission("compatibility.denied").setPositive(false).create();
        Player player = (Player) java.lang.reflect.Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class}, (proxy, method, args) -> {
            return switch (method.getName()) {
                case "getUniqueId" -> uuid;
                case "getName" -> "PermissionProbe";
                case "getWorld" -> Bukkit.getWorlds().get(0);
                case "isOnline" -> true;
                case "isOp" -> false;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> method.getReturnType() == boolean.class ? false : null;
            };
        });
        ModifiedPermissible permissible = new ModifiedPermissible(player, permissions, permissions.getPermissionLogger());
        check(permissible.hasPermission("compatibility.direct"), "permission grant with real storage");
        check(!permissible.hasPermission("compatibility.denied"), "permission denial with real storage");
        check(permissible.isPermissionSet("compatibility.denied") && !permissible.isPermissionSet("compatibility.missing"),
            "Bukkit explicit denial is set and missing node is not");
        var attachment = permissible.addAttachment(this, "compatibility.test.attachment", false);
        check(permissible.isPermissionSet("compatibility.test.attachment")
            && !permissible.hasPermission("compatibility.test.attachment"), "attachment explicit denial");
        attachment.unsetPermission("compatibility.test.attachment");
        check(!permissible.isPermissionSet("compatibility.test.attachment"), "unsetting attachment removes override");
        attachment.remove();
        attachmentChildrenAndDefaults(permissible);
        user.newPermission("compatibility.elapsed").setExpiration(1L).create();
        check(!permissible.hasPermission("compatibility.elapsed"), "expired grant is ineffective before cleanup");
        permissions.setToggledPluginsRegistry(new java.util.ArrayList<>(List.of("Ignored", "SECOND")));
        permissible.hasPermission("ignored.example");
        permissible.hasPermission("second.example");
        permissible.hasPermission("visible.example");
        var logged = java.util.Arrays.stream(permissions.getLoggedPermissionChecks())
            .map(entry -> entry.getPermission()).toList();
        check(!logged.contains("ignored.example") && !logged.contains("second.example") && logged.contains("visible.example"),
            "independent case-insensitive permission log filters");
        permissions.setToggledPluginsRegistry(new java.util.ArrayList<>());
        java.lang.reflect.Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
        String craftPackage = Bukkit.getServer().getClass().getPackage().getName();
        Player craftPlayer = (Player) unsafe.allocateInstance(Class.forName(craftPackage + ".entity.CraftPlayer"));
        me.TechsCode.UltraPermissions.internal.PermissibleInjector.inject(craftPlayer, permissible);
        java.lang.reflect.Field field = Class.forName(craftPackage + ".entity.CraftHumanEntity").getDeclaredField("perm");
        field.setAccessible(true);
        check(field.get(craftPlayer) == permissible, "actual CraftPlayer permission field injection");
    }

    private void attachmentChildrenAndDefaults(ModifiedPermissible permissible) {
        var registry = Bukkit.getPluginManager();
        boolean defaults = permissions.isDefaultPermissionsEnabled();
        var parent = new org.bukkit.permissions.Permission("compatibility.test.parent",
            org.bukkit.permissions.PermissionDefault.FALSE,
            Map.of("compatibility.test.granted", true, "compatibility.test.refused", false));
        var standard = new org.bukkit.permissions.Permission("compatibility.test.standard",
            org.bukkit.permissions.PermissionDefault.TRUE);
        registry.addPermission(parent);
        registry.addPermission(standard);
        try {
            permissions.setDefaultPermissions(true);
            check(permissible.hasPermission(standard), "enabling defaults reaches existing players");
            permissions.setDefaultPermissions(false);
            check(!permissible.hasPermission(standard), "disabling defaults reaches existing players");
            var inherited = permissible.addAttachment(this, parent.getName(), true);
            check(permissible.hasPermission("compatibility.test.granted")
                && permissible.isPermissionSet("compatibility.test.refused") && !permissible.hasPermission("compatibility.test.refused"),
                "attached parent propagates positive and negative child flags");
            inherited.setPermission(parent, false);
            check(!permissible.hasPermission("compatibility.test.granted") && permissible.hasPermission("compatibility.test.refused"),
                "Bukkit attachment child flags invert with the parent");
            permissible.clearPermissions();
            permissible.recalculatePermissions();
            check(permissible.getEffectivePermissions().stream().anyMatch(value -> value.getAttachment() == inherited
                && value.getPermission().equals("compatibility.test.refused") && value.getValue()),
                "recalculation preserves attachments and exposes child origin");
            var direct = permissible.addAttachment(this, "compatibility.test.refused", false);
            check(!permissible.hasPermission("compatibility.test.refused"), "a conflicting attachment denial wins");
            direct.setRemovalCallback(removed -> { throw new IllegalStateException("simulated owner callback failure"); });
            permissible.addAttachment(this, "compatibility.test.after", true);
            permissible.removeAttachments(this);
            check(!permissible.isPermissionSet("compatibility.test.after")
                && !permissible.isPermissionSet("compatibility.test.granted") && !inherited.remove(),
                "removal cleans every attachment even when a plugin callback fails");
        } finally {
            permissions.setDefaultPermissions(defaults);
            registry.removePermission(parent);
            registry.removePermission(standard);
        }
    }

    private void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        assertions.incrementAndGet();
        getLogger().info("PASS: " + message);
    }

    private void run(Checked action) {
        if (failed) return;
        try { action.run(); }
        catch (Throwable error) {
            failed = true;
            getLogger().log(java.util.logging.Level.SEVERE, "Runtime probe failed", error);
            try { report("failed", Files.exists(getDataFolder().toPath().resolve("phase-one.marker")) ? 2 : 1); } catch (Exception ignored) {}
            Bukkit.shutdown();
        }
    }

    private void report(String status, int boot) throws Exception {
        Files.createDirectories(getDataFolder().toPath());
        String json = "{\"status\":\"" + status + "\",\"boot\":" + boot + ",\"assertions\":" + assertions
            + ",\"platform\":\"" + (permissions.isFolia() ? "Folia" : Bukkit.getName())
            + "\",\"connected_player_test\":" + connectedPlayersVerified
            + ",\"distinct_player_regions\":" + distinctPlayerRegions
            + ",\"server\":\"" + Bukkit.getBukkitVersion() + "\",\"java\":\"" + System.getProperty("java.version") + "\"}\n";
        Files.writeString(getDataFolder().toPath().resolve("verification.json"), json);
        getLogger().info("RUNTIME_PROBE " + status + " (" + assertions + " assertions)");
    }

    private interface CheckedSupplier<T> { T get() throws Exception; }

    private interface Checked { void run() throws Exception; }
}
