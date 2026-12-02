package org.example.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.epsilon.emc.emf.InMemoryEmfModel;
import org.eclipse.epsilon.evl.EvlModule;
import org.eclipse.ocl.ecore.OCL;
import org.eclipse.uml2.uml.NamedElement;
import org.eclipse.uml2.uml.Package;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.UMLPackage;

final class Validation {
    static List<String> run(Resource resource, Path rules) throws Exception {
        Package model = resource.getContents().stream()
                .filter(Package.class::isInstance).map(Package.class::cast)
                .filter(pkg -> !(pkg instanceof Profile))
                .findFirst().orElseThrow(() -> new IOException("Expected a root UML model or package"));
        Profile profile = model.getAppliedProfile("Research");
        if (profile == null || profile.getDefinition() == null) {
            throw new IOException("The root package must apply the defined Research profile");
        }
        var findings = new ArrayList<String>();
        checkOcl(resource, profile, rules.resolve("subject-priority.ocl"), findings);
        checkEvl(resource, profile, rules.resolve("research.evl"), findings);
        return findings;
    }

    private static void checkOcl(Resource resource, Profile profile, Path rule,
            List<String> findings) throws Exception {
        EClass subject = (EClass) profile.getDefinition().getEClassifier("Subject");
        OCL ocl = OCL.newInstance();
        try {
            OCL.Helper helper = ocl.createOCLHelper();
            helper.setContext(subject);
            var query = ocl.createQuery(helper.createInvariant(Files.readString(rule).trim()));
            for (var contents = resource.getAllContents(); contents.hasNext();) {
                EObject candidate = contents.next();
                if (subject.isInstance(candidate) && !query.check(candidate)) {
                    findings.add("OCL PositivePriority [" + label(candidate)
                            + "] A subject's priority must be greater than zero");
                }
            }
        } finally {
            ocl.dispose();
        }
    }

    private static void checkEvl(Resource resource, Profile profile, Path rule,
            List<String> findings) throws Exception {
        var module = new EvlModule();
        if (!module.parse(rule.toFile()) || !module.getParseProblems().isEmpty()) {
            throw new IOException("Invalid EVL in " + rule + ": " + module.getParseProblems());
        }
        var model = new InMemoryEmfModel("Research", resource,
                profile.getDefinition(), UMLPackage.eINSTANCE);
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

    private static String label(EObject application) {
        for (var reference : application.eClass().getEAllReferences()) {
            if (reference.getName().startsWith("base_")
                    && application.eGet(reference) instanceof NamedElement element
                    && element.getQualifiedName() != null) {
                return element.getQualifiedName();
            }
        }
        return application.eResource().getURIFragment(application);
    }
}
