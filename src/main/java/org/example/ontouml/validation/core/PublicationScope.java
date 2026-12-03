package org.example.ontouml.validation.core;

import java.util.List;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.uml2.uml.util.UMLUtil;

/**
 * Which findings a host publishes: those whose target lies in the semantic containment tree of the
 * element the modeler validated (the root model, or the selected subtree). A stereotype application
 * belongs to the tree when its base element does. Containment is followed across controlled
 * sub-model files. Referenced models are read but their own findings are not published.
 */
public final class PublicationScope {
    private PublicationScope() {
    }

    public static boolean contains(EObject validated, EObject target) {
        EObject element = ValidationEngine.target(target);
        return element != null && EcoreUtil.isAncestor(validated, element);
    }

    public static List<Finding> select(List<Finding> findings, EObject validated) {
        return findings.stream().filter(finding -> contains(validated, finding.target())).toList();
    }

    /** The UML element a diagnostic should point to: the base element of a stereotype application. */
    public static EObject semanticElement(EObject object) {
        EObject base = UMLUtil.getBaseElement(object);
        return base != null ? base : object;
    }
}
