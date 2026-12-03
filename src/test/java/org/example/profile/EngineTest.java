package org.example.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import org.eclipse.emf.common.notify.Notification;
import org.eclipse.emf.ecore.EEnum;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.util.EContentAdapter;
import org.eclipse.uml2.uml.Association;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.UMLFactory;
import org.eclipse.uml2.uml.resources.util.UMLResourcesUtil;
import org.example.ontouml.validation.core.ExecutionFailure;
import org.example.ontouml.validation.core.Finding;
import org.example.ontouml.validation.core.NatureResolver;
import org.example.ontouml.validation.core.PublicationScope;
import org.example.ontouml.validation.core.Rule;
import org.example.ontouml.validation.core.RuleInventory;
import org.example.ontouml.validation.core.RuleSet;
import org.example.ontouml.validation.core.RuleSource;
import org.example.ontouml.validation.core.ValidationEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The shared engine and resolver, without Papyrus. */
class EngineTest {
    @TempDir
    Path directory;

    private final UmlFiles files = new UmlFiles();

    private Profile profile() throws Exception {
        return ProfileBuilder.build(files, Path.of("profile/ontouml.properties"),
                directory.resolve("OntoUML.profile.uml"));
    }

    private Model model(Profile profile, String name) {
        Model model = UMLFactory.eINSTANCE.createModel();
        model.setName(name);
        files.create(directory.resolve(name + ".uml")).getContents().add(model);
        model.applyProfile(profile);
        return model;
    }

    private static Class type(Model model, Profile profile, String name, String stereotype) {
        Class type = model.createOwnedClass(name, false);
        type.applyStereotype(profile.getOwnedStereotype(stereotype));
        return type;
    }

    private static EObject application(Class type) {
        return type.getStereotypeApplications().get(0);
    }

    @SuppressWarnings("unchecked")
    private static void nature(Class type, String... names) {
        EObject application = application(type);
        var feature = application.eClass().getEStructuralFeature("restrictedTo");
        var values = (List<Object>) application.eGet(feature);
        for (String name : names) {
            values.add(((EEnum) feature.getEType()).getEEnumLiteral(name).getInstance());
        }
    }

    private static List<String> names(NatureResolver resolver, Class type) {
        return List.copyOf(resolver.natureNames(type));
    }

    private static RuleSet rules() throws Exception {
        return RuleSet.load(RuleSource.directory(Path.of("rules")));
    }

    private static ValidationEngine.Evaluation evaluate(Model model) throws Exception {
        return evaluate(model, rules(), rule -> true);
    }

    private static ValidationEngine.Evaluation evaluate(Model model, RuleSet rules, Predicate<String> enabled)
            throws Exception {
        return ValidationEngine.evaluate(model.eResource(), rules, enabled, ValidationEngine.Progress.NONE);
    }

    private static List<String> ids(List<Finding> findings) {
        return findings.stream().map(Finding::ruleId).toList();
    }

    @Test
    void resolvesDefaultsInheritanceAndExplicitValues() throws Exception {
        Profile profile = profile();
        Model model = model(profile, "Model");
        Class person = type(model, profile, "Person", "kind");
        Class student = type(model, profile, "Student", "role");
        student.createGeneralization(person);
        Class crowd = type(model, profile, "Crowd", "collective");
        Class member = type(model, profile, "Member", "role");
        member.createGeneralization(person);
        member.createGeneralization(crowd);
        Class orphan = type(model, profile, "Orphan", "role");
        Class agent = type(model, profile, "Agent", "category");
        Class subject = type(model, profile, "Subject", "role");
        subject.createGeneralization(person);
        nature(subject, "COLLECTIVE");

        var resolver = new NatureResolver();
        assertEquals(List.of("FUNCTIONAL_COMPLEX"), names(resolver, person), "a kind's default");
        assertEquals(List.of("FUNCTIONAL_COMPLEX"), names(resolver, student), "inherited from the kind");
        assertEquals(List.of(), names(resolver, member), "two ultimate sortals above: nothing to inherit");
        assertEquals(List.of(), names(resolver, orphan), "no ultimate sortal above");
        assertEquals(List.of(), names(resolver, agent), "non-sortals have no default");
        assertEquals(List.of("COLLECTIVE"), names(resolver, subject), "an explicit value wins");
        // Nothing was written: the stored tags are still empty.
        assertTrue(((List<?>) application(person).eGet(application(person).eClass()
                .getEStructuralFeature("restrictedTo"))).isEmpty());
        assertTrue(((List<?>) application(student).eGet(application(student).eClass()
                .getEStructuralFeature("restrictedTo"))).isEmpty());
    }

