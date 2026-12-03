package org.example.ontouml.coloring;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.Classifier;
import org.eclipse.uml2.uml.Stereotype;
import org.eclipse.uml2.uml.util.UMLUtil;
import org.example.ontouml.validation.core.NatureResolver;
import org.example.ontouml.validation.core.OntoUmlProfiles;

/**
 * The OntoUML class color scheme (specification section 6): the fill of a class from its OntoUML
 * class stereotype and its effective natures. Independent of any user interface.
 */
public final class ClassColors {
    /** An RGB color. */
    public record Rgb(int red, int green, int blue) {
        public Rgb {
            if ((red | green | blue) < 0 || red > 255 || green > 255 || blue > 255) {
                throw new IllegalArgumentException("Not an RGB color: " + red + ", " + green + ", " + blue);
            }
        }

        /** The color as GMF notation stores it in a fill style: red | green << 8 | blue << 16. */
        public int notationValue() {
            return red | green << 8 | blue << 16;
        }

        public static Rgb fromNotationValue(int value) {
            return new Rgb(value & 0xFF, value >> 8 & 0xFF, value >> 16 & 0xFF);
        }

        public String hex() {
            return String.format("#%02X%02X%02X", red, green, blue);
        }

        @Override
        public String toString() {
            return hex();
        }
    }

    /** The paint for a class that is decorated but whose natures do not give one color. */
    public static final Rgb GRAY = new Rgb(224, 224, 224);

    private static final Rgb PINK = new Rgb(255, 153, 163);
    private static final Rgb LIGHT_PINK = new Rgb(255, 218, 221);
    private static final Rgb BLUE = new Rgb(112, 215, 255);
    private static final Rgb LIGHT_BLUE = new Rgb(192, 237, 255);
    private static final Rgb GREEN = new Rgb(153, 255, 153);
    private static final Rgb LIGHT_GREEN = new Rgb(211, 255, 211);
    private static final Rgb YELLOW = new Rgb(255, 255, 128);
    private static final Rgb LIGHT_YELLOW = new Rgb(255, 255, 204);
    private static final Rgb ORANGE = new Rgb(255, 191, 128);
    private static final Rgb LIGHT_ORANGE = new Rgb(255, 229, 204);
    private static final Rgb PURPLE = new Rgb(166, 166, 255);
    private static final Rgb LIGHT_PURPLE = new Rgb(218, 218, 255);
    private static final Rgb WHITE = new Rgb(255, 255, 255);

    /** Main tones, for ultimate sortals, by ontological nature. */
    public static final Map<String, Rgb> MAIN = Map.ofEntries(
            Map.entry("FUNCTIONAL_COMPLEX", PINK), Map.entry("COLLECTIVE", PINK), Map.entry("QUANTITY", PINK),
            Map.entry("INTRINSIC_MODE", BLUE), Map.entry("QUALITY", BLUE), Map.entry("EXTRINSIC_MODE", BLUE),
            Map.entry("RELATOR", GREEN), Map.entry("EVENT", YELLOW), Map.entry("SITUATION", ORANGE),
            Map.entry("TYPE", PURPLE), Map.entry("ABSTRACT", WHITE));

    /** Light tones, for every other OntoUML class, by ontological nature. */
    public static final Map<String, Rgb> LIGHT = Map.ofEntries(
            Map.entry("FUNCTIONAL_COMPLEX", LIGHT_PINK), Map.entry("COLLECTIVE", LIGHT_PINK),
            Map.entry("QUANTITY", LIGHT_PINK), Map.entry("INTRINSIC_MODE", LIGHT_BLUE),
            Map.entry("QUALITY", LIGHT_BLUE), Map.entry("EXTRINSIC_MODE", LIGHT_BLUE),
            Map.entry("RELATOR", LIGHT_GREEN), Map.entry("EVENT", LIGHT_YELLOW), Map.entry("SITUATION", LIGHT_ORANGE),
            Map.entry("TYPE", LIGHT_PURPLE), Map.entry("ABSTRACT", WHITE));

    private ClassColors() {
    }

    /**
     * The fill for a class, or empty for no paint instruction: the class has no OntoUML class
     * stereotype, so its fill stays as it is. Gray is a successful paint: an empty effective
     * {@code restrictedTo}, natures of more than one color, or more than one OntoUML class
     * stereotype.
     *
     * @throws NatureResolver.ResolutionException when effective natures cannot be resolved; the
     *         caller then leaves the fill unchanged and reports the failure (never gray)
     */
    public static Optional<Rgb> fill(Class type, NatureResolver resolver) {
        List<EObject> applications = type.getStereotypeApplications().stream()
                .filter(NatureResolver::isClassApplication).toList();
        if (applications.isEmpty()) {
            return Optional.empty();
        }
        if (applications.size() > 1) {
            return Optional.of(GRAY);
        }
        EObject application = applications.get(0);
        Map<String, Rgb> tones = isUltimateSortal(UMLUtil.getStereotype(application)) ? MAIN : LIGHT;
        var colors = new LinkedHashSet<Rgb>();
        for (Object nature : resolver.effectiveRestrictedTo(application)) {
            Rgb color = tones.get(NatureResolver.name(nature));
            if (color == null) {
                throw new NatureResolver.ResolutionException("Unknown ontological nature " + NatureResolver.name(nature)
                        + " on " + type.getQualifiedName(), type.eResource() == null ? null
                        : String.valueOf(type.eResource().getURI()));
            }
            colors.add(color);
        }
        return Optional.of(colors.size() == 1 ? colors.iterator().next() : GRAY);
    }

    /** Whether the stereotype conforms to UltimateSortal, through any number of generalizations. */
    public static boolean isUltimateSortal(Stereotype stereotype) {
        for (Classifier ancestor : OntoUmlProfiles.lineage(stereotype)) {
            if (OntoUmlProfiles.ULTIMATE_SORTAL.equals(ancestor.getName())) {
                return true;
            }
        }
        return false;
    }
}
