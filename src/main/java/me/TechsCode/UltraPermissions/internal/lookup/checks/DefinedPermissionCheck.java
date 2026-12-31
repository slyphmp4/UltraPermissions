package me.TechsCode.UltraPermissions.internal.lookup.checks;

import java.util.List;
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
      Permission match = null;
      for (Permission rule : this.definedPermissions) {
         if (rule.isExpired()) continue;
         // Providers supply personal rules, direct groups in priority order, then
         // inherited groups. Within a holder an explicit denial wins ties.
         if (match != null && !match.getHolder().equals(rule.getHolder()) && !rule.getHolder().isUser()) continue;
         for (String node : rule.asNode().getSelfAndContainedPermissions()) {
            if (!node.equalsIgnoreCase(candidate)) continue;
            if (match == null || !rule.isPositive() || (!match.getHolder().isUser() && rule.getHolder().isUser())) {
               match = rule;
            }
            if (match.getHolder().isUser() && !match.isPositive()) return outcome(match);
            break;
         }
      }
      return match == null ? null : outcome(match);
   }

   private static LookupOutcome outcome(Permission rule) {
      return rule.isPositive() ? new LookupOutcome(true, "Through Permission '" + rule.getName() + "'")
         : new LookupOutcome(false, "Negated from -" + rule.getName());
   }

   public abstract List<Permission> getDefinedPermissions();
}
