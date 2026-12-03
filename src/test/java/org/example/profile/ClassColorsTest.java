package org.example.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EEnum;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.InternalEObject;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.Stereotype;
import org.eclipse.uml2.uml.UMLFactory;
import org.example.ontouml.coloring.ClassColors;
import org.example.ontouml.coloring.ClassColors.Rgb;
import org.example.ontouml.validation.core.NatureResolver;
import org.example.ontouml.validation.core.OntoUmlProfiles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The 1.1 color calculator (specification section 6.2), without Papyrus. */
class ClassColorsTest {
    private static final List<String> NATURES = List.of("FUNCTIONAL_COMPLEX", "COLLECTIVE", "QUANTITY",
            "INTRINSIC_MODE", "QUALITY", "EXTRINSIC_MODE", "RELATOR", "EVENT", "SITUATION", "TYPE", "ABSTRACT");
    private static final Rgb PINK = new Rgb(255, 153, 163);
    private static final Rgb LIGHT_PINK = new Rgb(255, 218, 221);
    private static final Rgb WHITE = new Rgb(255, 255, 255);

    @TempDir
    Path directory;

    private final UmlFiles files = new UmlFiles();
    private Profile profile;
    private Model model;

    @BeforeEach
    void setUp() throws Exception {
        profile = ProfileBuilder.build(files, Path.of("profile/ontouml.properties"),
                directory.resolve("OntoUML.profile.uml"));
        model = UMLFactory.eINSTANCE.createModel();
        model.setName("Model");
        files.create(directory.resolve("Model.uml")).getContents().add(model);
        model.applyProfile(profile);
    }

    private Class type(String name, String stereotype, String... natures) {
        Class type = model.createOwnedClass(name, false);
        if (stereotype != null) {
            type.applyStereotype(profile.getOwnedStereotype(stereotype));
            nature(type, natures);
        }
        return type;
    }

    @SuppressWarnings("unchecked")
    private static void nature(Class type, String... natures) {
        EObject application = type.getStereotypeApplications().get(0);
        var feature = application.eClass().getEStructuralFeature("restrictedTo");
        var values = (List<Object>) application.eGet(feature);
        for (String nature : natures) {
            values.add(((EEnum) feature.getEType()).getEEnumLiteral(nature).getInstance());
        }
    }

    private static Optional<Rgb> fill(Class type) {
        return ClassColors.fill(type, new NatureResolver());
    }

    @Test
    void paletteIsTheSpecifiedRgbInBothTones() {
        String expected = """
                FUNCTIONAL_COMPLEX #FF99A3 #FFDADD
                COLLECTIVE #FF99A3 #FFDADD
                QUANTITY #FF99A3 #FFDADD
                INTRINSIC_MODE #70D7FF #C0EDFF
                QUALITY #70D7FF #C0EDFF
                EXTRINSIC_MODE #70D7FF #C0EDFF
                RELATOR #99FF99 #D3FFD3
                EVENT #FFFF80 #FFFFCC
                SITUATION #FFBF80 #FFE5CC
                TYPE #A6A6FF #DADAFF
                ABSTRACT #FFFFFF #FFFFFF
                """;
        var actual = new StringBuilder();
        for (String nature : NATURES) {
            actual.append(nature).append(' ').append(ClassColors.MAIN.get(nature)).append(' ')
                    .append(ClassColors.LIGHT.get(nature)).append('\n');
        }
        assertEquals(expected, actual.toString());
        assertEquals(NATURES.size(), ClassColors.MAIN.size());
        assertEquals(NATURES.size(), ClassColors.LIGHT.size());
        assertEquals("#E0E0E0", ClassColors.GRAY.hex());
        assertEquals(0xA399FF, PINK.notationValue(), "GMF stores red in the low byte");
        assertEquals(PINK, Rgb.fromNotationValue(PINK.notationValue()));
    }

