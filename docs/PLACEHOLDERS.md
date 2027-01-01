[English](PLACEHOLDERS.md) · [Українська](PLACEHOLDERS.uk.md) · [Русский](PLACEHOLDERS.ru.md)

# Integrations and placeholders

Vault provides the permissions/chat integration; PlaceholderAPI and MVdWPlaceholderAPI expose data to compatible plugins. NametagEdit handles name/prefix display when the integration is present. Install these plugins separately when needed; do not copy compile-only API files from the source project onto the server.

## Vault

The `OfflinePlayer` methods use the UUID, even after a name change. A null world selects rules without a world restriction. Repeating an active grant or group assignment preserves its expiry. Removing a permission matches its sign, server and world, so removing a world-specific rule leaves a global rule intact.

## PlaceholderAPI

Identifier: `uperms`. Base placeholders:

| Placeholder | Purpose |
|---|---|
| `%uperms_prefix%` | Player prefix, or the first group's prefix |
| `%uperms_prefix_color%` | Color of the player prefix, or the first group's prefix |
| `%uperms_prefixes%` | Player prefix combined with group prefixes |
| `%uperms_rank%` | Name of the first group |
| `%uperms_rank_timer%` | Timer of the next highest temporary group |
| `%uperms_rank_timer_detailed%` | Detailed timer of the next highest temporary group |
| `%uperms_ranks%` | Names of all groups |
| `%uperms_secondaryprefix%` | Prefix of the second group |
| `%uperms_secondarysuffix%` | Suffix of the second group |
| `%uperms_suffix%` | Player suffix, or the first group's suffix |
| `%uperms_suffix_color%` | Color of the player suffix, or the first group's suffix |
| `%uperms_suffixes%` | Combined suffixes of all groups |

The plugin's native template format uses `{Prefix}`, `{Rank}`, `{Rank_timer}` and the corresponding names from the list, depending on the place of use. A PlaceholderAPI request must have a user context; values depend on the world/server and active groups.

### Queries for a specific group or permission

| Example | Result |
|---|---|
| `%uperms_has_group_vip_one%` | `true` for active direct membership, otherwise `false` |
| `%uperms_inherits_group_vip_one%` | `direct`, `indirect` or an empty string |
| `%uperms_has_permission_vip.some_test%` | `true` or `false`, including inherited and wildcard rules |
| `%uperms_rank_timer_vip_one%` | Remaining direct membership time |
| `%uperms_rank_timer_detailed_vip_one%` | The same timer with more detail |
| `%uperms_permission_timer_vip.some_test%` | Timer for an exact personal rule |
| `%uperms_User_Test_permission_timer_vip.some_test%` | Personal rule timer for the saved user `User_Test` in the request context |

Names and nodes can contain underscores. For offline requests only rules without a world restriction apply. A timer for a specific group or node returns an empty string if no current assignment matches, including inherited-only membership. An active assignment with no expiry shows the localized permanent label. A personal denial can also have a timer. Use `has_permission` to check access.