    @Test
    void resolverSurvivesGeneralizationCycles() throws Exception {
        Profile profile = profile();
        Model model = model(profile, "Model");
        Class first = type(model, profile, "First", "role");
        Class second = type(model, profile, "Second", "subkind");
        first.createGeneralization(second);
        second.createGeneralization(first);
        var resolver = new NatureResolver();
        assertEquals(List.of(), names(resolver, first));
        assertEquals(List.of(), names(resolver, second));
        // The rules handle it too, without unbounded recursion.
        evaluate(model);
    }

    @Test
    void evaluationNeitherChangesNorNotifiesTheModel() throws Exception {
        Profile profile = profile();
        Model model = model(profile, "Model");
        Class person = type(model, profile, "Person", "kind");
        Class student = type(model, profile, "Student", "role");
        student.createGeneralization(person);
        model.createOwnedClass("Agent", true).applyStereotype(profile.getOwnedStereotype("category"));
        var notifications = new ArrayList<Notification>();
        var spy = new EContentAdapter() {
            @Override
            public void notifyChanged(Notification notification) {
                super.notifyChanged(notification);
                if (notification.getEventType() != Notification.REMOVING_ADAPTER) {
                    notifications.add(notification);
                }
            }
        };
        model.eResource().getResourceSet().eAdapters().add(spy);
        int adapters = model.eResource().eAdapters().size();
        var evaluation = evaluate(model);
        model.eResource().getResourceSet().eAdapters().remove(spy);
        assertEquals(List.of(), notifications, "evaluation changed the model");
        assertEquals(adapters - 1, model.eResource().eAdapters().size(), "evaluation left an adapter behind");
        assertEquals(List.of("restrictedToNotEmpty", "nonSortalMustHaveSortalSpecialization"),
                ids(evaluation.findings()));
    }

    @Test
    void findingsAreStructuredAndTargetOriginalElements() throws Exception {
        Profile profile = profile();
        Model model = model(profile, "Model");
        Class person = type(model, profile, "Person", "kind");
        Class team = type(model, profile, "Team", "collective");
        Class member = type(model, profile, "Member", "role");
        var generalization = member.createGeneralization(person);
        nature(member, "COLLECTIVE");
        type(model, profile, "Orphan", "role");
        // Two unnamed «material» associations between the same classes must stay distinguishable.
        var first = person.createAssociation(true, org.eclipse.uml2.uml.AggregationKind.NONE_LITERAL, null, 1, 1,
                team, true, org.eclipse.uml2.uml.AggregationKind.NONE_LITERAL, null, 1, 1);
        var second = person.createAssociation(true, org.eclipse.uml2.uml.AggregationKind.NONE_LITERAL, null, 1, 1,
                team, true, org.eclipse.uml2.uml.AggregationKind.NONE_LITERAL, null, 1, 1);
        first.applyStereotype(profile.getOwnedStereotype("material"));
        second.applyStereotype(profile.getOwnedStereotype("material"));
        files.save(directory.resolve("Model.uml"), model);

        var findings = evaluate(model).findings();
        Finding restriction = findings.stream()
                .filter(finding -> finding.ruleId().equals("restrictionCompatibleSpecialization")).findFirst().orElseThrow();
        assertEquals(generalization, restriction.target(), "the generalization itself, not a copy");
        assertEquals(Rule.Engine.EVL, restriction.engine());
        assertEquals(Rule.Severity.ERROR, restriction.severity());
        assertTrue(restriction.resourceUri().endsWith("Model.uml"));
        assertTrue(restriction.elementUri().contains("#"));
        Finding ocl = findings.stream().filter(finding -> finding.engine() == Rule.Engine.OCL).findFirst().orElseThrow();
        assertTrue(ocl.target() instanceof Class, "an OCL finding targets the base class, not the stereotype application");
        var materials = findings.stream().filter(finding -> finding.ruleId().equals("materialAllowedEnds"))
                .map(Finding::target).toList();
        assertEquals(List.of(), materials, "collective and functional complex are endurants");
        var associations = Set.of(first, second);
        assertEquals(2, associations.size());
        assertNotEquals(first.eResource().getURIFragment(first), second.eResource().getURIFragment(second));
    }

