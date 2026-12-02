package org.example.profile;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.emf.ecore.EEnum;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.UMLFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ValidationTest {
    @TempDir
    Path directory;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void inheritsNatureFromExternalKind(boolean explicitNature) throws Exception {
        var fixture = new Fixture();
        if (explicitNature) {
            nature(fixture.person, "FUNCTIONAL_COMPLEX");
        }
        fixture.save();
        assertEquals(List.of(), validate());
    }

    @Test
    void reportsCrossFileRestrictionIncompatibility() throws Exception {
        var fixture = new Fixture();
        nature(fixture.student, "COLLECTIVE");
        fixture.save();
        var findings = validate();
        assertEquals(1, findings.size(), findings.toString());
        assertTrue(findings.get(0).startsWith(
                "EVL restrictionCompatibleSpecialization [Child::Student -> Parent::Person]"));
    }

    @Test
    void checksOclInReferencedModel() throws Exception {
        var fixture = new Fixture();
        tag(fixture.person, "isPowertype", true);
        fixture.save();
        var findings = validate();
        // A first-order powertype breaks two rules of the specification.
        assertEquals(2, findings.size(), findings.toString());
        assertTrue(findings.get(0).startsWith(
                "OCL nonTypeClassesHaveOrderOneAndPowertypeFalse [Parent::Person]"), findings.toString());
        assertTrue(findings.get(1).startsWith(
                "OCL powertypeOrderConstraint [Parent::Person]"), findings.toString());
    }

    @Test
    void checksEvlInReferencedModelOnceDespiteReferenceCycle() throws Exception {
        var fixture = new Fixture();
        fixture.parent.createOwnedClass("Unspecified", false);
        fixture.parent.createPackageImport(fixture.child);
        fixture.save();
        var findings = validate();
        assertEquals(1, findings.size(), findings.toString());
        assertTrue(findings.get(0).startsWith(
                "EVL classesMustHaveExactlyOneStereotype [Parent::Unspecified]"));
    }

    @Test
    void followsTransitiveReferencesAndIgnoresUnrelatedLoadedModels() throws Exception {
        var fixture = new Fixture();
        var middle = fixture.model("Middle", "middle.uml");
        var adult = middle.createOwnedClass("Adult", false);
        adult.applyStereotype(fixture.profile.getOwnedStereotype("subkind"));
        adult.createGeneralization(fixture.person);
        fixture.student.getGeneralizations().clear();
        fixture.student.createGeneralization(adult);
        fixture.files.save(directory.resolve("parent.uml"), fixture.parent);
        fixture.files.save(directory.resolve("middle.uml"), middle);
        var unrelated = fixture.model("Unrelated", "unrelated.uml");
        unrelated.createOwnedClass("Unspecified", false);
        fixture.files.save(directory.resolve("unrelated.uml"), unrelated);
        fixture.save();
        assertEquals(List.of(), validate());
    }

    @Test
    void excludesImportedUmlLibraryWithoutOntoUmlProfile() throws Exception {
        var fixture = new Fixture();
        var library = UMLFactory.eINSTANCE.createModel();
        library.setName("Library");
        library.createOwnedClass("LibraryClass", false);
        fixture.files.create(directory.resolve("library.uml")).getContents().add(library);
        fixture.files.save(directory.resolve("library.uml"), library);
        fixture.child.createPackageImport(library);
        fixture.save();
        assertEquals(List.of(), validate());
    }

    /** Reload serialized XMI and verify that validation never changes any input file. */
    private List<String> validate() throws Exception {
        Map<Path, byte[]> original = new LinkedHashMap<>();
        try (var paths = Files.list(directory)) {
            for (Path path : paths.toList()) {
                original.put(path, Files.readAllBytes(path));
            }
        }
        var files = new UmlFiles();
        if (Files.exists(directory.resolve("unrelated.uml"))) {
            files.load(directory.resolve("unrelated.uml"));
        }
        try {
            return Validation.run(files.load(directory.resolve("child.uml")), Path.of("rules"));
        } finally {
            for (var entry : original.entrySet()) {
                assertArrayEquals(entry.getValue(), Files.readAllBytes(entry.getKey()),
                        "Validation changed " + entry.getKey());
            }
        }
    }

    private class Fixture {
        final UmlFiles files = new UmlFiles();
        final Profile profile;
        final Model parent;
        final Model child;
        final Class person;
        final Class student;

        Fixture() throws Exception {
            profile = ProfileBuilder.build(files, Path.of("profile/ontouml.properties"),
                    directory.resolve("OntoUML.profile.uml"));
            parent = model("Parent", "parent.uml");
            child = model("Child", "child.uml");
            person = parent.createOwnedClass("Person", false);
            person.applyStereotype(profile.getOwnedStereotype("kind"));
            student = child.createOwnedClass("Student", false);
            student.applyStereotype(profile.getOwnedStereotype("role"));
            student.createGeneralization(person);
        }

        Model model(String name, String filename) {
            Model model = UMLFactory.eINSTANCE.createModel();
            model.setName(name);
            files.create(directory.resolve(filename)).getContents().add(model);
            model.applyProfile(profile);
            return model;
        }

        void save() throws Exception {
            files.save(directory.resolve("parent.uml"), parent);
            files.save(directory.resolve("child.uml"), child);
            // A package import can point back to the child; serialize again after both have IDs.
            files.save(directory.resolve("parent.uml"), parent);
        }
    }

    private static void tag(Class type, String name, Object value) {
        EObject application = type.getStereotypeApplications().get(0);
        application.eSet(application.eClass().getEStructuralFeature(name), value);
    }

    private static void nature(Class type, String name) {
        EObject application = type.getStereotypeApplications().get(0);
        var feature = application.eClass().getEStructuralFeature("restrictedTo");
        @SuppressWarnings("unchecked")
        var values = (List<Object>) application.eGet(feature);
        values.add(((EEnum) feature.getEType()).getEEnumLiteral(name).getInstance());
    }
}
