package org.example.ontouml.tutorial;

import java.nio.file.Path;

import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.viewers.StructuredSelection;
import org.eclipse.jface.wizard.IWizard;
import org.eclipse.jface.wizard.WizardDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageLoader;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;
import org.eclipse.ui.INewWizard;
import org.eclipse.ui.PlatformUI;

/** The tutorial's steps. */
final class Tutorial {
    final Display display;
    final Path repo;
    final Path output;

    Tutorial(Display display, Path repo, Path output) {
        this.display = display;
        this.repo = repo;
        this.output = output;
    }

    /** A wizard dialog whose buttons can be pressed from code. */
    static final class Dialog extends WizardDialog {
        Dialog(Shell parent, IWizard wizard) {
            super(parent, wizard);
            setBlockOnOpen(false);
        }

        void press(int id) {
            buttonPressed(id);
        }
    }

    void run() throws Exception {
        createProject();
        copyProfile();
        applyProfile();
        drawPerson();
        drawEmployment();
        drawGeneralizations();
        drawMediations();
        validate("10-validation-passed", 0);
        makeMistake();
        validate("12-validation-errors", 3);
        fixMistake();
        validate("14-validation-fixed", 0);
        colorClasses();
        editor.doSave(new org.eclipse.core.runtime.NullProgressMonitor());
        wait(500);
    }

    // ------------------------------------------------------------------------------------------
    // The steps
    // ------------------------------------------------------------------------------------------

    private org.eclipse.ui.IWorkbenchPage page;
    private org.eclipse.ui.IEditorPart editor;
    private org.eclipse.emf.transaction.TransactionalEditingDomain domain;
    private org.eclipse.uml2.uml.Model model;
    private org.eclipse.uml2.uml.Profile profile;
    private final java.util.Map<String, org.eclipse.uml2.uml.Class> classes = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, org.eclipse.uml2.uml.Association> associations = new java.util.LinkedHashMap<>();

    private void step(String text) {
        System.out.println("STEP " + text);
    }

    /** Step 1: File > New > Papyrus Project, through the wizard's three pages. */
    private void createProject() throws Exception {
        step("New Papyrus Project");
        var workbench = PlatformUI.getWorkbench();
        page = workbench.getActiveWorkbenchWindow().getActivePage();
        for (var reference : page.getViewReferences()) {
            if (reference.getId().contains("intro") || reference.getId().contains("welcome")) {
                page.hideView(reference);
            }
        }
        var descriptor = workbench.getNewWizardRegistry().findWizard("org.eclipse.papyrus.uml.diagram.wizards.createproject");
        INewWizard wizard = (INewWizard) descriptor.createWizard();
        wizard.init(workbench, StructuredSelection.EMPTY);
        Dialog dialog = new Dialog(workbench.getActiveWorkbenchWindow().getShell(), wizard);
        dialog.create();
        dialog.getShell().setSize(620, 640);
        dialog.open();
        wait(800);
        shot(content(dialog.getShell()), "01-wizard-architecture");
        dialog.press(IDialogConstants.NEXT_ID);
        wait(400);
        find(dialog.getShell(), Text.class, 0).setText("employment");
        wait(400);
        shot(content(dialog.getShell()), "02-wizard-project");
        dialog.press(IDialogConstants.NEXT_ID);
        wait(600);
        Table kinds = find(dialog.getShell(), Table.class, 0);
        for (TableItem item : kinds.getItems()) {
            if (item.getText(1).equals("Class Diagram")) {
                // What a click on the row's check box does: the kind is selected once, and the row redrawn.
                Composite composite = kinds.getParent();
                while (!composite.getClass().getSimpleName().equals("RepresentationKindComposite")) {
                    composite = composite.getParent();
                }
                var field = composite.getClass().getDeclaredField("selectedRepresentations");
                field.setAccessible(true);
                @SuppressWarnings("unchecked")
                var selected = (java.util.Map<Object, Integer>) field.get(composite);
                selected.put(item.getData(), 1);
                var viewer = (org.eclipse.jface.viewers.TableViewer) composite.getClass().getField("viewer").get(composite);
                viewer.update(item.getData(), null);
            }
        }
        kinds.setTopIndex(0);
        wait(400);
        shot(content(dialog.getShell()), "03-wizard-diagram");
        dialog.press(IDialogConstants.FINISH_ID);
        wait(4000);
        editor = page.getActiveEditor();
        if (editor == null) {
            throw new IllegalStateException("The wizard opened no editor");
        }
        var services = editor.getAdapter(org.eclipse.papyrus.infra.core.services.ServicesRegistry.class);
        domain = services.getService(org.eclipse.emf.transaction.TransactionalEditingDomain.class);
        var modelSet = services.getService(org.eclipse.papyrus.infra.core.resource.ModelSet.class);
        model = (org.eclipse.uml2.uml.Model) modelSet.getResources().stream()
                .filter(resource -> resource.getURI().toString().endsWith("employment.uml"))
                .flatMap(resource -> resource.getContents().stream())
                .filter(org.eclipse.uml2.uml.Model.class::isInstance).findFirst().orElseThrow();
        System.out.println("NOTE diagram " + diagramPart().getDiagram().getType());
    }

