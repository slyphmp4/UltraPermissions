package me.TechsCode.UltraPermissions.internal.lookup.checks;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import me.TechsCode.UltraPermissions.internal.lookup.LookupCheck;
import me.TechsCode.UltraPermissions.internal.lookup.LookupOutcome;
import me.TechsCode.UltraPermissions.storage.objects.Permission;

public abstract class DefinedPermissionCheck implements LookupCheck {
   private final List<Permission> definedPermissions = this.getDefinedPermissions();

   public DefinedPermissionCheck() {
      super();
   }

   @Override
   public LookupOutcome perform(String candidate) {
      return evaluate(this.definedPermissions, candidate);
   }

   public static LookupOutcome evaluate(List<Permission> rules, String candidate) {
      Permission match = null;
      for (Permission rule : rules) {
         if (rule.isExpired()) continue;
         if (match != null && prefer(match, rule) == match) continue;
         for (String node : rule.asNode().getSelfAndContainedPermissions()) {
            if (!node.equalsIgnoreCase(candidate)) continue;
            match = rule;
            if (match.getHolder().isUser() && !match.isPositive()) return outcome(match);
            break;
         }
      }
      return match == null ? null : outcome(match);
   }

   /** One short-lived index per enumeration. Never retain one across changes to the model. */
   public static LookupCheck indexed(List<Permission> rules) {
      Map<String, Permission> index = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
      for (Permission rule : rules) {
         if (rule.isExpired()) continue;
         for (String node : rule.asNode().getSelfAndContainedPermissions()) {
            index.merge(node, rule, DefinedPermissionCheck::prefer);
         }
      }
      return candidate -> {
         Permission rule = index.get(candidate);
         if (rule == null) return null;
         return rule.isExpired() ? evaluate(rules, candidate) : outcome(rule);
      };
   }

   // Providers supply personal rules, direct groups in priority order and then
   // inherited groups. A denial wins a tie within the same holder.
   private static Permission prefer(Permission first, Permission next) {
      if (!first.getHolder().isUser() && next.getHolder().isUser()) return next;
      if (!next.isPositive() && first.getHolder().equals(next.getHolder())) return next;
      return first;
   }

   private static LookupOutcome outcome(Permission rule) {
      return rule.isPositive() ? new LookupOutcome(true, "Through Permission '" + rule.getName() + "'")
         : new LookupOutcome(false, "Negated from -" + rule.getName());
   }

   public abstract List<Permission> getDefinedPermissions();
}
