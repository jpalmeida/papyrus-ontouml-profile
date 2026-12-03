package org.example.ontouml.validation.papyrus.tests;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EEnum;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EValidator;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.transaction.RecordingCommand;
import org.eclipse.emf.transaction.TransactionalEditingDomain;
import org.eclipse.papyrus.infra.core.resource.ModelSet;
import org.eclipse.papyrus.infra.core.services.ServicesRegistry;
import org.eclipse.papyrus.infra.emf.gmf.command.GMFtoEMFCommandWrapper;
import org.eclipse.papyrus.infra.services.validation.commands.ValidateModelCommand;
import org.eclipse.papyrus.infra.services.validation.commands.ValidateSubtreeCommand;
import org.eclipse.swt.widgets.Display;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.ide.IDE;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.Element;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.NamedElement;
import org.eclipse.uml2.uml.Package;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.UMLFactory;

/** Workspace, fixtures, editors, validation commands and markers, as the acceptance tests use them. */
final class Harness {
    static final String PROJECT = "acceptance";
    private static final Pattern RULE_PREFIX = Pattern.compile("^(\\w+): ");

    /** The rule IDs (and the execution failure's) that mark a problem marker as OntoUML's. */
    final java.util.Set<String> ruleIds = new java.util.HashSet<>();
    final Path repo;
    final IProject project;
    final Display display;

    Harness(Path repo) throws CoreException {
        this.repo = repo;
        this.display = Display.getCurrent();
        project = ResourcesPlugin.getWorkspace().getRoot().getProject(PROJECT);
        if (project.exists()) {
            project.delete(true, true, null);
        }
        project.create(null);
        project.open(null);
    }

    // ------------------------------------------------------------------------------------------
    // Files and fixtures
    // ------------------------------------------------------------------------------------------

    IFile file(String name) {
        return project.getFile(name);
    }

    static URI uri(String name) {
        return URI.createPlatformResourceURI("/" + PROJECT + "/" + name, true);
    }

    void copy(String repoPath, String name) throws IOException, CoreException {
        write(name, Files.readAllBytes(repo.resolve(repoPath)));
    }

    void write(String name, byte[] bytes) throws CoreException {
        IFile file = file(name);
        var folder = file.getParent();
        if (folder instanceof org.eclipse.core.resources.IFolder f && !f.exists()) {
            f.create(true, true, null);
        }
        if (file.exists()) {
            file.setContents(new ByteArrayInputStream(bytes), true, false, null);
        } else {
            file.create(new ByteArrayInputStream(bytes), true, null);
        }
    }

    byte[] bytes(String name) throws CoreException, IOException {
        try (var stream = file(name).getContents(true)) {
            return stream.readAllBytes();
        }
    }

