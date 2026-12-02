package org.example.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.ENamedElement;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.ecore.xmi.XMLResource;
import org.eclipse.uml2.uml.NamedElement;
import org.eclipse.uml2.uml.resources.util.UMLResourcesUtil;
import org.eclipse.uml2.uml.util.UMLUtil;

final class UmlFiles {
    final ResourceSet resources = UMLResourcesUtil.init(new ResourceSetImpl());

    Resource load(Path path) throws IOException {
        if (!Files.isRegularFile(path)) {
            throw new IOException("UML file does not exist: " + path);
        }
        Resource resource = resources.getResource(uri(path), true);
        EcoreUtil.resolveAll(resources);
        if (!resource.getErrors().isEmpty()) {
            throw new IOException("Cannot load " + path + ": " + resource.getErrors());
        }
        var unresolved = EcoreUtil.UnresolvedProxyCrossReferencer.find(resource);
        if (!unresolved.isEmpty()) {
            throw new IOException("Unresolved references in " + path + ": "
                    + unresolved.keySet().stream().map(EcoreUtil::getURI).toList());
        }
        return resource;
    }

    void save(Path path, EObject root) throws IOException {
        Files.createDirectories(path.toAbsolutePath().getParent());
        Resource resource = root.eResource();
        if (resource == null) {
            resource = resources.createResource(uri(path));
            resource.getContents().add(root);
        }
        if (resource instanceof XMLResource xml) {
            assignStableIds(xml);
        }
        resource.save(Map.of());
    }

    Resource create(Path path) {
        return resources.createResource(uri(path));
    }

    /**
     * Replaces the random UUIDs that UML resources hand out with ids derived from each element's
     * containment path (names where there are names), so regenerating a file reproduces the same
     * ids and models that reference the profile keep resolving.
     */
    private static void assignStableIds(XMLResource resource) {
        var ids = new HashMap<EObject, String>();
        var used = new HashSet<String>();
        List<EObject> roots = resource.getContents();
        for (var contents = resource.getAllContents(); contents.hasNext();) {
            EObject object = contents.next();
            EObject container = object.eContainer();
            EObject base = container == null ? UMLUtil.getBaseElement(object) : null;
            String id;
            if (container != null && ids.containsKey(container)) {
                id = ids.get(container) + "." + segment(object);
            } else if (base != null && ids.containsKey(base)) {
                id = ids.get(base) + "." + object.eClass().getName();
            } else {
                id = "_" + (name(object) != null ? name(object) : "root" + roots.indexOf(object));
            }
            String unique = id;
            for (int suffix = 2; !used.add(unique); suffix++) {
                unique = id + "-" + suffix;
            }
            ids.put(object, unique);
            resource.setID(object, unique);
        }
    }

    private static String segment(EObject object) {
        String name = name(object);
        if (name != null) {
            return name;
        }
        var feature = object.eContainingFeature();
        if (!feature.isMany()) {
            return feature.getName();
        }
        return feature.getName() + ((List<?>) object.eContainer().eGet(feature)).indexOf(object);
    }

    private static String name(EObject object) {
        String name = object instanceof NamedElement element ? element.getName()
                : object instanceof ENamedElement element ? element.getName() : null;
        return name == null || name.isBlank() ? null : name.replaceAll("[^A-Za-z0-9_.-]", "_");
    }

    private static URI uri(Path path) {
        return URI.createFileURI(path.toAbsolutePath().normalize().toString());
    }
}
