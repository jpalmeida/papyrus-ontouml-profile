package org.example.ontouml.validation.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.eclipse.emf.ecore.EAttribute;
import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EEnum;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EPackage;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.uml2.uml.Classifier;
import org.eclipse.uml2.uml.Package;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.Stereotype;
import org.eclipse.uml2.uml.util.UMLUtil;

/**
 * Identity and compatibility of the OntoUML profile, shared by validation and coloring. A profile
 * named OntoUML is supported only when it is defined, declares {@code restrictedTo} as
 * {@code [0..*]}, carries the default and inheritance annotations that the resolver reads, and has a
 * supported URI.
 */
public final class OntoUmlProfiles {
    public static final String NAME = "OntoUML";

    /**
     * Source of the annotation that records a stereotype's defaults for multi-valued tags, which
     * Ecore cannot hold as default values. Each detail maps a tag name to its default values,
     * separated by "|".
     */
    public static final String TAG_DEFAULTS = "org.example.profile/tag-defaults";

    /**
     * Source of the annotation that lets an empty multi-valued tag take its values from an ancestor
     * class: each detail maps a tag name to a stereotype, and the tag is copied from the single
     * ancestor decorated with that stereotype (or a sub-stereotype of it), if there is exactly one.
     */
    public static final String TAG_INHERITANCE = "org.example.profile/tag-inheritance";

    public static final String RESTRICTED_TO = "restrictedTo";
    public static final String CLASS_STEREOTYPE = "OntoUMLClass";
    public static final String ULTIMATE_SORTAL = "UltimateSortal";
    public static final String SORTAL = "Sortal";

    private OntoUmlProfiles() {
    }

    /** The first root package of a resource that is not a profile, or null. */
    public static Package rootPackage(Resource resource) {
        if (resource == null) {
            return null;
        }
        for (EObject root : resource.getContents()) {
            if (root instanceof Package pkg && !(pkg instanceof Profile)) {
                return pkg;
            }
        }
        return null;
    }

    /**
     * The profile named OntoUML applied to the package or to a package that contains it, or null.
     * The result is not checked for compatibility.
     */
    public static Profile appliedProfile(Package pkg) {
        if (pkg == null) {
            return null;
        }
        for (Package nesting = pkg; nesting != null; nesting = nesting.getNestingPackage()) {
            for (Profile profile : nesting.getAppliedProfiles()) {
                if (NAME.equals(profile.getName())) {
                    return profile;
                }
            }
        }
        return null;
    }

    /** Whether the stereotype application belongs to a profile named OntoUML, any copy. */
    public static boolean isOntoUmlApplication(EObject application) {
        Stereotype stereotype = UMLUtil.getStereotype(application);
        return stereotype != null && stereotype.getProfile() != null
                && NAME.equals(stereotype.getProfile().getName());
    }

