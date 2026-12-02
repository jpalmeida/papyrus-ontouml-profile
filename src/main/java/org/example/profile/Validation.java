package org.example.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.eclipse.emf.common.util.Diagnostic;
import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EDataType;
import org.eclipse.emf.ecore.EEnum;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EPackage;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.emf.ecore.EValidator;
import org.eclipse.emf.ecore.impl.EPackageRegistryImpl;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.util.Diagnostician;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.epsilon.emc.emf.InMemoryEmfModel;
import org.eclipse.epsilon.evl.EvlModule;
import org.eclipse.ocl.OCLInput;
import org.eclipse.ocl.ecore.Constraint;
import org.eclipse.ocl.ecore.EcoreEnvironmentFactory;
import org.eclipse.ocl.ecore.OCL;
import org.eclipse.uml2.uml.Association;
import org.eclipse.uml2.uml.Classifier;
import org.eclipse.uml2.uml.Generalization;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.NamedElement;
import org.eclipse.uml2.uml.Package;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.Stereotype;
import org.eclipse.uml2.uml.UMLPackage;
import org.eclipse.uml2.uml.util.UMLUtil;

final class Validation {
    static final String PROFILE = "OntoUML";

    /** "-- message <invariant>: <text>" lines of a Complete OCL document. */
    private static final Pattern MESSAGE = Pattern.compile("(?m)^\\s*--\\s*message\\s+(\\w+)\\s*:\\s*(.+?)\\s*$");

    static List<String> run(Resource resource, Path rules) throws Exception {
        Package model = resource.getContents().stream()
                .filter(Package.class::isInstance).map(Package.class::cast)
                .filter(pkg -> !(pkg instanceof Profile))
                .findFirst().orElseThrow(() -> new IOException("Expected a root UML model or package"));
        Profile profile = model.getAppliedProfile(PROFILE);
        if (profile == null || profile.getDefinition() == null) {
            throw new IOException("The root package must apply the defined " + PROFILE + " profile");
        }
        List<Resource> models = referencedModels(resource, profile);
        models.forEach(Validation::applyTagDefaults);
        models.forEach(Validation::applyTagInheritance);
        String base = PROFILE.toLowerCase();
        var findings = new ArrayList<String>();
        checkUml(models, findings);
        for (Resource modelResource : models) {
            checkOcl(modelResource, profile, rules.resolve(base + ".ocl"), findings);
        }
        checkEvl(models, profile, rules.resolve(base + ".evl"), findings);
        return findings;
    }

    /** Follow model references without pulling profile definitions or UML libraries into rules. */
    private static List<Resource> referencedModels(Resource input, Profile profile) throws IOException {
        var models = new LinkedHashSet<Resource>();
        var pending = new ArrayList<Resource>();
        models.add(input);
        pending.add(input);
        for (int index = 0; index < pending.size(); index++) {
            Resource resource = pending.get(index);
            var unresolved = EcoreUtil.UnresolvedProxyCrossReferencer.find(resource);
            if (!resource.getErrors().isEmpty()
                    || !unresolved.isEmpty()) {
                throw new IOException("Cannot resolve model " + resource.getURI()
                        + ": " + resource.getErrors() + "; unresolved references: "
                        + unresolved.keySet().stream().map(EcoreUtil::getURI).toList());
            }
            for (var contents = resource.getAllContents(); contents.hasNext();) {
                for (EObject reference : contents.next().eCrossReferences()) {
                    Resource target = reference.eResource();
                    if (target != null && !models.contains(target) && isModelResource(target, profile)) {
                        models.add(target);
                        pending.add(target);
                    }
                }
            }
        }
        return List.copyOf(models);
    }

