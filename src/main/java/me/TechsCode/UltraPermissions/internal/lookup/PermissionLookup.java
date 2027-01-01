package me.TechsCode.UltraPermissions.internal.lookup;

import me.TechsCode.UltraPermissions.internal.Node;

public abstract class PermissionLookup {
   private final Node permission;
   private LookupOutcome outcome;

   public PermissionLookup(String var1) {
      super();
      this.permission = new Node(var1);
      this.outcome = null;
   }

   public LookupOutcome getOutcome() {
      return this.outcome;
   }

   public LookupOutcome perform() {
      if (this.outcome != null) {
         return this.outcome;
      }

      // Build the checks only once per lookup, not again for every wildcard candidate.
      // Their priority and the original wildcard traversal order must not change.
      this.outcome = firstMatch(this.permission, this.getChecks());
      // Reusing a lookup after a miss must still observe newly added rules.
      return this.outcome != null ? this.outcome : new LookupOutcome(false, null);
   }

   /** Resolve a single candidate set with already prepared checks. */
   public static LookupOutcome resolve(Node permission, LookupCheck... checks) {
      LookupOutcome match = firstMatch(permission, checks);
      return match != null ? match : new LookupOutcome(false, null);
   }

   private static LookupOutcome firstMatch(Node permission, LookupCheck[] checks) {
      for (String candidate : permission.getSelfAndWildcards()) {
         for (LookupCheck check : checks) {
            LookupOutcome result = check.perform(candidate);
            if (result != null) return result;
         }
      }

      return null;
   }

   public abstract LookupCheck[] getChecks();
}
