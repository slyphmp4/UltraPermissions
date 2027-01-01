[English](CONFIGURATION.md) · [Українська](CONFIGURATION.uk.md) · [Русский](CONFIGURATION.ru.md)

# Configure UltraPermissions 5.6.22

**If startup stops**, check the console, credentials, database access, JDBC driver and TLS settings. Restore damaged files from backup before restarting. When a configured permission store cannot be read, UltraPermissions stops the server or proxy to avoid loading stale rights. A standalone server without MySQL uses local files.

MySQL result reads stream rows and permit up to 64 MiB of encoded values per read. Writes remain acknowledged after completion and can block on a slow database/disk.

## Single server

For a standalone server using local JSON storage, no additional setup is required: the inter-server channel is disabled, and regular commands and the GUI use the existing superadmin model.

## Proxy and backends

Use the same plugin version on the proxy and every backend. Point the nodes at the same MySQL database and make MySQL Connector/J available on each node, including BungeeCord. The channel carries change notifications. Each node reads the corresponding records from the database.

The first startup creates `plugins/UltraPermissions/security.properties` with a new random 32-byte key and `messaging-enabled=false`. For a cluster, copy **only the same network-key and realm** from one trusted node to the others. Assign distinct node-id values, and enable messaging-enabled after configuring all nodes. Never send the key through game chat or plugin messaging. Restrict file access to the server owner; configure the appropriate ACL on Windows.

Proxy:

```properties
messaging-enabled=true
realm=ultrapermissions
node-id=proxy
proxy-id=proxy
network-key=<BASE64_KEY_32_BYTES>
```

Backend named survival in the BungeeCord configuration:

```properties
messaging-enabled=true
realm=ultrapermissions
node-id=survival
proxy-id=proxy
network-key=<SAME_KEY>
```

Replace `<BASE64_KEY_32_BYTES>` and `<SAME_KEY>` with the same private key, encoded as Base64.

On the proxy, set `node-id` equal to `proxy-id`. On each backend, set `node-id` to the exact `ServerInfo` name in BungeeCord, including case. Using `BungeeCord` or the proxy ID as a backend ID disables messaging, even if the case differs. Use 1–64 characters from `A–Z`, `a–z`, `0–9`, `_`, `.`, `-` for IDs and `realm`. Restart after changes.

With messaging enabled and the configuration accepted, the backend uses its `node-id` for server-specific permissions before the first player joins. It needs no public IP lookup. The live server list and notifications travel over player connections, so updates may be delayed while a server is empty.

The new `ultrapermissions:secure` channel uses HMAC-SHA256, direction/sender/recipient/realm, a 30-second time window and a nonce. Node clocks must be synchronized. The proxy consumes this channel, including client-originated and invalid packets. A backend does not trust a message merely because a Player is present: signature verification must succeed. Packet size and rate are bounded: 100 verification attempts per second globally and 40 accepted messages per second per sender; the backend queue is limited to 256. Messages may be dropped under overload. Synchronization is limited to 64 concurrent jobs and coalesces repeated notifications.

Do not include the key in a distributed project or JAR. If it is compromised, replace it on every node. A firewall, a backend closed to direct access and protected forwarding remain part of a correct network setup.

## Local MySQL credentials

The password is no longer sent from a backend to the proxy. Configure every node independently: the existing local Registry remains supported, or create `plugins/UltraPermissions/mysql.properties` on the relevant node:

```properties
hostname=db.example.net
port=3306
database=permissions
username=ultrapermissions_node
password=<LOCAL_PASSWORD>
ssl=true
```

Replace `<LOCAL_PASSWORD>` with that node's local database password. The hostname must match the name/IP in the certificate. Use a DNS name for IPv6. The UTF-8 file is read by the standard Java Properties parser; escape backslashes in values. This is a local secret: do not copy the file into a public project or grant access to players or unrelated backup readers.

When mysql.properties exists, it overrides the Registry's startup credentials/TLS settings. GUI changes do not update this file; reconcile it manually before the next startup. An incomplete/invalid file stops MySQL startup instead of enabling an insecure fallback. To return to the local Registry, remove mysql.properties from the configuration directory yourself.

