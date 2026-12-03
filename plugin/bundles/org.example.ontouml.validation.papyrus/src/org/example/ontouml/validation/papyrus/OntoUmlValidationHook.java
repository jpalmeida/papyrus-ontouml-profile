package org.example.ontouml.validation.papyrus;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.papyrus.infra.services.validation.IValidationHook;

/**
 * Starts a session before Papyrus diagnoses the validated element (on the diagnosis thread, inside
 * the editor's transaction) and releases it once Papyrus has created the markers. Papyrus creates a
 * new hook object for every call, so the sessions live in {@link Sessions}. Returns at once for a
 * model without an OntoUML profile.
 */
public class OntoUmlValidationHook implements IValidationHook {
    @Override
    public void beforeValidation(EObject element) {
        try {
            Sessions.start(element);
        } catch (RuntimeException | LinkageError exception) {
            PapyrusRules.logError("Cannot start the OntoUML validation session", exception);
        }
    }

    @Override
    public void afterValidation(EObject element) {
        try {
            Sessions.releaseFor(element);
        } catch (RuntimeException | LinkageError exception) {
            PapyrusRules.logError("Cannot release the OntoUML validation session", exception);
        }
    }
}