    private static boolean isModelResource(Resource resource, Profile profile) {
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

    /**
     * Fills each empty multi-valued tag that has a default, recorded on its stereotype or on the
     * nearest ancestor stereotype that records one, so every rule sees the same values. This changes
     * only the loaded model: the validator never saves it.
     */
    private static void applyTagDefaults(Resource resource) {
        for (EObject application : resource.getContents()) {
            Stereotype stereotype = UMLUtil.getStereotype(application);
            if (stereotype == null) {
                continue;
            }
            for (Classifier candidate : lineage(stereotype)) {
                var annotation = candidate.getEAnnotation(ProfileBuilder.TAG_DEFAULTS);
                if (annotation == null) {
                    continue;
                }
                for (var detail : annotation.getDetails()) {
                    var feature = application.eClass().getEStructuralFeature(detail.getKey());
                    if (feature == null || !feature.isMany()
                            || !(feature.getEType() instanceof EEnum literals)) {
                        continue;
                    }
                    @SuppressWarnings("unchecked")
                    var values = (List<Object>) application.eGet(feature);
                    if (values.isEmpty()) {
                        for (String literal : detail.getValue().split("\\|")) {
                            values.add(literals.getEEnumLiteral(literal).getInstance());
                        }
                    }
                }
            }
        }
    }

    /**
     * Fills each empty multi-valued tag that is declared to be inherited by copying it from the
     * single ancestor class decorated with the named stereotype. Runs after the defaults, so the
     * ancestor's own defaults are already in place. A tag stays empty when there is no such
     * ancestor, or more than one; the rules then report it.
     */
    private static void applyTagInheritance(Resource resource) {
        for (EObject application : resource.getContents()) {
            Stereotype stereotype = UMLUtil.getStereotype(application);
            if (stereotype == null || !(UMLUtil.getBaseElement(application) instanceof Classifier base)) {
                continue;
            }
            for (Classifier candidate : lineage(stereotype)) {
                var annotation = candidate.getEAnnotation(ProfileBuilder.TAG_INHERITANCE);
                if (annotation == null) {
                    continue;
                }
                for (var detail : annotation.getDetails()) {
                    var feature = application.eClass().getEStructuralFeature(detail.getKey());
                    if (feature == null || !feature.isMany()) {
                        continue;
                    }
                    @SuppressWarnings("unchecked")
                    var values = (List<Object>) application.eGet(feature);
                    Stereotype source = stereotype.getProfile().getOwnedStereotype(detail.getValue());
                    var donors = base.allParents().stream()
                            .flatMap(parent -> parent.getStereotypeApplications().stream())
                            .filter(donor -> lineage(UMLUtil.getStereotype(donor)).contains(source))
                            .toList();
                    if (values.isEmpty() && donors.size() == 1) {
                        var donorFeature = donors.get(0).eClass().getEStructuralFeature(detail.getKey());
                        if (donorFeature != null) {
                            values.addAll((List<?>) donors.get(0).eGet(donorFeature));
                        }
                    }
                }
            }
        }
    }

    /** A stereotype followed by all its ancestors; empty for a non-stereotype. */
    private static List<Classifier> lineage(Stereotype stereotype) {
        var lineage = new ArrayList<Classifier>();
        if (stereotype != null) {
            lineage.add(stereotype);
            lineage.addAll(stereotype.allParents());
        }
        return lineage;
    }

    /**
     * Runs UML2's own well-formedness checks, the ones Papyrus runs under Validation → Validate
     * model, on every model element and stereotype application, and reports their errors. These
     * catch broken UML that the OntoUML rules take for granted, such as an association without
     * ends. Warnings are left to Papyrus.
     */
    private static void checkUml(List<Resource> resources, List<String> findings) {
        Map<Object, Object> context = new HashMap<>();
        context.put(EValidator.SubstitutionLabelProvider.class, new EValidator.SubstitutionLabelProvider() {
            @Override
            public String getObjectLabel(EObject object) {
                return label(object);
            }

            @Override
            public String getFeatureLabel(EStructuralFeature feature) {
                return feature.getName();
            }

            @Override
            public String getValueLabel(EDataType type, Object value) {
                return EcoreUtil.convertToString(type, value);
            }
        });
        for (Resource resource : resources) {
            for (EObject root : resource.getContents()) {
                collectErrors(Diagnostician.INSTANCE.validate(root, context), findings);
            }
        }
    }

    private static void collectErrors(Diagnostic diagnostic, List<String> findings) {
        if (diagnostic.getChildren().isEmpty()) {
            if (diagnostic.getSeverity() == Diagnostic.ERROR) {
                Object subject = diagnostic.getData().isEmpty() ? null : diagnostic.getData().get(0);
                String where = subject instanceof EObject element ? label(element) : "model";
                findings.add("UML wellFormedness [" + where + "] " + diagnostic.getMessage());
            }
            return;
        }
        diagnostic.getChildren().forEach(child -> collectErrors(child, findings));
    }

    /** Evaluates every invariant of a Complete OCL document against the stereotype applications. */
    private static void checkOcl(Resource resource, Profile profile, Path rule,
            List<String> findings) throws Exception {
        String document = Files.readString(rule);
        Map<String, String> messages = new HashMap<>();
        MESSAGE.matcher(document).results().forEach(match -> messages.put(match.group(1), match.group(2)));

        EPackage definition = profile.getDefinition();
        var registry = new EPackageRegistryImpl();
        registry.put(definition.getNsURI(), definition);
        OCL ocl = OCL.newInstance(new EcoreEnvironmentFactory(registry));
        try {
            List<Constraint> invariants = ocl.parse(new OCLInput(document));
            for (Constraint invariant : invariants) {
                var context = (EClass) invariant.getConstrainedElements().get(0);
                var query = ocl.createQuery(invariant);
                String message = messages.getOrDefault(invariant.getName(), "violated");
                for (var contents = resource.getAllContents(); contents.hasNext();) {
                    EObject candidate = contents.next();
                    if (context.isInstance(candidate) && !query.check(candidate)) {
                        findings.add("OCL " + invariant.getName() + " [" + label(candidate) + "] " + message);
                    }
                }
            }
        } finally {
            ocl.dispose();
        }
    }

    private static void checkEvl(List<Resource> resources, Profile profile, Path rule,
            List<String> findings) throws Exception {
        var module = new EvlModule();
        if (!module.parse(rule.toFile()) || !module.getParseProblems().isEmpty()) {
            throw new IOException("Invalid EVL in " + rule + ": " + module.getParseProblems());
        }
        var model = new InMemoryEmfModel(PROFILE, resources.get(0),
                profile.getDefinition(), UMLPackage.eINSTANCE) {
            @Override
            protected List<Resource> getResources() {
                return resources;
            }

            @Override
            public boolean owns(Object object) {
                return object instanceof EObject element && resources.contains(element.eResource());
            }
        };
        // Keep enumeration and property access on the same explicitly selected model resources.
        model.setExpand(false);
        model.setStoredOnDisposal(false);
        model.load();
        var repository = module.getContext().getModelRepository();
        repository.addModel(model);
        try {
            for (var violation : module.execute()) {
                findings.add("EVL " + violation.getConstraint().getName()
                        + " [" + label((EObject) violation.getInstance()) + "] "
                        + violation.getMessage());
            }
        } finally {
            repository.dispose();
        }
    }

    /** A readable name for a finding: the element itself, or the element a stereotype decorates. */
    private static String label(EObject object) {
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
}
