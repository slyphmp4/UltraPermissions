[English](PERMISSIONS.md) · [Українська](PERMISSIONS.uk.md) · [Русский](PERMISSIONS.ru.md)

# Permissions and access model

## Internal superadmin

Superadmin is **a flag on an UltraPermissions User record**. The GUI has no `ultrapermissions.admin` permission node. OP status or `*` alone does not replace this flag when opening `/uperms` or checking administrative `/upc` branches.

- Grant it: console `upc AddSuperAdmin <User>`.
- Revoke it: `upc RemoveSuperAdmin <User>`.
- Revoke it from everyone: `upc PurgeSuperAdmins`.

The GUI requires a player with the current flag; console administration uses `/upc`. Once the role is revoked, an existing GUI/chat session can no longer change permissions. Administrative command branches also check the role again.

## Available permission nodes

| Node | Purpose |
|---|---|
| `ultrapermissions.commands.promote` | Access to `/promote <User> <GroupPath>` |
| `ultrapermissions.commands.demote` | Access to `/demote <User> <GroupPath>` |

Other administrative operations use the internal superadmin flag. These two commands use ordinary Bukkit permission checks; OP/default rules depend on the server and plugin configuration. Do not assume that additional `ultrapermissions.*` nodes exist for administrative actions.

## Delegating groups

Configure delegable groups and maximum durations in the group editor. A player can use the following `/upc` branches while their directly assigned group is active on the current server and in the current world.

- `AddGroup`: only approved groups and allowed durations.
- `listGroupPermissions`, `listPlayerPermissions`: list viewing.

Delegation does not grant the GUI editor, user creation, suffix editing or other administrative operations. Those require superadmin. An unknown user is denied access without an exception.

## Permission evaluation

`example.node` grants a permission and `-example.node` denies it. Only unexpired rules and memberships matching the current server and world apply. A scoped group can inherit a global parent. At every link, each server or world restriction on the parent must match the child. Incompatible links stay saved but are inactive.

For a regular player, Bukkit checks the exact node first. For `example.deep.node`, the wildcard order is `*`, `example.*`, `example.deep.*`, then `example.deep.node.*`. The first match decides the result.

1. For each candidate, Bukkit attachments take precedence over stored rules.
2. Among stored rules for that candidate, personal rules come first, then directly assigned groups by priority (`1` is highest), then inherited groups. If the same user or group both grants and denies the same candidate, the denial wins.
3. Bukkit defaults are used only if no rule matched and the setting is enabled. Changes to this setting take effect immediately.

Operators normally pass permission checks. With negative overrides enabled, a matching personal denial can block an operator, including a scoped wildcard such as `-example.*`. An exact personal grant takes precedence over that wildcard. Check the permission log to see which rule determined the result.

The console and trusted plugins with API access form an administrative trust boundary. A shared cluster HMAC key implies trust in every holder. Players must not have access to the MySQL account or the Registry/mysql.properties/security.properties files.
