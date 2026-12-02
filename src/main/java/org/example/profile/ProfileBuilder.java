package org.example.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

import org.eclipse.emf.common.util.URI;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.Stereotype;
import org.eclipse.uml2.uml.Type;
import org.eclipse.uml2.uml.UMLFactory;
import org.eclipse.uml2.uml.resource.UMLResource;

final class ProfileBuilder {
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
            profile.createOwnedStereotype(name, false);
        }
        for (String name : entries(spec, "stereotypes")) {
            Stereotype stereotype = profile.getOwnedStereotype(name);
            String extension = spec.getProperty(name + ".extends");
            String parent = spec.getProperty(name + ".parent");
            if (extension != null) {
                if (!(metamodel.getOwnedType(extension) instanceof Class metaclass)) {
                    throw new IllegalArgumentException("Unknown UML metaclass: " + extension);
                }
                profile.getMetaclassReference(metaclass, true);
                stereotype.createExtension(metaclass, false);
            }
            if (parent != null) {
                Stereotype general = profile.getOwnedStereotype(parent);
                if (general == null) {
                    throw new IllegalArgumentException("Unknown parent stereotype: " + parent);
                }
                stereotype.createGeneralization(general);
            }

            for (String declaration : entries(spec, name + ".properties")) {
                String[] parts = declaration.split(":", -1);
                if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                    throw new IllegalArgumentException("Expected property:Type in " + declaration);
                }
                Type type = profile.getOwnedType(parts[1]);
                if (type == null) {
                    type = primitives.getOwnedType(parts[1]);
                }
                if (type == null) {
                    throw new IllegalArgumentException("Unknown property type: " + parts[1]);
                }
                stereotype.createOwnedAttribute(parts[0], type, 0, 1);
            }
        }
        profile.define();
        files.save(output, profile);
        return profile;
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