    /** Step 2: the profile file copied into the project, as with a drag from Finder. */
    private void copyProfile() throws Exception {
        step("Copy the profile into the project");
        var project = org.eclipse.core.resources.ResourcesPlugin.getWorkspace().getRoot().getProject("employment");
        var file = project.getFile("OntoUML.profile.uml");
        try (var in = java.nio.file.Files.newInputStream(repo.resolve("examples/OntoUML.profile.uml"))) {
            file.create(in, true, null);
        }
        var explorer = page.showView("org.eclipse.ui.navigator.ProjectExplorer");
        if (explorer instanceof org.eclipse.ui.navigator.CommonNavigator navigator) {
            navigator.getCommonViewer().expandToLevel(project, 1);
            navigator.selectReveal(new StructuredSelection(file));
        }
        wait(800);
        shotWindow("04-papyrus-with-profile");
    }

    /** Step 3: Properties > Profile > Apply profile from workspace, on the root model. */
    private void applyProfile() throws Exception {
        step("Apply the profile");
        var modelSet = domain.getResourceSet();
        var uri = org.eclipse.emf.common.util.URI.createPlatformResourceURI("/employment/OntoUML.profile.uml", true);
        profile = (org.eclipse.uml2.uml.Profile) modelSet.getResource(uri, true).getContents().get(0);
        edit("Apply profile", () -> model.applyProfile(profile));
        revealInModelExplorer(model);
        showProfileTab();
        shotWindow("05-profile-applied");
    }

    /** Step 4: a Class from the palette, named Person, with «kind» applied in Properties > Profile. */
    private void drawPerson() throws Exception {
        step("Person «kind»");
        createClass("Person", "kind", 60, 20);
        select(classes.get("Person"));
        showProfileTab();
        shotWindow("06-person-kind");
    }

    private void drawEmployment() throws Exception {
        step("Organization, Employee, Employer, Employment");
        createClass("Organization", "kind", 600, 20);
        createClass("Employee", "role", 60, 190);
        createClass("Employment", "relator", 330, 190);
        createClass("Employer", "role", 600, 190);
        select(classes.get("Employment"));
        showProfileTab();
        shotWindow("07-classes");
    }

    private void drawGeneralizations() throws Exception {
        step("Generalizations");
        createGeneralization("Employee", "Person");
        createGeneralization("Employer", "Organization");
        select(classes.get("Employee").getGeneralizations().get(0));
        shotWindow("08-generalizations");
    }

    private void drawMediations() throws Exception {
        step("Mediations");
        createMediation("Employment", "Employee");
        createMediation("Employment", "Employer");
        select(associations.get("Employee"));
        showProfileTab();
        shotWindow("09-mediations");
    }

    private void makeMistake() throws Exception {
        step("PartTimeEmployee «subkind»");
        createClass("PartTimeEmployee", "subkind", 60, 360);
        createGeneralization("PartTimeEmployee", "Employee");
        select(classes.get("PartTimeEmployee"));
        showProfileTab();
        shotWindow("11-mistake");
    }