    @Test
    void disabledRulesAreNotEvaluatedAndDoNotChangeOthers() throws Exception {
        Profile profile = profile();
        Model model = model(profile, "Model");
        Class person = type(model, profile, "Person", "kind");
        Class member = type(model, profile, "Member", "role");
        member.createGeneralization(person);
        nature(member, "COLLECTIVE");
        type(model, profile, "Orphan", "role");
        RuleSet exploding = withExplodingRule();

        var all = evaluate(model, rules(), rule -> true).findings();
        assertTrue(ids(all).contains("restrictionCompatibleSpecialization"));
        var withoutOneRun = evaluate(model, rules(), rule -> !rule.equals("restrictionCompatibleSpecialization"));
        assertTrue(!withoutOneRun.evaluatedRules().contains("restrictionCompatibleSpecialization"));
        assertEquals(82, withoutOneRun.evaluatedRules().size());
        var withoutOne = withoutOneRun.findings();
        var expected = all.stream().filter(finding -> !finding.ruleId().equals("restrictionCompatibleSpecialization"))
                .toList();
        assertEquals(ids(expected), ids(withoutOne));

        // A rule that would fail if it ran: disabled, it is not evaluated at all.
        var withoutExploding = evaluate(model, exploding, rule -> !rule.equals("explodes")).findings();
        assertEquals(ids(all), ids(withoutExploding));
        var failure = assertThrows(ExecutionFailure.class, () -> evaluate(model, exploding, rule -> true));
        assertEquals(ExecutionFailure.Kind.ENGINE, failure.kind());
    }

    /** The shipped rules plus an EVL constraint that throws when it is evaluated. */
    private RuleSet withExplodingRule() throws Exception {
        Path rules = directory.resolve("rules");
        Files.createDirectories(rules);
        for (String name : List.of(RuleSource.OCL, RuleSource.EVL, RuleSource.OVERLAY)) {
            Files.copy(Path.of("rules", name), rules.resolve(name));
        }
        Files.writeString(rules.resolve(RuleSource.EVL), Files.readString(rules.resolve(RuleSource.EVL))
                + "\ncontext OntoUML!Class {\n    constraint explodes {\n        check: self.noSuchOperation()\n"
                + "        message: \"Explodes.\"\n    }\n}\n");
        String overlay = Files.readString(rules.resolve(RuleSource.OVERLAY));
        Files.writeString(rules.resolve(RuleSource.OVERLAY),
                overlay.replace("\"rules\": {", "\"rules\": {\n    \"explodes\": {\"target\": \"Class\"},"));
        RuleInventoryFile.write(rules);
        return RuleSet.load(RuleSource.directory(rules));
    }

    @Test
    void publicationScopeSelectsTheValidatedTreeOnly() throws Exception {
        Profile profile = profile();
        Model parent = model(profile, "Parent");
        Model child = model(profile, "Child");
        Class person = type(parent, profile, "Person", "kind");
        type(parent, profile, "ParentOrphan", "role");
        var nested = child.createNestedPackage("Nested");
        Class student = nested.createOwnedClass("Student", false);
        student.applyStereotype(profile.getOwnedStereotype("role"));
        student.createGeneralization(person);
        Class orphan = type(child, profile, "ChildOrphan", "role");
        files.save(directory.resolve("Parent.uml"), parent);
        files.save(directory.resolve("Child.uml"), child);

        var findings = evaluate(child).findings();
        var targets = findings.stream().map(finding -> ((Class) finding.target()).getName()).distinct().sorted().toList();
        assertEquals(List.of("ChildOrphan", "ParentOrphan"), targets, "the engine reads referenced models");
        var published = PublicationScope.select(findings, child);
        assertTrue(published.stream().allMatch(finding -> finding.target() == orphan),
                "only the validated model's findings are published");
        assertEquals(List.of(), PublicationScope.select(findings, nested), "a subtree publishes its own findings only");
    }

