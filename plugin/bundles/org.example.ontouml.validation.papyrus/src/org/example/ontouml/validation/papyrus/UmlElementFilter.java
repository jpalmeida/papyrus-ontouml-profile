package org.example.ontouml.validation.papyrus;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.papyrus.infra.services.validation.IValidationFilter;
import org.eclipse.uml2.uml.Element;

/** Lets the OntoUML hook run for validations of UML elements only. */
public class UmlElementFilter implements IValidationFilter {
    @Override
    public boolean isApplicable(EObject element) {
        return element instanceof Element;
    }
}