    private void fixMistake() throws Exception {
        step("PartTimeEmployee «role»");
        var type = classes.get("PartTimeEmployee");
        edit("Change stereotype", () -> {
            type.unapplyStereotype(type.getAppliedStereotypes().get(0));
            type.applyStereotype(profile.getOwnedStereotype("role"));
        });
        select(type);
        showProfileTab();
        shotWindow("13-fixed");
    }

    private void colorClasses() throws Exception {
        step("Enable OntoUML class coloring");
        page.activate(editor);
        PlatformUI.getWorkbench().getService(org.eclipse.ui.handlers.IHandlerService.class)
                .executeCommand("org.example.ontouml.coloring.enable", null);
        wait(1000);
        select(model);
        shotWindow("15-colored");
    }

    /** Validation > Validate model on the root model, selected in Model Explorer. */
    private void validate(String name, int expected) throws Exception {
        step("Validate model");
        editor.doSave(new org.eclipse.core.runtime.NullProgressMonitor());
        wait(500);
        revealInModelExplorer(model);
        PlatformUI.getWorkbench().getService(org.eclipse.ui.handlers.IHandlerService.class)
                .executeCommand("org.eclipse.papyrus.validation.ValidateModelCommand", null);
        wait(3000);
        var problems = page.showView(org.eclipse.ui.IPageLayout.ID_PROBLEM_VIEW);
        wait(1500);
        var markers = org.eclipse.core.resources.ResourcesPlugin.getWorkspace().getRoot()
                .findMarkers(org.eclipse.core.resources.IMarker.PROBLEM, true, org.eclipse.core.resources.IResource.DEPTH_INFINITE);
        int ontouml = 0;
        for (var marker : markers) {
            String message = marker.getAttribute(org.eclipse.core.resources.IMarker.MESSAGE, "");
            System.out.println("NOTE marker " + message);
            if (message.matches("^[a-z][A-Za-z]+: .*") && !message.startsWith("ontoumlExecutionFailure")) {
                ontouml++;
            }
        }
        if (ontouml != expected) {
            throw new IllegalStateException(name + ": " + ontouml + " OntoUML markers, expected " + expected);
        }
        page.activate(editor);
        selectNothing();
        page.showView(org.eclipse.ui.IPageLayout.ID_PROBLEM_VIEW, null, org.eclipse.ui.IWorkbenchPage.VIEW_VISIBLE);
        wait(800);
        Tree problemsTree = problemsTree();
        for (TreeItem item : problemsTree.getItems()) {
            // What a click on the group's arrow does.
            org.eclipse.swt.widgets.Event event = new org.eclipse.swt.widgets.Event();
            event.item = item;
            problemsTree.notifyListeners(SWT.Expand, event);
            item.setExpanded(true);
        }
        for (org.eclipse.swt.widgets.TreeColumn column : problemsTree.getColumns()) {
            column.setWidth(column.getText().equals("Description") ? problemsTree.getClientArea().width - 140
                    : column.getText().equals("Resource") ? 130 : 90);
        }
        wait(800);
        ImageData window = shotWindow(name);
        if (expected > 0) {
            // The header, the group and its findings.
            int bottom = 0;
            for (TreeItem group : problemsTree.getItems()) {
                for (TreeItem item : group.getItems()) {
                    bottom = Math.max(bottom, item.getBounds().y + item.getBounds().height);
                }
            }
            save(crop(window, problemsTree, bottom + 6), name + "-problems");
        }
    }

    /** The table of the Problems view. */
    private Tree problemsTree() {
        for (Tree tree : all(PlatformUI.getWorkbench().getActiveWorkbenchWindow().getShell(), Tree.class)) {
            for (var column : tree.getColumns()) {
                if (column.getText().equals("Description")) {
                    return tree;
                }
            }
        }
        throw new IllegalStateException("No Problems view");
    }

    // ------------------------------------------------------------------------------------------
    // Papyrus operations, as the palette, Properties view and Model Explorer perform them
    // ------------------------------------------------------------------------------------------