    /** A Papyrus model needs a .di and a .notation beside its .uml. */
    void papyrusFiles(String base) throws CoreException {
        if (!file(base + ".di").exists()) {
            write(base + ".di", ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<architecture:ArchitectureDescription"
                    + " xmi:version=\"2.0\" xmlns:xmi=\"http://www.omg.org/XMI\""
                    + " xmlns:architecture=\"http://www.eclipse.org/papyrus/infra/core/architecture\""
                    + " contextId=\"org.eclipse.papyrus.infra.services.edit.TypeContext\"/>\n")
                    .getBytes(StandardCharsets.UTF_8));
        }
        if (!file(base + ".notation").exists()) {
            write(base + ".notation", ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<xmi:XMI xmi:version=\"2.0\""
                    + " xmlns:xmi=\"http://www.omg.org/XMI\"/>\n").getBytes(StandardCharsets.UTF_8));
        }
    }

    /** A resource set for writing fixtures, separate from every editor. */
    static ResourceSet fixtures() {
        return new ResourceSetImpl();
    }

    static Profile profile(ResourceSet resources, String name) {
        return (Profile) resources.getResource(uri(name), true).getContents().get(0);
    }

    static Model model(ResourceSet resources, Profile profile, String name) {
        Model model = UMLFactory.eINSTANCE.createModel();
        model.setName(name);
        resources.createResource(uri(name + ".uml")).getContents().add(model);
        if (profile != null) {
            model.applyProfile(profile);
        }
        return model;
    }

    static Class type(Package owner, Profile profile, String name, String stereotype, String... natures) {
        Class type = owner.createOwnedClass(name, false);
        if (stereotype != null) {
            type.applyStereotype(profile.getOwnedStereotype(stereotype));
            nature(type, natures);
        }
        return type;
    }

    @SuppressWarnings("unchecked")
    static void nature(Class type, String... natures) {
        EObject application = type.getStereotypeApplications().get(0);
        var feature = application.eClass().getEStructuralFeature("restrictedTo");
        var values = (List<Object>) application.eGet(feature);
        for (String nature : natures) {
            values.add(((EEnum) feature.getEType()).getEEnumLiteral(nature).getInstance());
        }
    }

    @SuppressWarnings("unchecked")
    static void setNatures(Class type, String... natures) {
        EObject application = type.getStereotypeApplications().get(0);
        var values = (List<Object>) application.eGet(application.eClass().getEStructuralFeature("restrictedTo"));
        values.clear();
        nature(type, natures);
    }

    void save(Model... models) throws IOException, CoreException {
        for (Model model : models) {
            model.eResource().save(Map.of());
            String name = model.eResource().getURI().lastSegment();
            papyrusFiles(name.substring(0, name.length() - ".uml".length()));
        }
        project.refreshLocal(IResource.DEPTH_INFINITE, null);
    }

    // ------------------------------------------------------------------------------------------
    // Editors
    // ------------------------------------------------------------------------------------------

    static IWorkbenchPage page() {
        return PlatformUI.getWorkbench().getActiveWorkbenchWindow().getActivePage();
    }

    /** An open Papyrus editor on a model. */
    final class Editor {
        final IEditorPart part;
        final ServicesRegistry services;
        final ModelSet modelSet;
        final TransactionalEditingDomain domain;
        final String base;

        Editor(String base) throws Exception {
            this.base = base;
            part = IDE.openEditor(page(), file(base + ".di"), true);
            spin();
            services = part.getAdapter(ServicesRegistry.class);
            modelSet = services.getService(ModelSet.class);
            domain = services.getService(TransactionalEditingDomain.class);
        }

        Model root() {
            return root(base);
        }

        Model root(String name) {
            Resource resource = modelSet.getResource(uri(name + ".uml"), true);
            return (Model) resource.getContents().stream().filter(Model.class::isInstance).findFirst().orElseThrow();
        }

        <T extends EObject> T find(Package owner, String qualifiedName, java.lang.Class<T> type) {
            for (var contents = owner.eAllContents(); contents.hasNext();) {
                EObject next = contents.next();
                if (type.isInstance(next) && next instanceof NamedElement named
                        && qualifiedName.equals(named.getQualifiedName())) {
                    return type.cast(next);
                }
            }
            throw new IllegalArgumentException("No " + qualifiedName);
        }

        /** An edit as a modeler makes it: a command on the editor's undoable command stack. */
        void edit(String label, Runnable change) {
            domain.getCommandStack().execute(new RecordingCommand(domain, label) {
                @Override
                protected void doExecute() {
                    change.run();
                }
            });
            spin();
        }

        void save() {
            part.doSave(new NullProgressMonitor());
            spin();
        }

        void close() {
            page().closeEditor(part, false);
            spin();
        }

        /** Every resource of the editor's model set and whether it is loaded. */
        Map<String, Boolean> loadedResources() {
            var loaded = new LinkedHashMap<String, Boolean>();
            for (Resource resource : List.copyOf(modelSet.getResources())) {
                loaded.put(String.valueOf(resource.getURI()), resource.isLoaded());
            }
            return loaded;
        }

        /** The serialized contents of a model resource, written to memory, not to disk. */
        String serialized(String name) throws IOException {
            Resource resource = modelSet.getResource(uri(name), false);
            var out = new ByteArrayOutputStream();
            resource.save(out, Map.of());
            return out.toString(StandardCharsets.UTF_8);
        }

        EObject resolve(String uri) {
            return modelSet.getEObject(URI.createURI(uri), false);
        }
    }

    Editor open(String base) throws Exception {
        return new Editor(base);
    }

    void closeAll() {
        page().closeAllEditors(false);
        spin();
    }

    // ------------------------------------------------------------------------------------------
    // Validation, as the Validate model and Validate subtree handlers run it
    // ------------------------------------------------------------------------------------------

    /** What ValidateModelHandler executes for the selected element. */
    void validateModel(EObject element) {
        GMFtoEMFCommandWrapper.wrap(new ValidateModelCommand(element)).execute();
        spin();
    }

    /** What ValidateSubtreeHandler executes for the selected element. */
    void validateSubtree(EObject element) {
        GMFtoEMFCommandWrapper.wrap(new ValidateSubtreeCommand(element)).execute();
        spin();
    }

    /**
     * Answers, while open, every dialog with the given title by pressing its default (affirmative)
     * button, as the user would.
     */
    final class Answer implements AutoCloseable {
        private final String title;
        private boolean open = true;
        private int answered;

        private Answer(String title) {
            this.title = title;
            display.timerExec(20, this::poll);
        }

        private void poll() {
            if (!open) {
                return;
            }
            for (org.eclipse.swt.widgets.Shell shell : display.getShells()) {
                if (shell.isVisible() && title.equals(shell.getText()) && shell.getDefaultButton() != null) {
                    shell.getDefaultButton().notifyListeners(org.eclipse.swt.SWT.Selection,
                            new org.eclipse.swt.widgets.Event());
                    answered++;
                }
            }
            display.timerExec(20, this::poll);
        }

        int answered() {
            return answered;
        }

        @Override
        public void close() {
            open = false;
        }
    }

    Answer answer(String title) {
        return new Answer(title);
    }

    void spin() {
        while (display.readAndDispatch()) {
            // process pending UI work
        }
    }

    // ------------------------------------------------------------------------------------------
    // Markers
    // ------------------------------------------------------------------------------------------

    record Marker(IMarker marker, String file, String message, String uri, int severity, String rule) {
        boolean isOntoUml() {
            return rule != null;
        }
    }

    /** The problem markers of the project's files. */
    List<Marker> markers() throws CoreException {
        var markers = new ArrayList<Marker>();
        for (IMarker marker : project.findMarkers(IMarker.PROBLEM, true, IResource.DEPTH_INFINITE)) {
            String message = marker.getAttribute(IMarker.MESSAGE, "");
            Matcher matcher = RULE_PREFIX.matcher(message);
            String rule = matcher.find() && ruleIds.contains(matcher.group(1)) ? matcher.group(1) : null;
            markers.add(new Marker(marker, marker.getResource().getName(), message,
                    marker.getAttribute(EValidator.URI_ATTRIBUTE, null), marker.getAttribute(IMarker.SEVERITY, -1),
                    rule));
        }
        return markers;
    }

    List<Marker> markers(String file) throws CoreException {
        return markers().stream().filter(marker -> marker.file().equals(file)).toList();
    }

    List<Marker> ontoUml(String file) throws CoreException {
        return markers(file).stream().filter(Marker::isOntoUml).toList();
    }

    void deleteMarkers() throws CoreException {
        project.deleteMarkers(IMarker.PROBLEM, true, IResource.DEPTH_INFINITE);
    }

    /**
     * A label that does not depend on XMI ids, so that runs can be compared: the qualified name, or
     * the owner's label with the element's kind and position.
     */
    static String stableLabel(EObject object) {
        if (object == null) {
            return "<unresolved>";
        }
        if (object instanceof NamedElement named && named.getName() != null && named.getQualifiedName() != null) {
            return named.getQualifiedName();
        }
        EObject container = object.eContainer();
        if (container == null) {
            return object.eClass().getName();
        }
        var feature = object.eContainingFeature();
        int index = feature.isMany() ? ((List<?>) container.eGet(feature)).indexOf(object) : 0;
        return stableLabel(container) + "/" + feature.getName() + "[" + index + "]:" + object.eClass().getName();
    }

    static boolean isElement(EObject object) {
        return object instanceof Element;
    }

    static EObject root(EObject object) {
        return EcoreUtil.getRootContainer(object);
    }
}