    /**
     * Throws when the profile cannot be used by the resolver and the rules. Explains any profile
     * update the model needs; never changes the profile.
     */
    public static void requireCompatible(Profile profile, Collection<String> supportedUris)
            throws ExecutionFailure {
        String where = profile.eResource() == null ? NAME : String.valueOf(profile.eResource().getURI());
        if (!NAME.equals(profile.getName())) {
            throw new ExecutionFailure(ExecutionFailure.Kind.INCOMPATIBLE_PROFILE,
                    "The applied profile is named " + profile.getName() + ", not " + NAME, where);
        }
        if (profile.getURI() == null || !supportedUris.contains(profile.getURI())) {
            throw new ExecutionFailure(ExecutionFailure.Kind.INCOMPATIBLE_PROFILE,
                    "The " + NAME + " profile in " + where + " has URI " + profile.getURI()
                            + "; this rule set supports " + String.join(", ", supportedUris)
                            + ". Replace the model's copy of the profile with a supported version.",
                    where);
        }
        EPackage definition = profile.getDefinition();
        if (definition == null) {
            throw new ExecutionFailure(ExecutionFailure.Kind.INCOMPATIBLE_PROFILE,
                    "The " + NAME + " profile in " + where + " is not defined (it has no Ecore definition)."
                            + " Define it in Papyrus, or replace it with the distributed profile.",
                    where);
        }
        if (!(definition.getEClassifier(CLASS_STEREOTYPE) instanceof EClass classStereotype)
                || !(classStereotype.getEStructuralFeature(RESTRICTED_TO) instanceof EAttribute restrictedTo)
                || !(restrictedTo.getEType() instanceof EEnum) || !restrictedTo.isMany()) {
            throw new ExecutionFailure(ExecutionFailure.Kind.INCOMPATIBLE_PROFILE,
                    "The " + NAME + " profile in " + where + " has no multi-valued enumeration tag "
                            + CLASS_STEREOTYPE + "::" + RESTRICTED_TO + ".",
                    where);
        }
        if (restrictedTo.getLowerBound() != 0) {
            throw new ExecutionFailure(ExecutionFailure.Kind.INCOMPATIBLE_PROFILE,
                    "The " + NAME + " profile in " + where + " declares " + RESTRICTED_TO + " ["
                            + restrictedTo.getLowerBound() + "..*]; this rule set needs [0..*], so that"
                            + " an empty value can take its default or inherited natures."
                            + " Replace the model's copy of the profile with the distributed one.",
                    where);
        }
        Stereotype ultimateSortal = profile.getOwnedStereotype(ULTIMATE_SORTAL);
        Stereotype sortal = profile.getOwnedStereotype(SORTAL);
        if (ultimateSortal == null || sortal == null) {
            throw new ExecutionFailure(ExecutionFailure.Kind.INCOMPATIBLE_PROFILE,
                    "The " + NAME + " profile in " + where + " lacks the stereotypes " + SORTAL + " and "
                            + ULTIMATE_SORTAL + ".",
                    where);
        }
        var missingDefaults = new ArrayList<String>();
        for (Stereotype stereotype : profile.getOwnedStereotypes()) {
            if (!stereotype.isAbstract() && conformsTo(stereotype, ultimateSortal)
                    && annotationDetail(stereotype, TAG_DEFAULTS, RESTRICTED_TO) == null) {
                missingDefaults.add(stereotype.getName());
            }
        }
        if (!missingDefaults.isEmpty() || annotationDetail(sortal, TAG_INHERITANCE, RESTRICTED_TO) == null) {
            throw new ExecutionFailure(ExecutionFailure.Kind.INCOMPATIBLE_PROFILE,
                    "The " + NAME + " profile in " + where + " does not record the default and inherited"
                            + " natures (annotations " + TAG_DEFAULTS + " and " + TAG_INHERITANCE + ")"
                            + (missingDefaults.isEmpty() ? "" : "; no default for " + missingDefaults)
                            + ". Replace the model's copy of the profile with the distributed one.",
                    where);
        }
    }

    /** A stereotype followed by all its ancestors; empty for null. */
    public static List<Classifier> lineage(Stereotype stereotype) {
        var lineage = new ArrayList<Classifier>();
        if (stereotype != null) {
            lineage.add(stereotype);
            lineage.addAll(stereotype.allParents());
        }
        return lineage;
    }

    /** Whether the stereotype is the given one or inherits from it, transitively. */
    public static boolean conformsTo(Stereotype stereotype, Stereotype ancestor) {
        return stereotype != null && ancestor != null
                && (stereotype == ancestor || stereotype.allParents().contains(ancestor));
    }

    /** The value recorded for a tag in a stereotype's own annotation, or null. */
    public static String annotationDetail(Stereotype stereotype, String source, String tag) {
        var annotation = stereotype.getEAnnotation(source);
        return annotation == null ? null : annotation.getDetails().get(tag);
    }

    /** The nearest value recorded for a tag in the stereotype's lineage, or null. */
    public static String inheritedAnnotationDetail(Stereotype stereotype, String source, String tag) {
        for (Classifier candidate : lineage(stereotype)) {
            var annotation = candidate.getEAnnotation(source);
            if (annotation != null && annotation.getDetails().containsKey(tag)) {
                return annotation.getDetails().get(tag);
            }
        }
        return null;
    }
}
