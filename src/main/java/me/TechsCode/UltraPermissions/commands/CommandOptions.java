package me.TechsCode.UltraPermissions.commands;

import java.util.ArrayList;
import java.util.List;
import me.TechsCode.UltraPermissions.UltraPermissions;
import me.TechsCode.UltraPermissions.base.legacy.Tools;
import me.TechsCode.UltraPermissions.base.networking.NServer;
import me.TechsCode.UltraPermissions.base.visual.Colors;
import me.TechsCode.UltraPermissions.dependencies.commons.lang3.ArrayUtils;
import org.bukkit.Bukkit;

public class CommandOptions {
   private String world = null;
   private String server = null;
   private String operator;
   private long expiration = 0L;
   private final long secs;

   public CommandOptions(UltraPermissions var1, List<String> var2) {
      this(var1, var2.toArray(new String[0]));
   }

   public CommandOptions(UltraPermissions var1, String[] var2) {
      super();
      this.operator = "";
      if (ArrayUtils.contains(var2, "local")) {
         this.server = var1.getThisServer().map(NServer::getName).orElse(null);
      }

      if (ArrayUtils.contains(var2, "bungee")) {
         this.server = "BungeeCord";
      }

      this.secs = Tools.getTimeSecondsFromString(String.join(" ", var2));
      if (this.secs != 0L) {
         this.expiration = System.currentTimeMillis() + this.secs * 1000L;
      }

      Bukkit.getWorlds().stream().filter(var1x -> ArrayUtils.contains(var2, var1x.getName())).forEach(var1x -> this.world = var1x.getName());
   }

   private CommandOptions(String server, String world, String operator, long seconds) {
      this.server = server;
      this.world = world;
      this.operator = operator;
      this.secs = seconds;
      this.expiration = seconds == 0L ? 0L : Math.addExact(System.currentTimeMillis(), Math.multiplyExact(seconds, 1000L));
   }

   static long durationSeconds(String token) {
      if (!token.matches("[0-9]+[dhms]")) throw new IllegalArgumentException();
      long value = Long.parseLong(token.substring(0, token.length() - 1));
      long unit = switch (token.charAt(token.length() - 1)) {
         case 'd' -> 86400L;
         case 'h' -> 3600L;
         case 'm' -> 60L;
         default -> 1L;
      };
      return Math.multiplyExact(value, unit);
   }

   // Server and world are positional scopes. A malformed option must never widen a grant.
   static CommandOptions permission(UltraPermissions plugin, List<String> tokens, boolean networked) {
      String server = null;
      String world = null;
      String operator = "";
      boolean worldSpecified = false;
      boolean serverSpecified = false;
      boolean durationSpecified = false;
      long seconds = 0L;
      for (String token : tokens) {
         if (networked && !serverSpecified) {
            serverSpecified = true;
            if (token.equalsIgnoreCase("local")) {
               server = plugin.getThisServer().map(NServer::getName).orElseThrow(IllegalArgumentException::new);
            } else if (token.equalsIgnoreCase("bungee")) {
               server = "BungeeCord";
            } else if (!token.equalsIgnoreCase("all")) {
               server = plugin.getNetworkManager().getServerFromName(token).map(NServer::getName)
                  .orElseThrow(IllegalArgumentException::new);
            }
         } else if (token.equals("+") || token.equals("-")) {
            if (!operator.isEmpty()) throw new IllegalArgumentException();
            operator = token;
         } else if (token.matches("[0-9]+[dhms]")) {
            durationSpecified = true;
            seconds = Math.addExact(seconds, durationSeconds(token));
         } else if (!networked && (token.equalsIgnoreCase("local") || token.equalsIgnoreCase("bungee"))) {
            if (serverSpecified) throw new IllegalArgumentException();
            serverSpecified = true;
            server = token.equalsIgnoreCase("bungee") ? "BungeeCord" : null;
         } else {
            if (worldSpecified) throw new IllegalArgumentException();
            worldSpecified = true;
            if (!token.equalsIgnoreCase("all")) {
               var loaded = Bukkit.getWorld(token);
               if (loaded == null) throw new IllegalArgumentException();
               world = loaded.getName();
            }
         }
      }
      if (networked && !serverSpecified) throw new IllegalArgumentException();
      if ((durationSpecified || !operator.isEmpty()) && seconds == 0L) throw new IllegalArgumentException();
      return new CommandOptions(server, world, operator, seconds);
   }

   public String getWorld() {
      return this.world;
   }

   public String getServer() {
      return this.server;
   }

   public long getExpiration() {
      return this.expiration;
   }

   public long getSecs() {
      return this.secs;
   }

   public String getCombinedInfo() {
      return getCombinedInfo(true);
   }

   String getCombinedInfo(boolean includeServer) {
      ArrayList var1 = new ArrayList();
      if (this.expiration != 0L) {
         var1.add(Tools.getTimeString(this.secs));
      }

      if (includeServer && this.server != null) {
         var1.add(this.server);
      }

      if (this.world != null) {
         var1.add(this.world);
      }

      return var1.isEmpty()
         ? ""
         : Colors.GRAY + " (" + Colors.YELLOW + this.operator + String.join(Colors.DARK_GRAY + " | " + Colors.YELLOW, var1) + Colors.GRAY + ")";
   }

   public void setOperator(String var1) {
      this.operator = var1;
   }

   public String getOperator() {
      return this.operator;
   }
}