    private org.eclipse.gmf.runtime.diagram.ui.parts.IDiagramWorkbenchPart diagramPart() throws Exception {
        var services = editor.getAdapter(org.eclipse.papyrus.infra.core.services.ServicesRegistry.class);
        var container = services.getService(org.eclipse.papyrus.infra.core.sasheditor.editor.ISashWindowsContainer.class);
        return container.getActiveEditor().getAdapter(org.eclipse.gmf.runtime.diagram.ui.parts.IDiagramWorkbenchPart.class);
    }

    private void edit(String label, Runnable change) {
        domain.getCommandStack().execute(new org.eclipse.emf.transaction.RecordingCommand(domain, label) {
            @Override
            protected void doExecute() {
                change.run();
            }
        });
        wait(300);
    }

    private org.eclipse.gef.EditPart editPart(org.eclipse.emf.ecore.EObject element) throws Exception {
        var viewer = diagramPart().getDiagramGraphicalViewer();
        @SuppressWarnings("unchecked")
        var parts = (java.util.List<org.eclipse.gef.EditPart>) viewer.findEditPartsForElement(
                org.eclipse.emf.ecore.util.EcoreUtil.getURI(element).fragment(), org.eclipse.gef.GraphicalEditPart.class);
        for (var part : parts) {
            if (part.getModel() instanceof org.eclipse.gmf.runtime.notation.View view && view.getElement() == element
                    && (view instanceof org.eclipse.gmf.runtime.notation.Shape || view instanceof org.eclipse.gmf.runtime.notation.Edge)) {
                return part;
            }
        }
        return parts.isEmpty() ? null : parts.get(0);
    }

    private void execute(org.eclipse.gef.commands.Command command) throws Exception {
        System.out.println("NOTE command " + (command == null ? null : command.getClass().getName() + " " + command.canExecute()));
        if (command == null || !command.canExecute()) {
            throw new IllegalStateException("Papyrus refused the diagram command");
        }
        diagramPart().getDiagramEditDomain().getDiagramCommandStack().execute(command);
        wait(400);
    }

    /** What the palette's Class tool does on a click in the diagram, then the name and stereotype. */
    private void createClass(String name, String stereotype, int x, int y) throws Exception {
        page.activate(editor);
        var diagram = diagramPart().getDiagramEditPart();
        var type = org.eclipse.papyrus.uml.diagram.clazz.providers.UMLElementTypes.Class_Shape;
        var request = new org.eclipse.gmf.runtime.diagram.ui.requests.CreateUnspecifiedTypeRequest(
                java.util.List.of(type), diagram.getDiagramPreferencesHint());
        request.setLocation(new org.eclipse.draw2d.geometry.Point(x, y));
        execute(diagram.getCommand(request));
        var created = (org.eclipse.gmf.runtime.diagram.ui.requests.CreateViewAndElementRequest) request.getRequestForType(type);
        var element = (org.eclipse.uml2.uml.Class) created.getViewAndElementDescriptor().getElementAdapter()
                .getAdapter(org.eclipse.emf.ecore.EObject.class);
        edit("Name and stereotype", () -> {
            element.setName(name);
            element.applyStereotype(profile.getOwnedStereotype(stereotype));
        });
        classes.put(name, element);
    }

    /** What the palette's connection tools do on a drag from source to target. */
    private void connect(org.eclipse.gmf.runtime.emf.type.core.IElementType type, org.eclipse.emf.ecore.EObject source,
            org.eclipse.emf.ecore.EObject target) throws Exception {
        page.activate(editor);
        var sourcePart = editPart(source);
        var targetPart = editPart(target);
        var request = new org.eclipse.gmf.runtime.diagram.ui.requests.CreateUnspecifiedTypeConnectionRequest(
                java.util.List.of(type), false, diagramPart().getDiagramEditPart().getDiagramPreferencesHint());
        request.setSourceEditPart(sourcePart);
        request.setType(org.eclipse.gef.RequestConstants.REQ_CONNECTION_START);
        request.setStartCommand(sourcePart.getCommand(request));
        request.setTargetEditPart(targetPart);
        request.setType(org.eclipse.gef.RequestConstants.REQ_CONNECTION_END);
        execute(targetPart.getCommand(request));
    }

