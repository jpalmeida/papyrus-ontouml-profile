package org.example.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.eclipse.emf.ecore.EEnum;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.uml2.uml.AggregationKind;
import org.eclipse.uml2.uml.Association;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.Classifier;
import org.eclipse.uml2.uml.Generalization;
import org.eclipse.uml2.uml.GeneralizationSet;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.Property;
import org.eclipse.uml2.uml.UMLFactory;
import org.eclipse.uml2.uml.UMLPackage;

/**
 * Writes one OntoUML model per example figure of the specification, as described in
 * {@code examples/spec/figures.txt}. The file's header documents the notation.
 */
final class SpecFigures {
    private static final Pattern TOKEN = Pattern.compile("(?:[^\\s\"]+|\"[^\"]*\")+");
    private static final Pattern LINK = Pattern.compile("(<>|<\\*>)?--(<>|<\\*>)?(>)?");
    private static final Pattern MULTIPLICITY = Pattern.compile("(\\d+|\\*)(\\.\\.(\\d+|\\*))?");

    /** A figure: its id, the chapter it appears in, its title, and its lines as tokens. */
    record Figure(String id, String chapter, String title, List<List<String>> lines) {
    }

    static List<Figure> read(Path file) throws IOException {
        List<Figure> figures = new ArrayList<>();
        Figure current = null;
        for (String line : Files.readAllLines(file)) {
            List<String> tokens = tokens(line);
            if (tokens.isEmpty()) {
                continue;
            }
            if (tokens.get(0).equals("figure")) {
                current = new Figure(tokens.get(1), tokens.get(2),
                        String.join(" ", tokens.subList(3, tokens.size())), new ArrayList<>());
                figures.add(current);
            } else if (current == null) {
                throw new IOException("Line outside a figure: " + line);
            } else {
                current.lines().add(tokens);
            }
        }
        return figures;
    }

