package org.example.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.uml2.uml.resources.util.UMLResourcesUtil;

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

    void save(Path path, org.eclipse.emf.ecore.EObject root) throws IOException {
        Files.createDirectories(path.toAbsolutePath().getParent());
        Resource resource = root.eResource();
        if (resource == null) {
            resource = resources.createResource(uri(path));
            resource.getContents().add(root);
        }
        resource.save(Map.of());
    }

    Resource create(Path path) {
        return resources.createResource(uri(path));
    }

    private static URI uri(Path path) {
        return URI.createFileURI(path.toAbsolutePath().normalize().toString());
    }
}