    private void createGeneralization(String specific, String general) throws Exception {
        connect(org.eclipse.papyrus.uml.diagram.clazz.providers.UMLElementTypes.Generalization_Edge,
                classes.get(specific), classes.get(general));
    }

    private void createMediation(String relator, String mediated) throws Exception {
        page.activate(editor);
        var before = new java.util.HashSet<>(model.getPackagedElements());
        // The palette's Association tool (clazz.tool.association).
        connect(org.eclipse.gmf.runtime.emf.type.core.ElementTypeRegistry.getInstance()
                .getType("org.eclipse.papyrus.umldi.AssociationNonDirected_Edge"), classes.get(relator), classes.get(mediated));
        var association = (org.eclipse.uml2.uml.Association) model.getPackagedElements().stream()
                .filter(element -> !before.contains(element) && element instanceof org.eclipse.uml2.uml.Association)
                .findFirst().orElseThrow();
        edit("Multiplicities and stereotype", () -> {
            for (var end : association.getMemberEnds()) {
                // Each employment has exactly one employee and one employer; each of them has one or more.
                boolean atMediated = end.getType() == classes.get(mediated);
                end.setLower(1);
                end.setUpper(atMediated ? 1 : -1);
            }
            association.applyStereotype(profile.getOwnedStereotype("mediation"));
        });
        associations.put(mediated, association);
    }

    private void select(org.eclipse.emf.ecore.EObject element) throws Exception {
        page.activate(editor);
        var viewer = diagramPart().getDiagramGraphicalViewer();
        var part = element == model ? diagramPart().getDiagramEditPart() : editPart(element);
        viewer.select(part);
        wait(500);
    }

    private void selectNothing() throws Exception {
        var viewer = diagramPart().getDiagramGraphicalViewer();
        viewer.deselectAll();
        wait(300);
    }

    private void revealInModelExplorer(org.eclipse.emf.ecore.EObject element) throws Exception {
        var view = page.showView("org.eclipse.papyrus.views.modelexplorer.modelexplorer");
        Object active = view.getClass().getMethod("getActiveView").invoke(view);
        if (active instanceof org.eclipse.papyrus.views.modelexplorer.ModelExplorerView explorer) {
            explorer.revealSemanticElement(java.util.List.of(element));
        }
        page.activate(view);
        wait(600);
    }

    /** Shows the Properties view on its Profile tab, for the current selection. */
    private void showProfileTab() throws Exception {
        var view = page.showView(org.eclipse.ui.IPageLayout.ID_PROP_SHEET, null, org.eclipse.ui.IWorkbenchPage.VIEW_VISIBLE);
        wait(600);
        if (view instanceof org.eclipse.ui.views.properties.PropertySheet sheet) {
            Object current = sheet.getCurrentPage();
            System.out.println("NOTE properties page " + current.getClass().getName() + " < "
                    + current.getClass().getSuperclass().getName());
            boolean done = false;
            try {
                Object result = current.getClass().getMethod("getActiveTabs").invoke(current);
                var tabs = result instanceof Object[] array ? java.util.List.of(array) : (java.util.List<?>) result;
                for (Object tab : tabs) {
                    var getLabel = tab.getClass().getMethod("getLabel");
                    getLabel.setAccessible(true);
                    String label = (String) getLabel.invoke(tab);
                    if (label.equals("Profile")) {
                        var getId = tab.getClass().getMethod("getId");
                        getId.setAccessible(true);
                        String id = (String) getId.invoke(tab);
                        current.getClass().getMethod("setSelectedTab", String.class).invoke(current, id);
                        done = true;
                    }
                }
            } catch (ReflectiveOperationException e) {
                System.out.println("NOTE tabs " + e);
            }
            System.out.println("NOTE profile tab selected " + done);
        }
        wait(800);
    }

    /** The dialog's contents, without the window frame that macOS does not let a window print. */
    static Control content(Shell shell) {
        return shell.getChildren()[0];
    }