    /** Splits a line into tokens; double quotes group words and are removed. Text after # is a comment. */
    static List<String> tokens(String line) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(line);
        while (matcher.find()) {
            String token = matcher.group();
            if (token.startsWith("#")) {
                break;
            }
            tokens.add(token.replace("\"", ""));
        }
        return tokens;
    }

    static void write(UmlFiles files, Profile profile, Path figuresFile, Path directory) throws IOException {
        for (Figure figure : read(figuresFile)) {
            Path output = directory.resolve(figure.id() + ".uml");
            Model model = UMLFactory.eINSTANCE.createModel();
            model.setName(figure.id());
            files.create(output).getContents().add(model);
            model.applyProfile(profile);
            var builder = new SpecFigures(model, profile, figure);
            for (List<String> line : figure.lines()) {
                builder.apply(line);
            }
            files.save(output, model);
        }
    }

    private final Model model;
    private final Profile profile;
    private final Figure figure;

    private SpecFigures(Model model, Profile profile, Figure figure) {
        this.model = model;
        this.profile = profile;
        this.figure = figure;
    }

    private void apply(List<String> line) {
        switch (line.get(0)) {
            case "class" -> ontoClass(line);
            case "datatype" -> model.createPackagedElement(line.get(1), UMLPackage.Literals.DATA_TYPE);
            case "gen" -> generalization(classifier(line.get(1)), classifier(line.get(2)));
            case "set" -> generalizationSet(line);
            case "assoc" -> association(line);
            case "dependency" -> association(line.get(1)).createDependency(classifier(line.get(2)));
            default -> throw error("Unknown line", line);
        }
    }

    private void ontoClass(List<String> line) {
        Class type = model.createOwnedClass(line.get(1), false);
        EObject application = type.applyStereotype(stereotype(line.get(2)));
        for (String token : line.subList(3, line.size())) {
            if (token.equals("@")) {
                break;
            } else if (token.equals("abstract")) {
                type.setIsAbstract(true);
            } else if (token.equals("tags")) {
                continue; // a diagram option: the renderer shows the stereotype's tag values
            } else if (token.startsWith("order=")) {
                String order = token.substring("order=".length());
                set(application, "order", order.equals("*") ? -1 : Integer.parseInt(order));
            } else if (token.startsWith("isPowertype=")) {
                set(application, "isPowertype", Boolean.parseBoolean(token.substring("isPowertype=".length())));
            } else if (token.startsWith("restrictedTo=")) {
                EStructuralFeature feature = application.eClass().getEStructuralFeature("restrictedTo");
                @SuppressWarnings("unchecked")
                var values = (List<Object>) application.eGet(feature);
                for (String nature : token.substring("restrictedTo=".length()).split(",")) {
                    values.add(((EEnum) feature.getEType()).getEEnumLiteral(nature).getInstance());
                }
            } else {
                throw error("Unknown class option " + token, line);
            }
        }
    }

    private Generalization generalization(Classifier specific, Classifier general) {
        Generalization existing = specific.getGeneralization(general);
        return existing != null ? existing : specific.createGeneralization(general);
    }

    /** set NAME disjoint|overlapping complete|incomplete [powertype=P] GENERAL : SPECIFIC... */
    private void generalizationSet(List<String> line) {
        var set = (GeneralizationSet) model.createPackagedElement(line.get(1),
                UMLPackage.Literals.GENERALIZATION_SET);
        set.setIsDisjoint(line.get(2).equals("disjoint"));
        set.setIsCovering(line.get(3).equals("complete"));
        int index = 4;
        if (line.get(index).startsWith("powertype=")) {
            set.setPowertype(classifier(line.get(index).substring("powertype=".length())));
            index++;
        }
        Classifier general = classifier(line.get(index));
        if (!line.get(index + 1).equals(":")) {
            throw error("Expected ':' after the general class", line);
        }
        for (String specific : line.subList(index + 2, line.size())) {
            set.getGeneralizations().add(generalization(classifier(specific), general));
        }
    }

    /** assoc STEREOTYPE|- [name=N] A [mult] [role=R] LINK [mult] [role=R] B */
    private void association(List<String> line) {
        int index = 2;
        String name = null;
        if (line.get(index).startsWith("name=")) {
            name = line.get(index++).substring("name=".length());
        }
        Classifier a = classifier(line.get(index++));
        End endA = new End();
        while (!LINK.matcher(line.get(index)).matches()) {
            endA.read(line.get(index++), line);
        }
        Matcher link = LINK.matcher(line.get(index++));
        link.matches();
        End endB = new End();
        while (index < line.size() - 1) {
            endB.read(line.get(index++), line);
        }
        Classifier b = classifier(line.get(index));
        // The aggregation marks the whole: it goes on the end typed by the part, on the other side.
        AggregationKind aggregationOnB = aggregation(link.group(1));
        AggregationKind aggregationOnA = aggregation(link.group(2));
        boolean navigableToB = link.group(3) != null;
        Association association = a.createAssociation(navigableToB, aggregationOnB, endB.role, endB.lower,
                endB.upper, b, false, aggregationOnA, endA.role, endA.lower, endA.upper);
        Property propertyOfB = association.getMemberEnds().stream().filter(end -> end.getType() == b
                && end.getAggregation() == aggregationOnB && sameRole(end, endB.role)).findFirst().orElseThrow();
        endB.clearUnsetMultiplicity(propertyOfB);
        endA.clearUnsetMultiplicity(association.getMemberEnds().get(
                association.getMemberEnds().get(0) == propertyOfB ? 1 : 0));
        association.setName(name);
        if (!line.get(1).equals("-")) {
            association.applyStereotype(stereotype(line.get(1)));
        }
    }

    private static boolean sameRole(Property end, String role) {
        return role == null ? end.getName() == null || end.getName().isEmpty() : role.equals(end.getName());
    }

    private static AggregationKind aggregation(String diamond) {
        return diamond == null ? AggregationKind.NONE_LITERAL
                : diamond.equals("<>") ? AggregationKind.SHARED_LITERAL : AggregationKind.COMPOSITE_LITERAL;
    }

    /** The multiplicity and role written beside one class of an association. */
    private final class End {
        String role;
        int lower = 1;
        int upper = 1;
        boolean multiplicity;

        void read(String token, List<String> line) {
            Matcher matcher = MULTIPLICITY.matcher(token);
            if (token.startsWith("role=")) {
                role = token.substring("role=".length());
            } else if (matcher.matches()) {
                multiplicity = true;
                String first = matcher.group(1);
                String second = matcher.group(3);
                if (second == null) {
                    lower = first.equals("*") ? 0 : Integer.parseInt(first);
                    upper = first.equals("*") ? -1 : lower;
                } else {
                    lower = Integer.parseInt(first);
                    upper = second.equals("*") ? -1 : Integer.parseInt(second);
                }
            } else {
                throw error("Unknown association end option " + token, line);
            }
        }

        /** A figure that shows no multiplicity at an end leaves it unspecified in the model too. */
        void clearUnsetMultiplicity(Property end) {
            if (!multiplicity) {
                end.setLowerValue(null);
                end.setUpperValue(null);
            }
        }
    }

    private Association association(String name) {
        return model.getPackagedElements().stream().filter(Association.class::isInstance)
                .map(Association.class::cast).filter(association -> name.equals(association.getName()))
                .findFirst().orElseThrow(() -> new IllegalArgumentException(
                        "No association " + name + " in figure " + figure.id()));
    }

    private Classifier classifier(String name) {
        if (model.getOwnedMember(name) instanceof Classifier classifier) {
            return classifier;
        }
        throw new IllegalArgumentException("No class " + name + " in figure " + figure.id());
    }

    private org.eclipse.uml2.uml.Stereotype stereotype(String name) {
        var stereotype = profile.getOwnedStereotype(name);
        if (stereotype == null) {
            throw new IllegalArgumentException("No stereotype " + name + " in figure " + figure.id());
        }
        return stereotype;
    }

    private static void set(EObject application, String feature, Object value) {
        application.eSet(application.eClass().getEStructuralFeature(feature), value);
    }

    private IllegalArgumentException error(String message, List<String> line) {
        return new IllegalArgumentException(message + " in figure " + figure.id() + ": " + String.join(" ", line));
    }
}
