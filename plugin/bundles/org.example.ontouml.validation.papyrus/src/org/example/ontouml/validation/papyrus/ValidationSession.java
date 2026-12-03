package org.example.ontouml.validation.papyrus;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.transaction.TransactionalEditingDomain;
import org.example.ontouml.validation.core.ExecutionFailure;
import org.example.ontouml.validation.core.Finding;
import org.example.ontouml.validation.core.PublicationScope;
import org.example.ontouml.validation.core.RuleSet;
import org.example.ontouml.validation.core.ValidationEngine;

/**
 * One validation of one editing domain: the model state it read, the rules that were enabled when
 * it started, and either the findings to publish or the failure that replaced them. Constraint
 * callbacks look findings up by rule ID and element; they never run the engine.
 */
final class ValidationSession {
    private final TransactionalEditingDomain domain;
    private final EObject validated;
    private final Set<String> enabledRules;
    private final Map<String, Map<EObject, List<Finding>>> findings = new HashMap<>();
    private Set<String> evaluatedRules = Set.of();
    private ExecutionFailure failure;
    private boolean stale;

    /** A fault for the next evaluation to raise inside the engine call: set only by the acceptance tests. */
    static volatile String injectedFault;

    private ValidationSession(TransactionalEditingDomain domain, EObject validated, Set<String> enabledRules) {
        this.domain = domain;
        this.validated = validated;
        this.enabledRules = enabledRules;
    }

    /**
     * Evaluates the rules on the editor's model as it stands: the caller runs inside the editor's
     * read transaction, on the diagnosis thread. Never throws: a failure is kept for its diagnostic.
     */
    static ValidationSession evaluate(TransactionalEditingDomain domain, EObject validated) {
        RuleSet rules = null;
        Set<String> enabled = Set.of();
        ExecutionFailure failure = null;
        try {
            rules = PapyrusRules.rules();
            enabled = PapyrusRules.enabledRules(rules);
        } catch (ExecutionFailure exception) {
            failure = exception;
        }
        var session = new ValidationSession(domain, validated, enabled);
        if (failure != null) {
            session.fail(failure);
            return session;
        }
        try {
            Resource resource = EcoreUtil.getRootContainer(validated).eResource();
            String fault = injectedFault;
            if (fault != null) {
                injectedFault = null;
                throw new IllegalStateException(fault);
            }
            var evaluation = ValidationEngine.evaluate(resource, rules, enabled::contains,
                    ValidationEngine.Progress.NONE);
            session.evaluatedRules = evaluation.evaluatedRules();
            for (Finding finding : PublicationScope.select(evaluation.findings(), validated)) {
                session.findings.computeIfAbsent(finding.ruleId(), id -> new IdentityHashMap<>())
                        .computeIfAbsent(finding.target(), target -> new ArrayList<>()).add(finding);
            }
        } catch (ExecutionFailure exception) {
            session.fail(exception);
        } catch (ValidationEngine.Cancelled cancelled) {
            // Not signalled in Papyrus 7.1.0: Papyrus itself discards a cancelled diagnosis.
            session.findings.clear();
        } catch (RuntimeException | LinkageError exception) {
            session.fail(new ExecutionFailure(ExecutionFailure.Kind.ENGINE,
                    "The OntoUML rule engine failed: " + exception, null, exception));
        }
        return session;
    }

    private void fail(ExecutionFailure exception) {
        failure = exception;
        findings.clear();
        PapyrusRules.logError("OntoUML validation of " + EcoreUtil.getURI(validated) + " could not run: "
                + exception.getMessage(), exception);
    }

    TransactionalEditingDomain domain() {
        return domain;
    }

    EObject validated() {
        return validated;
    }

    Set<String> enabledRules() {
        return enabledRules;
    }

    /** The rules the engine actually evaluated. */
    Set<String> evaluatedRules() {
        return evaluatedRules;
    }

    ExecutionFailure failure() {
        return failure;
    }

    /** The findings of one rule on one element; empty after a failure. */
    List<Finding> findings(String ruleId, EObject target) {
        var byTarget = findings.get(ruleId);
        if (byTarget == null) {
            return List.of();
        }
        return byTarget.getOrDefault(target, List.of());
    }

    int findingCount() {
        return findings.values().stream().mapToInt(byTarget -> byTarget.values().stream().mapToInt(List::size).sum())
                .sum();
    }

    /** Whether this session answers for the element: it lies in the validated tree. */
    boolean covers(EObject element) {
        return element == validated || EcoreUtil.isAncestor(validated, element);
    }

    synchronized void markStale() {
        stale = true;
    }

    synchronized boolean isStale() {
        return stale;
    }
}