    /** The workbench window, composed from its top-level controls. */
    ImageData shotWindow(String name) {
        Shell shell = PlatformUI.getWorkbench().getActiveWorkbenchWindow().getShell();
        wait(300);
        var area = shell.getClientArea();
        Point size = new Point(area.width, area.height);
        int zoom = 2;
        ImageData whole = new ImageData(size.x * zoom, size.y * zoom, 24, new org.eclipse.swt.graphics.PaletteData(0xFF0000, 0xFF00, 0xFF));

        int[] fill = new int[whole.width];
        java.util.Arrays.fill(fill, 0xECECEC);
        for (int y = 0; y < whole.height; y++) {
            whole.setPixels(0, y, whole.width, fill, 0);
        }
        for (Control child : shell.getChildren()) {
            if (!child.isVisible() || child.getSize().x == 0 || child.getSize().y == 0) {
                continue;
            }
            ImageData part = printed(child);
            var location = child.getLocation();
            int[] row = new int[part.width];
            for (int y = 0; y < part.height && location.y * zoom + y < whole.height; y++) {
                part.getPixels(0, y, part.width, row, 0);
                for (int x = 0; x < part.width; x++) {
                    var rgb = part.palette.getRGB(row[x]);
                    row[x] = rgb.red << 16 | rgb.green << 8 | rgb.blue;
                }
                int width = Math.min(part.width, whole.width - location.x * zoom);
                if (width > 0) {
                    whole.setPixels(location.x * zoom, location.y * zoom + y, width, row, 0);
                }
            }
        }
        save(whole, name);
        return whole;
    }

    /** The part of a window picture that shows the control. */
    ImageData crop(ImageData window, Control control, int maxHeight) {
        Shell shell = control.getShell();
        Point origin = shell.toControl(control.toDisplay(0, 0));
        var area = shell.getClientArea();
        origin = new Point(origin.x - area.x, origin.y - area.y);
        Point size = control.getSize();
        size = new Point(size.x, Math.min(size.y, maxHeight));
        int zoom = 2;
        int width = Math.min(size.x * zoom, window.width - origin.x * zoom);
        int height = Math.min(size.y * zoom, window.height - origin.y * zoom);
        ImageData part = new ImageData(width, height, 24, window.palette);
        int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            window.getPixels(origin.x * zoom, origin.y * zoom + y, width, row, 0);
            part.setPixels(0, y, width, row, 0);
        }
        return part;
    }

    ImageData printed(Control control) {
        Point size = control.getSize();
        Image image = new Image(display, size.x, size.y);
        GC gc = new GC(image);
        control.print(gc);
        gc.dispose();
        ImageData data = image.getImageData(200);
        image.dispose();
        return data;
    }

    void save(ImageData data, String name) {
        ImageLoader loader = new ImageLoader();
        loader.data = new ImageData[] { data };
        loader.save(output.resolve(name + ".png").toString(), SWT.IMAGE_PNG);
        System.out.println("SHOT " + name + " " + data.width + "x" + data.height);
    }

    // ------------------------------------------------------------------------------------------

    /** The index-th visible control of the type in the tree under root, depth first. */
    static <T extends Control> T find(Control root, java.lang.Class<T> type, int index) {
        var found = new java.util.ArrayList<T>();
        collect(root, type, found);
        return found.get(index);
    }

    static <T extends Control> java.util.List<T> all(Control root, java.lang.Class<T> type) {
        var found = new java.util.ArrayList<T>();
        collect(root, type, found);
        return found;
    }

    private static <T extends Control> void collect(Control control, java.lang.Class<T> type, java.util.List<T> found) {
        if (!control.isVisible()) {
            return;
        }
        if (type.isInstance(control)) {
            found.add(type.cast(control));
        }
        if (control instanceof Composite composite) {
            for (Control child : composite.getChildren()) {
                collect(child, type, found);
            }
        }
    }

    void wait(int millis) {
        long end = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < end) {
            if (!display.readAndDispatch()) {
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    /** Saves a picture of the control, as drawn on screen, at twice its size. */
    void shot(Control control, String name) {
        save(printed(control), name);
    }
}
