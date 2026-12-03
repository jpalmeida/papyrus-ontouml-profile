package org.example.ontouml.validation.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EPackage;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.Package;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.Stereotype;
import org.eclipse.uml2.uml.util.UMLUtil;

/**
 * The model resources the rules read: the root model's resource and the transitive closure of the
 * resources it references that apply the same OntoUML profile definition or hold its stereotype
 * applications, including resources that hold part of a model by cross-resource containment (the
 * sub-models of Papyrus's "Control"). Profile definitions, Ecore definitions, UML metamodels, libraries without OntoUML
 * applications, and unrelated resources merely loaded in the same resource set stay outside.
 */
public final class EvaluationScope {
    private EvaluationScope() {
    }

    /**
     * Follows references from the input resource. Proxy resolution may load referenced resources
     * into the resource set, as navigating the model would; nothing is unloaded or changed.
     */
    public static List<Resource> compute(Resource input, Profile profile) throws ExecutionFailure {
        var models = new LinkedHashSet<Resource>();
        var pending = new ArrayList<Resource>();
        models.add(input);
        pending.add(input);
        for (int index = 0; index < pending.size(); index++) {
            Resource resource = pending.get(index);
            requireResolved(resource);
            for (var contents = EcoreUtil.getAllProperContents(resource, false); contents.hasNext();) {
                EObject object = (EObject) contents.next();
                requireSameProfile(object, profile);
                for (EObject child : object.eContents()) {
                    // A controlled sub-model: part of the model, stored in a resource of its own.
                    Resource target = child.eResource();
                    if (target != null && target != resource && models.add(target)) {
                        pending.add(target);
                    }
                }
                for (EObject reference : object.eCrossReferences()) {
                    Resource target = reference.eResource();
                    if (target == null || models.contains(target)) {
                        continue;
                    }
                    if (isModelResource(target, profile)) {
                        models.add(target);
                        pending.add(target);
                    } else {
                        requireNoOtherCopy(target, profile);
                    }
                }
            }
            for (EObject root : resource.getContents()) {
                requireSameProfile(root, profile);
            }
        }
        return List.copyOf(models);
    }

    private static void requireResolved(Resource resource) throws ExecutionFailure {
        if (!resource.getErrors().isEmpty()) {
            throw new ExecutionFailure(ExecutionFailure.Kind.UNRESOLVED_RESOURCE,
                    "Cannot load model " + resource.getURI() + ": " + resource.getErrors(),
                    String.valueOf(resource.getURI()));
        }
        var unresolved = EcoreUtil.UnresolvedProxyCrossReferencer.find(resource);
        if (!unresolved.isEmpty()) {
            var uris = unresolved.keySet().stream().map(EcoreUtil::getURI).toList();
            throw new ExecutionFailure(ExecutionFailure.Kind.UNRESOLVED_RESOURCE,
                    "Cannot resolve references of model " + resource.getURI() + " to " + uris,
                    String.valueOf(uris.get(0).trimFragment()));
        }
    }

    /** A stereotype application from a different physical copy of the OntoUML profile. */
    private static void requireSameProfile(EObject object, Profile profile) throws ExecutionFailure {
        if (object.eContainer() != null || !OntoUmlProfiles.isOntoUmlApplication(object)) {
            return;
        }
        Stereotype stereotype = UMLUtil.getStereotype(object);
        if (stereotype.getProfile() != profile) {
            throw copies(object.eResource(), stereotype.getProfile(), profile);
        }
    }

    private static void requireNoOtherCopy(Resource resource, Profile profile) throws ExecutionFailure {
        for (EObject root : resource.getContents()) {
            if (root instanceof Package pkg && !(pkg instanceof Profile)) {
                Profile applied = OntoUmlProfiles.appliedProfile(pkg);
                if (applied != null && applied != profile) {
                    throw copies(resource, applied, profile);
                }
            }
            requireSameProfile(root, profile);
        }
    }

    private static ExecutionFailure copies(Resource resource, Profile other, Profile profile) {
        String first = profile.eResource() == null ? "?" : String.valueOf(profile.eResource().getURI());
        String second = other.eResource() == null ? "?" : String.valueOf(other.eResource().getURI());
        return new ExecutionFailure(ExecutionFailure.Kind.MULTIPLE_PROFILE_COPIES,
                "Model " + resource.getURI() + " uses the " + OntoUmlProfiles.NAME + " profile copy " + second
                        + ", while the validated model uses " + first
                        + ". Two physical copies of the profile are not supported: make every model use the same copy.",
                String.valueOf(resource.getURI()));
    }

    static boolean isModelResource(Resource resource, Profile profile) {
        // A defined profile contains both UML and Ecore roots; neither belongs in the model extent.
        if (resource.getContents().stream().anyMatch(root -> root instanceof Profile
                || root instanceof EPackage || root instanceof Model model && model.isMetamodel())) {
            return false;
        }
        return resource.getContents().stream().anyMatch(root ->
                root instanceof Package pkg && pkg.getAllAppliedProfiles().contains(profile)
                || UMLUtil.getStereotype(root) != null
                    && UMLUtil.getStereotype(root).getProfile() == profile);
    }
}
