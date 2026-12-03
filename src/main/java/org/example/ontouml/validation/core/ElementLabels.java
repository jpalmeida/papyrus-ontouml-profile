package org.example.ontouml.validation.core;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.uml2.uml.Association;
import org.eclipse.uml2.uml.Generalization;
import org.eclipse.uml2.uml.NamedElement;
import org.eclipse.uml2.uml.util.UMLUtil;

/**
 * Readable names for the elements of findings. A label explains; it never identifies: two unnamed
 * associations, or two classes with the same name, can share one.
 */
public final class ElementLabels {
    private ElementLabels() {
    }

    /** The element itself, or the element a stereotype decorates. */
    public static String label(EObject object) {
        if (object instanceof Generalization generalization
                && generalization.getSpecific() != null && generalization.getGeneral() != null) {
            return generalization.getSpecific().getQualifiedName()
                    + " -> " + generalization.getGeneral().getQualifiedName();
        }
        if (object instanceof NamedElement element) {
            if (element.getQualifiedName() != null) {
                return element.getQualifiedName();
            }
            // Unnamed, as associations often are: name it by its owner and what it connects.
            String owner = element.getNamespace() != null && element.getNamespace().getQualifiedName() != null
                    ? element.getNamespace().getQualifiedName() + "::" : "";
            String kind = element.eClass().getName();
            if (element instanceof Association association && !association.getMemberEnds().isEmpty()) {
                // One name per end, so an association from a class to itself shows both ends.
                return owner + "(" + kind + " " + String.join(" - ", association.getMemberEnds().stream()
                        .map(end -> end.getType() == null || end.getType().getName() == null ? "?"
                                : end.getType().getName()).toList()) + ")";
            }
            return owner + "(unnamed " + kind + ")";
        }
        if (UMLUtil.getBaseElement(object) != null) {
            return label(UMLUtil.getBaseElement(object));
        }
        return object.eResource() == null ? String.valueOf(object) : object.eResource().getURIFragment(object);
    }

    /**
     * The participants that a tool showing only the target's own name would leave out: both
     * classifiers of a generalization, the ends of an unnamed association. Null when the target's
     * name says enough.
     */
    public static String participants(EObject target) {
        if (target instanceof Generalization || target instanceof NamedElement element
                && (element.getName() == null || element.getName().isBlank())) {
            return label(target);
        }
        return null;
    }
}