    @Test
    void readsControlledSubModelsAsPartOfTheModel() throws Exception {
        Profile profile = profile();
        Model model = model(profile, "Model");
        Class person = type(model, profile, "Person", "kind");
        var controlled = model.createNestedPackage("Controlled");
        Class student = controlled.createOwnedClass("Student", false);
        student.applyStereotype(profile.getOwnedStereotype("role"));
        student.createGeneralization(person);
        Class orphan = controlled.createOwnedClass("Orphan", false);
        orphan.applyStereotype(profile.getOwnedStereotype("role"));
        // As Papyrus's "Control" does: the package stays contained, but lives in its own resource.
        Resource fragment = files.create(directory.resolve("Controlled.uml"));
        fragment.getContents().add(controlled);
        for (EObject application : List.copyOf(student.getStereotypeApplications())) {
            fragment.getContents().add(application);
        }
        for (EObject application : List.copyOf(orphan.getStereotypeApplications())) {
            fragment.getContents().add(application);
        }
        // Each save assigns stable ids to its own resource: save again so the references agree.
        files.save(directory.resolve("Model.uml"), model);
        files.save(directory.resolve("Controlled.uml"), controlled);
        files.save(directory.resolve("Model.uml"), model);
        assertNotEquals(model.eResource(), controlled.eResource());

        // As an editor opens it: the controlled package is a containment proxy until it is navigated.
        var reopened = UMLResourcesUtil.init(new ResourceSetImpl())
                .getResource(model.eResource().getURI(), true);
        Model loaded = (Model) reopened.getContents().get(0);
        var evaluation = evaluate(loaded);
        assertEquals(2, evaluation.scope().size(), "the controlled resource is in the scope: " + evaluation.scope());
        var targets = evaluation.findings().stream().map(finding -> ((Class) finding.target()).getQualifiedName())
                .distinct().toList();
        assertEquals(List.of("Model::Controlled::Orphan"), targets,
                "the controlled orphan role is checked, the student is not reported");
        assertEquals(evaluation.findings(), PublicationScope.select(evaluation.findings(), loaded));
    }

    @Test
    void cancellationBetweenPhasesPublishesNothing() throws Exception {
        Profile profile = profile();
        Model model = model(profile, "Model");
        type(model, profile, "Orphan", "role");
        var phases = new ArrayList<String>();
        var progress = new ValidationEngine.Progress() {
            @Override
            public boolean isCanceled() {
                return phases.size() >= 2;
            }

            @Override
            public void phase(String name) {
                phases.add(name);
            }
        };
        assertThrows(ValidationEngine.Cancelled.class,
                () -> ValidationEngine.evaluate(model.eResource(), rules(), rule -> true, progress));
        assertEquals(2, phases.size(), "cancelled after the OCL phase, before EVL");
    }

    @Test
    void reportsIncompatibleProfiles() throws Exception {
        String properties = Files.readString(Path.of("profile/ontouml.properties"), StandardCharsets.UTF_8);
        assertIncompatible(properties.replace("restrictedTo:OntologicalNature[0..*]", "restrictedTo:OntologicalNature[1..*]"),
                "[1..*]");
        assertIncompatible(properties.replace("uri=https://example.org/uml/profiles/ontouml/1",
                "uri=https://example.org/uml/profiles/ontouml/0"), "has URI");
        assertIncompatible(properties.replaceAll("(?m)^\\w+\\.defaults=.*$", ""), "default");
    }

