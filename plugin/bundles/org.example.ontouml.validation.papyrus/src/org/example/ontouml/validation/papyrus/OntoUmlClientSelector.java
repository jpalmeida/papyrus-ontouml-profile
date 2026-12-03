package org.example.ontouml.validation.papyrus;

import org.eclipse.emf.validation.model.IClientSelector;

/**
 * The client context of the OntoUML constraints: UML elements of models that apply a profile named
 * OntoUML. Elements of ordinary UML models are never selected, so their validation is unchanged.
 */
public class OntoUmlClientSelector implements IClientSelector {
    @Override
    public boolean selects(Object object) {
        try {
            return PapyrusRules.isOntoUmlModel(object);
        } catch (RuntimeException exception) {
            return false;
        }
    }
}
