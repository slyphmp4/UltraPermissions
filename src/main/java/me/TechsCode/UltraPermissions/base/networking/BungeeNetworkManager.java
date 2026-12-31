package me.TechsCode.UltraPermissions.base.networking;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import me.TechsCode.UltraPermissions.base.BungeeTechPlugin;
import me.TechsCode.UltraPermissions.base.messaging.Message;
import net.md_5.bungee.api.config.ServerInfo;

public class BungeeNetworkManager {
   private final BungeeTechPlugin plugin;

   public BungeeNetworkManager(BungeeTechPlugin plugin) {
      this.plugin = plugin;
      if (plugin.getMessagingService().isEnabled()) {
         plugin.getScheduler().runTaskTimer(this::sendServerList, 10L, 100L);
      }
   }

   private void sendServerList() {
      ServerList servers = new ServerList();
      for (ServerInfo backend : this.plugin.getBootstrap().getProxy().getServers().values()) {
         if (!(backend.getSocketAddress() instanceof InetSocketAddress address)) continue;
         String host = address.isUnresolved() ? address.getHostString() : address.getAddress().getHostAddress();
         NServer server = new NServer(backend.getName(), host, address.getPort(), new ArrayList<>());
         for (var player : backend.getPlayers()) {
            server.getPlayers().add(new NPlayer(player.getUniqueId(), player.getName(), server));
         }
         servers.add(server);
      }
      NetworkData data = new NetworkData(this.plugin.getVersion(), servers);
      this.plugin.getMessagingService().send(new Message("networking", data.toJsonObject()));
   }
}