    private void assertIncompatible(String properties, String expected) throws Exception {
        Path variant = directory.resolve("variant-" + expected.hashCode());
        Files.createDirectories(variant);
        Files.writeString(variant.resolve("ontouml.properties"), properties);
        var variantFiles = new UmlFiles();
        Profile profile = ProfileBuilder.build(variantFiles, variant.resolve("ontouml.properties"),
                variant.resolve("OntoUML.profile.uml"));
        Model model = UMLFactory.eINSTANCE.createModel();
        model.setName("Model");
        variantFiles.create(variant.resolve("model.uml")).getContents().add(model);
        model.applyProfile(profile);
        var failure = assertThrows(ExecutionFailure.class, () -> evaluate(model));
        assertEquals(ExecutionFailure.Kind.INCOMPATIBLE_PROFILE, failure.kind());
        assertTrue(failure.getMessage().contains(expected), failure.getMessage());
        assertTrue(failure.resource().endsWith("OntoUML.profile.uml"), failure.resource());
    }

    @Test
    void reportsTwoProfileCopies() throws Exception {
        Profile first = profile();
        Path copy = directory.resolve("copy");
        Files.createDirectories(copy);
        Profile second = ProfileBuilder.build(files, Path.of("profile/ontouml.properties"), copy.resolve("OntoUML.profile.uml"));
        Model parent = model(second, "Parent");
        Class person = type(parent, second, "Person", "kind");
        Model child = model(first, "Child");
        Class student = type(child, first, "Student", "role");
        student.createGeneralization(person);
        files.save(directory.resolve("Parent.uml"), parent);
        files.save(directory.resolve("Child.uml"), child);
        var failure = assertThrows(ExecutionFailure.class, () -> evaluate(child));
        assertEquals(ExecutionFailure.Kind.MULTIPLE_PROFILE_COPIES, failure.kind());
        assertTrue(failure.resource().endsWith("Parent.uml"), failure.resource());
    }

    @Test
    void reportsUnresolvedDependencies() throws Exception {
        Profile profile = profile();
        Model parent = model(profile, "Parent");
        Class person = type(parent, profile, "Person", "kind");
        Model child = model(profile, "Child");
        Class student = type(child, profile, "Student", "role");
        student.createGeneralization(person);
        files.save(directory.resolve("Parent.uml"), parent);
        files.save(directory.resolve("Child.uml"), child);
        Files.delete(directory.resolve("Parent.uml"));

        var resources = UMLResourcesUtil.init(new ResourceSetImpl());
        Resource reloaded = resources.getResource(
                org.eclipse.emf.common.util.URI.createFileURI(directory.resolve("Child.uml").toString()), true);
        var failure = assertThrows(ExecutionFailure.class, () -> ValidationEngine.evaluate(reloaded, rules(),
                rule -> true, ValidationEngine.Progress.NONE));
        assertEquals(ExecutionFailure.Kind.UNRESOLVED_RESOURCE, failure.kind());
        assertTrue(failure.getMessage().contains("Parent.uml"), failure.getMessage());
    }

    @Test
    void reportsAStaleInventoryAsARuleFailure() throws Exception {
        Path rules = directory.resolve("stale");
        Files.createDirectories(rules);
        for (String name : List.of(RuleSource.OCL, RuleSource.EVL, RuleSource.OVERLAY, RuleSource.INVENTORY)) {
            Files.copy(Path.of("rules", name), rules.resolve(name));
        }
        Files.writeString(rules.resolve(RuleSource.EVL), Files.readString(rules.resolve(RuleSource.EVL))
                .replace("constraint orderCompatibleSpecialization", "constraint renamedRule"));
        Profile profile = profile();
        Model model = model(profile, "Model");
        var failure = assertThrows(ExecutionFailure.class,
                () -> evaluate(model, RuleSet.load(RuleSource.directory(rules)), rule -> true));
        assertEquals(ExecutionFailure.Kind.RULE_SYNTAX, failure.kind());
        assertTrue(failure.getMessage().contains("renamedRule"), failure.getMessage());
    }

    @Test
    void bundledRuleSourceIsUnavailableOutsideTheBundle() {
        assertThrows(IOException.class, () -> RuleSource.bundled().read(RuleSource.OCL));
        assertTrue(RuleInventory.class.getName().startsWith("org.example.ontouml.validation.core"));
    }
}