For a remote host, `ssl=false` is rejected before connecting. VERIFY_IDENTITY checks the CA and server name; downgrade, unverified RSA-key retrieval, local infile and multi-queries are disabled. A driver that does not advertise VERIFY_IDENTITY support is rejected before credentials are sent. The server supplies the actual JDBC driver; it is not included in this JAR. For a private CA, configure the JVM trust store using the actual Connector/J settings, then verify that an invalid certificate/name is rejected.

TLS is on by default. Only `localhost` and `127.0.0.1` accept `ssl=false`. Give each node a separate account with `CREATE`, `SELECT`, `INSERT`, `UPDATE` and `DELETE` on the plugin database only. Startup creates missing tables and leaves existing tables in place.

[Official TLS settings](https://dev.mysql.com/doc/connector-j/en/connector-j-connp-props-security.html).

## Transferring data and importing permissions

**Back up both stores first.** Plan downtime and pause writes on all other nodes. A transfer or import disconnects players and blocks new logins on the server running it. Run one operation at a time.

- To copy local files to MySQL, run `upc Transfer File MySQL` from the server console. To export from MySQL, run `upc Transfer MySQL File`. Both directions require a working database. The destination becomes a verified copy of `Groups`, `GroupPaths`, `Users` and `Permissions`. Destination-only records are removed. A completely empty source cannot replace a populated destination. Registry settings and credentials stay in place.
- Both transfer directions and imports into MySQL require InnoDB for all four tables. SQL writes use a single transaction. File replacement is atomic per file. A crash can interrupt the sequence, so keep the full backup.
- Importing from LuckPerms or PermissionsEx replaces the active data. Existing superadmin flags carry over by UUID. A rank path survives only if all its groups are present. LuckPerms permits one `world` and one `server` per permission, including grants and denials with expiry. Additional contexts or unsupported conditional inheritance stop the import. PermissionsEx imports permanent permission records.

After successful verification the server stops. Check the console and select the intended storage configuration before restarting. A transfer does not switch the startup settings. On a recoverable error, logins reopen. If the commit or rollback cannot be confirmed, the server stops. Compare both stores with the backup before retrying.

## Updates, GUI and legacy icons

Under Settings → Customisation → Update Settings, the TechsCode-style GUI has independent controls for chat update notices and verified automatic GitHub Release downloads. Only superadmins receive update notices. Turning off automatic downloads still permits chat-only update checks; turning off chat notices does not stop automatic downloads. Both switches are persisted. Existing installations inherit their former `updaterEnabled` setting for both switches until they are configured separately.

The five-row subview contains these two switches plus an informational status item in their existing positions. The standard Back sign is centered in the bottom row. Opening it requests an asynchronous check using the existing GitHub cache and rate limits. With both switches off, only this explicit menu entry checks metadata; it does not enable preferences, send chat notices or download a JAR. Status distinguishes a current version, an available update, checking/downloading, a prepared restart, missing releases and check/download errors. The installed and known latest release versions appear in the item lore.

When enabled, the automatic updater verifies a published stable Release JAR and stages it for the next **manual** server restart. It does not hot-load plugins, force a restart or accept restart/update commands from proxy messages, even with a valid signature. Local administrative GUI actions require a current superadmin role in every handler.

Back up the plugin's runtime data/database before deployment. New icons use the UPI1 prefix and JSON format. Ordinary legacy Bukkit/Guava streams are read with limits on classes, aliases, depth, object references and arrays. An unknown format/component produces an explicit error rather than arbitrary class execution. Data is neither converted by an external tool nor erased in bulk. Test nonstandard legacy components on a data copy on a test server.

CI tests isolated servers and two loopback clients on Minecraft 26.4.1 with Java 25. Live proxy networks and real TLS negotiation are outside that test. See [compatibility](COMPATIBILITY.md) and [security changes](SECURITY-CHANGES.md). Configure the bundled bStats telemetry in `plugins/bStats/config.yml`; local configuration files/keys must not be published to Git.
