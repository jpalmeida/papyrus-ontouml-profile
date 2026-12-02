package org.example.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;

import org.eclipse.emf.common.util.URI;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.LiteralUnlimitedNatural;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.Property;
import org.eclipse.uml2.uml.Stereotype;
import org.eclipse.uml2.uml.Type;
import org.eclipse.uml2.uml.UMLFactory;
import org.eclipse.uml2.uml.resource.UMLResource;

final class ProfileBuilder {
    /**
     * Source of the annotation that records a stereotype's defaults for multi-valued tags, which
     * Ecore cannot hold as default values. Each detail maps a tag name to its default values,
     * separated by "|". The validator reads them; Papyrus ignores them.
     */
    static final String TAG_DEFAULTS = "org.example.profile/tag-defaults";

    /**
     * Source of the annotation that lets an empty multi-valued tag take its values from an ancestor
     * class: each detail maps a tag name to a stereotype, and the tag is copied from the single
     * ancestor decorated with that stereotype (or a sub-stereotype of it), if there is exactly one.
     */
    static final String TAG_INHERITANCE = "org.example.profile/tag-inheritance";

    /** name:Type, then an optional [lower..upper] or [n], then an optional =default. */
    private static final Pattern TAG = Pattern.compile(
            "(\\w+)\\s*:\\s*(\\w+)\\s*(?:\\[\\s*(\\d+)\\s*(?:\\.\\.\\s*(\\d+|\\*)\\s*)?\\])?\\s*(?:=\\s*(.+))?");

    static Profile build(UmlFiles files, Path specification, Path output) throws IOException {
        var spec = new Properties();
        try (var reader = Files.newBufferedReader(specification)) {
            spec.load(reader);
        }

        Profile profile = UMLFactory.eINSTANCE.createProfile();
        profile.setName(required(spec, "name"));
        profile.setURI(required(spec, "uri"));
        files.create(output).getContents().add(profile);

        Model metamodel = (Model) files.resources.getResource(
                URI.createURI(UMLResource.UML_METAMODEL_URI), true).getContents().get(0);
        Model primitives = (Model) files.resources.getResource(
                URI.createURI(UMLResource.UML_PRIMITIVE_TYPES_LIBRARY_URI), true).getContents().get(0);
        profile.createPackageImport(primitives);

        for (String name : entries(spec, "enumerations")) {
            var enumeration = profile.createOwnedEnumeration(name);
            for (String literal : entries(spec, name + ".literals")) {
                enumeration.createOwnedLiteral(literal);
            }
        }

        for (String name : entries(spec, "stereotypes")) {
            if (profile.getOwnedStereotype(name) != null) {
                throw new IllegalArgumentException("Duplicate stereotype: " + name);
            }
            profile.createOwnedStereotype(name,
                    Boolean.parseBoolean(spec.getProperty(name + ".abstract", "false").trim()));
        }
        for (String name : entries(spec, "stereotypes")) {
            Stereotype stereotype = profile.getOwnedStereotype(name);
            for (String extension : entries(spec, name + ".extends")) {
                if (!(metamodel.getOwnedType(extension) instanceof Class metaclass)) {
                    throw new IllegalArgumentException("Unknown UML metaclass: " + extension);
                }
                profile.getMetaclassReference(metaclass, true);
                stereotype.createExtension(metaclass, false);
            }
            for (String parent : entries(spec, name + ".parent")) {
                Stereotype general = profile.getOwnedStereotype(parent);
                if (general == null) {
                    throw new IllegalArgumentException("Unknown parent stereotype: " + parent);
                }
                stereotype.createGeneralization(general);
            }

            for (String declaration : entries(spec, name + ".properties")) {
                var tag = TAG.matcher(declaration);
                if (!tag.matches()) {
                    throw new IllegalArgumentException(
                            "Expected name:Type[lower..upper]=default in " + declaration);
                }
                Type type = profile.getOwnedType(tag.group(2));
                if (type == null) {
                    type = primitives.getOwnedType(tag.group(2));
                }
                if (type == null) {
                    throw new IllegalArgumentException("Unknown property type: " + tag.group(2));
                }
                int lower = tag.group(3) == null ? 0 : Integer.parseInt(tag.group(3));
                int upper = tag.group(3) == null ? 1
                        : tag.group(4) == null ? lower
                        : tag.group(4).equals("*") ? LiteralUnlimitedNatural.UNLIMITED
                        : Integer.parseInt(tag.group(4));
                Property property = stereotype.createOwnedAttribute(tag.group(1), type, lower, upper);
                if (tag.group(5) != null) {
                    property.setDefault(tag.group(5).trim());
                }
            }
        }
        for (String name : entries(spec, "stereotypes")) {
            Stereotype stereotype = profile.getOwnedStereotype(name);
            for (String declaration : entries(spec, name + ".defaults")) {
                String[] parts = declaration.split(":", -1);
                Property tag = parts.length == 2 ? multivaluedTag(stereotype, parts[0].trim()) : null;
                if (tag == null) {
                    throw new IllegalArgumentException(
                            "Expected multiValuedTag:VALUE|VALUE in " + name + ".defaults: " + declaration);
                }
                List<String> values = Arrays.stream(parts[1].split("\\|")).map(String::trim).toList();
                for (String value : values) {
                    if (!(tag.getType() instanceof org.eclipse.uml2.uml.Enumeration enumeration)
                            || enumeration.getOwnedLiteral(value) == null) {
                        throw new IllegalArgumentException("Unknown literal " + value + " for " + name
                                + "::" + tag.getName());
                    }
                }
                var annotation = stereotype.getEAnnotation(TAG_DEFAULTS);
                if (annotation == null) {
                    annotation = stereotype.createEAnnotation(TAG_DEFAULTS);
                }
                annotation.getDetails().put(tag.getName(), String.join("|", values));
            }
            for (String declaration : entries(spec, name + ".inherits")) {
                String[] parts = declaration.split(":", -1);
                Property tag = parts.length == 2 ? multivaluedTag(stereotype, parts[0].trim()) : null;
                Stereotype source = parts.length == 2 ? profile.getOwnedStereotype(parts[1].trim()) : null;
                if (tag == null || source == null) {
                    throw new IllegalArgumentException(
                            "Expected multiValuedTag:Stereotype in " + name + ".inherits: " + declaration);
                }
                var annotation = stereotype.getEAnnotation(TAG_INHERITANCE);
                if (annotation == null) {
                    annotation = stereotype.createEAnnotation(TAG_INHERITANCE);
                }
                annotation.getDetails().put(tag.getName(), source.getName());
            }
        }
        profile.define();
        files.save(output, profile);
        return profile;
    }

    private static Property multivaluedTag(Stereotype stereotype, String name) {
        return stereotype.getAllAttributes().stream()
                .filter(attribute -> attribute.getName().equals(name) && attribute.isMultivalued())
                .findFirst().orElse(null);
    }

    private static List<String> entries(Properties spec, String key) {
        return Arrays.stream(spec.getProperty(key, "").split(","))
                .map(String::trim).filter(value -> !value.isEmpty()).toList();
    }

    private static String required(Properties spec, String key) {
        String value = spec.getProperty(key, "").trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("Missing profile setting: " + key);
        }
        return value;
    }
}
