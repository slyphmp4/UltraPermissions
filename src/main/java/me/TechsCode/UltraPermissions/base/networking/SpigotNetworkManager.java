package me.TechsCode.UltraPermissions.base.networking;

import java.util.ArrayList;
import java.util.Optional;
import java.util.stream.Collectors;
import me.TechsCode.UltraPermissions.base.SpigotTechPlugin;
import org.bukkit.Bukkit;

public class SpigotNetworkManager {
   private final NServer local;
   private volatile NetworkData networkData;

   public SpigotNetworkManager(SpigotTechPlugin plugin) {
      this.local = plugin.getMessagingService().configuredNodeId().map(name -> {
         String ip = Bukkit.getIp();
         return new NServer(name, ip == null || ip.isBlank() ? "0.0.0.0" : ip, Bukkit.getPort(), new ArrayList<>());
      }).orElse(null);
      plugin.getMessagingService().register(message -> {
         if ("networking".equals(message.getKey())) {
            this.networkData = NetworkData.fromJsonObject(message.getData());
         }
      });
   }

   public Optional<NetworkData> getData() {
      return Optional.ofNullable(this.networkData);
   }

   public Optional<NServer> getThisServer() {
      if (this.local == null) return Optional.empty();
      // A backend can share its address or use a different local port behind NAT.
      // The exact name also identifies the recipient of signed proxy messages.
      NetworkData current = this.networkData;
      if (current != null) {
         for (NServer server : current.getServerList()) {
            if (this.local.getName().equals(server.getName())) return Optional.of(server);
         }
      }
      return Optional.of(this.local);
   }

   public Optional<NServer> getServerFromName(String name) {
      if (this.local != null && this.local.getName().equalsIgnoreCase(name)) return getThisServer();
      return getData().flatMap(data -> data.getServerList().stream()
         .filter(server -> server.getName().equalsIgnoreCase(name)).findFirst());
   }

   public Optional<ServerList> getServersContains(String text) {
      return getData().map(data -> data.getServerList().stream().filter(server -> server.getName().contains(text))
         .collect(Collectors.toCollection(ServerList::new)));
   }

   public Optional<NServer> getServerEqualsPort(int port) {
      return getData().flatMap(data -> data.getServerList().stream().filter(server -> server.getPort() == port).findFirst());
   }
}