    @Test
    void everyNatureColorsAnUltimateSortalMainAndOthersLight() {
        for (String nature : NATURES) {
            assertEquals(Optional.of(ClassColors.MAIN.get(nature)), fill(type("Kind" + nature, "kind", nature)), nature);
            assertEquals(Optional.of(ClassColors.LIGHT.get(nature)),
                    fill(type("Category" + nature, "category", nature)), nature);
        }
    }

    @Test
    void ultimateSortalStatusFollowsStereotypeConformance() {
        Stereotype ultimate = profile.getOwnedStereotype(OntoUmlProfiles.ULTIMATE_SORTAL);
        int ultimates = 0;
        for (Stereotype stereotype : profile.getOwnedStereotypes()) {
            boolean expected = OntoUmlProfiles.conformsTo(stereotype, ultimate);
            assertEquals(expected, ClassColors.isUltimateSortal(stereotype), stereotype.getName());
            if (expected && !stereotype.isAbstract()) {
                ultimates++;
            }
        }
        assertEquals(11, ultimates, "kind, collective, quantity, relator, intrinsic and extrinsic mode, quality, "
                + "event, situation, abstract, and type");
        assertTrue(ClassColors.isUltimateSortal(profile.getOwnedStereotype("type")), "type, directly");
        assertTrue(ClassColors.isUltimateSortal(profile.getOwnedStereotype("kind")), "kind, through FirstOrder");
    }

    @Test
    void defaultsAndInheritanceGiveTheEffectiveNature() {
        Class kind = type("Person", "kind");
        Class role = type("Student", "role");
        role.createGeneralization(kind);
        assertEquals(Optional.of(PINK), fill(kind), "a kind's default is a functional complex");
        assertEquals(Optional.of(LIGHT_PINK), fill(role), "a role inherits from its kind");
        Class phase = type("Adult", "phase");
        phase.createGeneralization(role);
        assertEquals(Optional.of(LIGHT_PINK), fill(phase), "through an anti-rigid sortal");
        assertTrue(((List<?>) kind.getStereotypeApplications().get(0).eGet(
                kind.getStereotypeApplications().get(0).eClass().getEStructuralFeature("restrictedTo"))).isEmpty(),
                "the stored tag stays empty");
        assertEquals(Optional.of(WHITE), fill(type("Number", "abstract")), "ABSTRACT is white in the main tone");
        assertEquals(Optional.of(WHITE), fill(type("Abstraction", "category", "ABSTRACT")),
                "and in the light tone");
    }

    @Test
    void grayIsASuccessfulPaintInThreeCases() {
        assertEquals(Optional.of(ClassColors.GRAY), fill(type("Empty", "category")), "empty effective natures");
        assertEquals(Optional.of(ClassColors.GRAY), fill(type("Mixed", "mixin", "FUNCTIONAL_COMPLEX", "RELATOR")),
                "natures of different colors");
        assertEquals(Optional.of(LIGHT_PINK), fill(type("Same", "category", "FUNCTIONAL_COMPLEX", "COLLECTIVE")),
                "natures of the same color give that color");
        Class both = type("Both", "kind");
        both.applyStereotype(profile.getOwnedStereotype("role"));
        assertEquals(Optional.of(ClassColors.GRAY), fill(both), "two class stereotypes");
    }

    @Test
    void unsupportedElementsGetNoPaintInstruction() {
        assertEquals(Optional.empty(), fill(type("Plain", null)), "no stereotype");
        Class decoratedOnlyAsSomethingElse = model.createOwnedClass("NotAClassStereotype", false);
        assertEquals(Optional.empty(), fill(decoratedOnlyAsSomethingElse));
    }

    @Test
    void resolutionFailureIsNotGray() {
        Class role = type("Orphaned", "role");
        Class missing = UMLFactory.eINSTANCE.createClass();
        ((InternalEObject) missing).eSetProxyURI(URI.createURI("missing.uml#Person"));
        role.createGeneralization(missing);
        assertThrows(NatureResolver.ResolutionException.class, () -> fill(role));
    }
}
