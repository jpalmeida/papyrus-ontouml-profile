package org.example.ontouml.validation.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.eclipse.emf.ecore.EEnum;
import org.eclipse.emf.ecore.EEnumLiteral;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.uml2.uml.Classifier;
import org.eclipse.uml2.uml.Element;
import org.eclipse.uml2.uml.Stereotype;
import org.eclipse.uml2.uml.util.UMLUtil;

/**
 * The only definition of effective tag values, above all {@code restrictedTo}: a stored value when
 * there is one; otherwise the default recorded on the nearest stereotype of the application's
 * lineage; otherwise the value of the unique ancestor class decorated with the stereotype that the
 * lineage's inheritance annotation names. Validation, the CLI and coloring call it; nothing writes
 * its results into a model.
 *
 * <p>A resolver reads the model as it stands, including unsaved edits in the resource set it is
 * given, and caches what it computes. Create one per validation, or discard it when the model
 * changes. It is not thread-safe.
 */
public final class NatureResolver {
    private final Map<EObject, Map<String, List<Object>>> cache = new IdentityHashMap<>();
    private final Set<EObject> resolving = Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * The effective {@code restrictedTo} of an OntoUML class stereotype application: enumeration
     * values, as the stored tag would hold them. Empty when nothing supplies a value.
     *
     * @throws ResolutionException when an ancestor needed to resolve the value cannot be resolved
     */
    public List<Object> effectiveRestrictedTo(EObject application) {
        return effectiveValues(application, OntoUmlProfiles.RESTRICTED_TO);
    }

    /** The effective values of a multi-valued tag of a stereotype application. */
    public List<Object> effectiveValues(EObject application, String tag) {
        var byTag = cache.computeIfAbsent(application, key -> new java.util.HashMap<>());
        List<Object> cached = byTag.get(tag);
        if (cached != null) {
            return cached;
        }
        if (!resolving.add(application)) {
            // A generalization cycle led back here: contribute nothing rather than recurse.
            return List.of();
        }
        try {
            List<Object> values = compute(application, tag);
            byTag.put(tag, values);
            return values;
        } finally {
            resolving.remove(application);
        }
    }

    private List<Object> compute(EObject application, String tag) {
        EStructuralFeature feature = application.eClass().getEStructuralFeature(tag);
        if (feature == null || !feature.isMany()) {
            return List.of();
        }
        var stored = (List<?>) application.eGet(feature);
        if (!stored.isEmpty()) {
            return List.copyOf(stored);
        }
        Stereotype stereotype = UMLUtil.getStereotype(application);
        if (stereotype == null) {
            return List.of();
        }
        String defaults = OntoUmlProfiles.inheritedAnnotationDetail(stereotype, OntoUmlProfiles.TAG_DEFAULTS, tag);
        if (defaults != null && feature.getEType() instanceof EEnum literals) {
            var values = new ArrayList<Object>();
            for (String name : defaults.split("\\|")) {
                EEnumLiteral literal = literals.getEEnumLiteral(name.trim());
                if (literal == null) {
                    throw new ResolutionException("The default " + name + " of " + stereotype.getName() + "::"
                            + tag + " is not a literal of " + literals.getName(), resourceOf(stereotype));
                }
                values.add(literal.getInstance());
            }
            return List.copyOf(values);
        }
        String sourceName = OntoUmlProfiles.inheritedAnnotationDetail(stereotype, OntoUmlProfiles.TAG_INHERITANCE, tag);
        if (sourceName == null || !(UMLUtil.getBaseElement(application) instanceof Classifier base)) {
            return List.of();
        }
        Stereotype source = stereotype.getProfile().getOwnedStereotype(sourceName);
        var donors = new ArrayList<EObject>();
        for (Classifier parent : parents(base)) {
            for (EObject candidate : parent.getStereotypeApplications()) {
                if (OntoUmlProfiles.lineage(UMLUtil.getStereotype(candidate)).contains(source)) {
                    donors.add(candidate);
                }
            }
        }
        if (donors.size() != 1) {
            return List.of();
        }
        return effectiveValues(donors.get(0), tag);
    }

    /** All ancestors of a classifier; fails on an ancestor that cannot be resolved. */
    private static List<Classifier> parents(Classifier base) {
        var parents = new ArrayList<Classifier>();
        for (Classifier parent : base.allParents()) {
            if (parent.eIsProxy()) {
                throw new ResolutionException("Cannot resolve the ancestor " + EcoreUtil.getURI(parent)
                        + " of " + base.getQualifiedName(), EcoreUtil.getURI(parent).trimFragment().toString());
            }
            parents.add(parent);
        }
        return parents;
    }

    /**
     * The names of the effective natures of an element: the union over its OntoUML class
     * stereotype applications. Empty for anything else.
     */
    public Set<String> natureNames(Object element) {
        var names = new LinkedHashSet<String>();
        if (element instanceof Element uml) {
            for (EObject application : uml.getStereotypeApplications()) {
                if (isClassApplication(application)) {
                    for (Object value : effectiveRestrictedTo(application)) {
                        names.add(name(value));
                    }
                }
            }
        }
        return names;
    }

    /** Whether a stereotype application is an OntoUML class stereotype application. */
    public static boolean isClassApplication(EObject application) {
        Stereotype stereotype = UMLUtil.getStereotype(application);
        if (stereotype == null || !OntoUmlProfiles.NAME.equals(stereotype.getProfile().getName())) {
            return false;
        }
        for (Classifier ancestor : OntoUmlProfiles.lineage(stereotype)) {
            if (OntoUmlProfiles.CLASS_STEREOTYPE.equals(ancestor.getName())) {
                return true;
            }
        }
        return false;
    }

    /** The literal name of an enumeration value. */
    public static String name(Object value) {
        if (value instanceof EEnumLiteral literal) {
            return literal.getName();
        }
        if (value instanceof org.eclipse.emf.common.util.Enumerator enumerator) {
            return enumerator.getName();
        }
        return String.valueOf(value);
    }

    private static String resourceOf(EObject object) {
        return object.eResource() == null ? null : String.valueOf(object.eResource().getURI());
    }

    /** Resolution failed: not an empty set, but an error to report. */
    public static final class ResolutionException extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final String resource;

        public ResolutionException(String message, String resource) {
            super(message);
            this.resource = resource;
        }

        public String resource() {
            return resource;
        }
    }
}
