package org.example.ontouml.validation.papyrus;

import java.util.Set;

import org.eclipse.emf.transaction.TransactionalEditingDomain;

/**
 * Read-only facts about validation sessions, for the acceptance tests only (the package is
 * exported to the test bundle alone). Holds no model object.
 */
public final class ValidationProbe {
    private ValidationProbe() {
    }

    /** The rules enabled and evaluated by the most recent session, its finding count and failure kind. */
    public record Run(Set<String> enabledRules, Set<String> evaluatedRules, int findings, String failure) {
    }

    public static Run lastRun() {
        return Sessions.lastRun();
    }

    public static int sessionCount() {
        return Sessions.count();
    }

    /** Makes the next evaluation fail inside the engine, as a rule-engine defect would. */
    public static void injectEngineFault(String message) {
        ValidationSession.injectedFault = message;
    }

    public static boolean holdsSession(TransactionalEditingDomain domain) {
        return Sessions.holds(domain);
    }
}
