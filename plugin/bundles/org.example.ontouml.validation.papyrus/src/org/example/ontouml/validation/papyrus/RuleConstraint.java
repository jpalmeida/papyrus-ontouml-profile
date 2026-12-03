package org.example.ontouml.validation.papyrus;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import org.eclipse.core.runtime.IStatus;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.validation.AbstractModelConstraint;
import org.eclipse.emf.validation.IValidationContext;
import org.eclipse.emf.validation.model.ConstraintStatus;
import org.example.ontouml.validation.core.ElementLabels;
import org.example.ontouml.validation.core.Finding;

/**
 * The Java constraint behind every OntoUML rule descriptor. It publishes the session's findings for
 * its rule on the element being visited; it never evaluates a rule itself, and never lets an
 * exception escape (the framework would disable the constraint).
 */
public class RuleConstraint extends AbstractModelConstraint {
    @Override
    public IStatus validate(IValidationContext context) {
        try {
            EObject target = context.getTarget();
            String ruleId = PapyrusRules.ruleId(context.getCurrentConstraintId());
            ValidationSession session = Sessions.forElement(target);
            if (session == null || session.failure() != null || !session.enabledRules().contains(ruleId)) {
                return context.createSuccessStatus();
            }
            var messages = new LinkedHashSet<String>();
            for (Finding finding : session.findings(ruleId, target)) {
                messages.add(message(finding));
            }
            if (messages.isEmpty()) {
                return context.createSuccessStatus();
            }
            if (messages.size() == 1) {
                return context.createFailureStatus(messages.iterator().next());
            }
            List<IStatus> statuses = new ArrayList<>();
            for (String message : messages) {
                statuses.add(context.createFailureStatus(message));
            }
            return ConstraintStatus.createMultiStatus(context, statuses);
        } catch (RuntimeException | LinkageError exception) {
            PapyrusRules.logError("The OntoUML constraint " + context.getCurrentConstraintId() + " failed", exception);
            return context.createSuccessStatus();
        }
    }

    /** "ruleId: message", naming the participants that the element's own label would not show. */
    static String message(Finding finding) {
        String participants = ElementLabels.participants(finding.target());
        return finding.ruleId() + ": " + finding.message() + (participants == null ? "" : " [" + participants + "]");
    }
}
