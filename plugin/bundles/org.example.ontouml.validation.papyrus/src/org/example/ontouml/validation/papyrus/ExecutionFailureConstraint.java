package org.example.ontouml.validation.papyrus;

import org.eclipse.core.runtime.IStatus;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.validation.AbstractModelConstraint;
import org.eclipse.emf.validation.IValidationContext;
import org.example.ontouml.validation.core.ExecutionFailure;

/**
 * Reports a validation that could not run as exactly one diagnostic on the validated element, in
 * place of every rule finding. Its descriptor is in a mandatory category, so it cannot be disabled.
 * The details, including the stack trace, are in the error log.
 */
public class ExecutionFailureConstraint extends AbstractModelConstraint {
    @Override
    public IStatus validate(IValidationContext context) {
        try {
            EObject target = context.getTarget();
            ValidationSession session = Sessions.forElement(target);
            if (session == null || session.failure() == null || session.validated() != target) {
                return context.createSuccessStatus();
            }
            return context.createFailureStatus(message(session.failure()));
        } catch (RuntimeException | LinkageError exception) {
            PapyrusRules.logError("The OntoUML execution-failure constraint failed", exception);
            return context.createSuccessStatus();
        }
    }

    static String message(ExecutionFailure failure) {
        String where = failure.resource() == null || failure.getMessage().contains(failure.resource()) ? ""
                : " (" + failure.resource() + ")";
        return PapyrusRules.EXECUTION_FAILURE + ": OntoUML validation could not run, so no OntoUML rule was checked: "
                + failure.getMessage() + where + " See the error log for details.";
    }
}
