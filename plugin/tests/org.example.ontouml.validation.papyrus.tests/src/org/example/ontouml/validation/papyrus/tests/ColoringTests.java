package org.example.ontouml.validation.papyrus.tests;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.eclipse.core.resources.ResourceAttributes;
import org.eclipse.draw2d.IFigure;
import org.eclipse.emf.common.command.Command;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.InternalEObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.validation.preferences.EMFModelValidationPreferences;
import org.eclipse.emf.validation.service.ConstraintRegistry;
import org.eclipse.gef.GraphicalEditPart;
import org.eclipse.gmf.runtime.notation.Diagram;
import org.eclipse.gmf.runtime.notation.EObjectListValueStyle;
import org.eclipse.gmf.runtime.notation.NotationFactory;
import org.eclipse.gmf.runtime.notation.Shape;
import org.eclipse.gmf.runtime.notation.View;
import org.eclipse.papyrus.infra.gmfdiag.css.notation.CSSStyles;
import org.eclipse.papyrus.infra.gmfdiag.css.stylesheets.EmbeddedStyleSheet;
import org.eclipse.papyrus.infra.gmfdiag.css.stylesheets.StylesheetsFactory;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.handlers.IHandlerService;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.Generalization;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.Stereotype;
import org.eclipse.uml2.uml.UMLFactory;
import org.example.ontouml.coloring.ClassColors;
import org.example.ontouml.coloring.ClassColors.Rgb;
import org.example.ontouml.coloring.papyrus.ColoringService;

/**
 * The 1.1 coloring acceptance tests, AT-16 to AT-26 of docs/PAPYRUS_VALIDATION_PLUGIN.md, in
 * Papyrus Desktop with the coloring feature installed. They drive the editor, its command stack,
 * the OntoUML menu commands, and read notation fills, rendered figures and files.
 */
final class ColoringTests implements Suite {
    private static final Rgb PINK = ClassColors.MAIN.get("FUNCTIONAL_COMPLEX");
    private static final Rgb LIGHT_PINK = ClassColors.LIGHT.get("FUNCTIONAL_COMPLEX");
    private static final Rgb GREEN = ClassColors.MAIN.get("RELATOR");
    private static final Rgb LIGHT_GREEN = ClassColors.LIGHT.get("RELATOR");
    private static final Rgb WHITE = ClassColors.MAIN.get("ABSTRACT");
    private static final Rgb RED = new Rgb(255, 0, 0);

    private final Harness h;
    private final List<String> notes = new ArrayList<>();

    ColoringTests(Harness harness) {
        this.h = harness;
    }

    @Override
    public void setUp() throws Exception {
        h.copy("examples/OntoUML.profile.uml", "OntoUML.profile.uml");
    }

    @Override
    public void tearDown() {
        h.closeAll();
    }

    @Override
    public String notes() {
        String text = notes.isEmpty() ? "" : "\n    note: " + String.join("\n    note: ", notes);
        notes.clear();
        return text;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void same(Object expected, Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + "\n  expected: " + expected + "\n  actual:   " + actual);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Fixtures and observations
    // ------------------------------------------------------------------------------------------

    /** A distributed example with its diagram, copied into a folder of its own, uncolored. */
    private Harness.Editor example(String folder, String name) throws Exception {
        for (String extension : List.of(".uml", ".di", ".notation")) {
            h.copy("examples/spec/" + name + extension, folder + "/" + name + extension);
        }
        uncolored(folder + "/" + name + ".notation");
        var editor = h.open(folder + "/" + name);
        showDiagram(editor, folder + "/" + name);
        return editor;
    }

    /**
     * Removes what coloring wrote into a copied example's diagram: the distributed examples are drawn
     * with coloring enabled, and the tests start from diagrams that never had it.
     */
    private static void uncolored(String file) throws Exception {
        Resource notation = new org.eclipse.emf.ecore.resource.impl.ResourceSetImpl().getResource(Harness.uri(file), true);
        notation.getContents().removeIf(root -> root instanceof org.eclipse.emf.ecore.EAnnotation annotation
                && ColoringService.SETTING.equals(annotation.getSource()));
        for (var contents = notation.getAllContents(); contents.hasNext();) {
            if (contents.next() instanceof Shape shape) {
                shape.eUnset(org.eclipse.gmf.runtime.notation.NotationPackage.Literals.FILL_STYLE__FILL_COLOR);
                shape.eUnset(org.eclipse.gmf.runtime.notation.NotationPackage.Literals.FILL_STYLE__GRADIENT);
                shape.eUnset(org.eclipse.gmf.runtime.notation.NotationPackage.Literals.FILL_STYLE__TRANSPARENCY);
                var forced = shape.getEAnnotation(org.eclipse.papyrus.infra.gmfdiag.css.notation.CSSAnnotations.CSS_FORCE_VALUE);
                if (forced != null) {
                    shape.getEAnnotations().remove(forced);
                }
            }
        }
        notation.save(Map.of());
    }

    private void showDiagram(Harness.Editor editor, String base) throws Exception {
        Diagram diagram = diagram(editor, base);
        var pages = editor.services.getService(org.eclipse.papyrus.infra.core.sashwindows.di.service.IPageManager.class);
        if (!pages.isOpen(diagram)) {
            pages.openPage(diagram);
        }
        h.spin();
    }

    private static Diagram diagram(Harness.Editor editor, String base) {
        Resource notation = editor.modelSet.getResource(Harness.uri(base + ".notation"), true);
        return (Diagram) notation.getContents().stream().filter(Diagram.class::isInstance).findFirst().orElseThrow();
    }

    private static ColoringService coloring(Harness.Editor editor) throws Exception {
        return editor.services.getService(ColoringService.class);
    }

    /** Class shapes of a notation resource by class name, in document order. */
    private static Map<String, List<Shape>> shapes(Harness.Editor editor, String base) {
        var shapes = new LinkedHashMap<String, List<Shape>>();
        Resource notation = editor.modelSet.getResource(Harness.uri(base + ".notation"), true);
        for (var contents = notation.getAllContents(); contents.hasNext();) {
            if (contents.next() instanceof Shape shape && shape.isSetElement() && shape.getElement() instanceof Class type) {
                shapes.computeIfAbsent(type.getName(), key -> new ArrayList<>()).add(shape);
            }
        }
        return shapes;
    }

    private static Shape shape(Harness.Editor editor, String base, String name) {
        var list = shapes(editor, base).get(name);
        check(list != null && !list.isEmpty(), "A shape of " + name + " in " + base);
        return list.get(0);
    }

    private static Class type(Shape shape) {
        return (Class) shape.getElement();
    }

    /** The fill a shape shows, CSS included. */
    private static Rgb shown(Shape shape) {
        return Rgb.fromNotationValue(shape.getFillColor());
    }

    /** Every class shape of the resource shows the scheme's color for its class now. */
    private void consistent(Harness.Editor editor, String base) throws Exception {
        var service = coloring(editor);
        var wrong = new ArrayList<String>();
        for (var entry : shapes(editor, base).entrySet()) {
            for (Shape shape : entry.getValue()) {
                Optional<Rgb> expected = service.computed(type(shape));
                if (expected.isPresent() && !expected.get().equals(shown(shape))) {
                    wrong.add(entry.getKey() + " shows " + shown(shape) + ", expected " + expected.get());
                }
                if (expected.isPresent() && shape.getGradient() != null) {
                    wrong.add(entry.getKey() + " has a gradient");
                }
            }
        }
        same(List.of(), wrong, "Every OntoUML class shape has its scheme color");
    }

    /** The rendered figure of a shape has the color as a solid background. */
    private void rendered(Harness.Editor editor, Shape shape, Rgb color) throws Exception {
        h.spin();
        var container = editor.services
                .getService(org.eclipse.papyrus.infra.core.sasheditor.editor.ISashWindowsContainer.class);
        var part = container.getActiveEditor()
                .getAdapter(org.eclipse.gmf.runtime.diagram.ui.parts.IDiagramWorkbenchPart.class);
        check(part != null, "A diagram is shown");
        var editPart = (GraphicalEditPart) part.getDiagramGraphicalViewer().getEditPartRegistry().get(shape);
        check(editPart != null, "The shape of " + type(shape).getName() + " is rendered");
        var colors = new ArrayList<String>();
        if (!renders(editPart.getFigure(), color, colors)) {
            throw new AssertionError("The figure of " + type(shape).getName() + " is not filled with " + color
                    + "; figure backgrounds: " + colors);
        }
    }

    private static boolean renders(IFigure figure, Rgb color, List<String> seen) {
        var background = figure.getBackgroundColor();
        if (background != null) {
            Rgb rgb = new Rgb(background.getRed(), background.getGreen(), background.getBlue());
            seen.add(figure.getClass().getSimpleName() + "=" + rgb);
            if (rgb.equals(color) && !usesGradient(figure)) {
                return true;
            }
        }
        for (Object child : figure.getChildren()) {
            if (renders((IFigure) child, color, seen)) {
                return true;
            }
        }
        return false;
    }

    private static boolean usesGradient(IFigure figure) {
        try {
            return Boolean.TRUE.equals(figure.getClass().getMethod("isUsingGradient").invoke(figure));
        } catch (ReflectiveOperationException exception) {
            return false;
        }
    }

    /** The contents of a saved semantic file, independent of how Papyrus formats it. */
    private static String semantics(String file) {
        var resource = new org.eclipse.emf.ecore.resource.impl.ResourceSetImpl().getResource(Harness.uri(file), true);
        return AcceptanceTests.fingerprint(resource);
    }

    private static Profile profile(Model model) {
        return model.getAppliedProfiles().stream().filter(profile -> profile.getName().equals("OntoUML")).findFirst()
                .orElseThrow();
    }

    private static void restereotype(Class type, String... stereotypes) {
        for (Stereotype applied : List.copyOf(type.getAppliedStereotypes())) {
            type.unapplyStereotype(applied);
        }
        Profile profile = profile(type.getModel());
        for (String stereotype : stereotypes) {
            type.applyStereotype(profile.getOwnedStereotype(stereotype));
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Object> stored(Class type) {
        EObject application = type.getStereotypeApplications().get(0);
        return (List<Object>) application.eGet(application.eClass().getEStructuralFeature("restrictedTo"));
    }

    /** A copy of a class shape in the same diagram, showing the given class. */
    private static Shape duplicate(Shape shape, Class element) {
        Shape copy = EcoreUtil.copy(shape);
        copy.setElement(element);
        ((View) shape.eContainer()).insertChild(copy);
        return copy;
    }

    private void executeCommand(String id) throws Exception {
        var handlers = PlatformUI.getWorkbench().getService(IHandlerService.class);
        handlers.executeCommand(id, null);
        h.spin();
    }

    private static int undoDepth(Harness.Editor editor) {
        var stack = editor.domain.getCommandStack();
        var history = org.eclipse.core.commands.operations.OperationHistoryFactory.getOperationHistory();
        if (stack instanceof org.eclipse.emf.workspace.IWorkspaceCommandStack workspace) {
            return history.getUndoHistory(workspace.getDefaultUndoContext()).length;
        }
        return stack.canUndo() ? 1 : 0;
    }

    // ------------------------------------------------------------------------------------------
    // AT-16 .. AT-26
    // ------------------------------------------------------------------------------------------

    @AcceptanceTests.Test("AT-16")
    void at16EnableColorsExistingDiagrams() throws Exception {
        var editor = example("c16", "phase");
        String base = "c16/phase";
        Model root = editor.root(base);
        Diagram diagram = diagram(editor, base);
        Resource notation = diagram.eResource();
        Shape person = shape(editor, base, "Person");
        // A stylesheet that would paint every class red with a gradient, and a class without a stereotype.
        Class[] plain = new Class[1];
        editor.edit("Style and plain class", () -> {
            EmbeddedStyleSheet sheet = StylesheetsFactory.eINSTANCE.createEmbeddedStyleSheet();
            sheet.setLabel("acceptance");
            sheet.setContent("Class { fillColor: red; gradient: blue vertical; }");
            notation.getContents().add(sheet);
            EObjectListValueStyle style = NotationFactory.eINSTANCE.createEObjectListValueStyle();
            style.setName(CSSStyles.CSS_DIAGRAM_STYLESHEETS_KEY);
            style.getEObjectListValue().add(sheet);
            diagram.getStyles().add(style);
            plain[0] = root.createOwnedClass("Plain", false);
            duplicate(person, plain[0]);
        });
        h.spin();
        same(RED, shown(person), "The stylesheet applies before coloring");
        Shape plainShape = shape(editor, base, "Plain");
        Rgb plainBefore = shown(plainShape);
        var others = new LinkedHashMap<String, Object>();
        for (var contents = notation.getAllContents(); contents.hasNext();) {
            if (contents.next() instanceof View view && !(view instanceof Shape shape && shape.isSetElement()
                    && shape.getElement() instanceof Class)) {
                others.put(EcoreUtil.getURI(view).fragment(), view instanceof org.eclipse.gmf.runtime.notation.FillStyle fill
                        ? fill.getFillColor() + "/" + fill.getGradient() : view.getStyles().size());
            }
        }
        editor.save();
        check(!editor.part.isDirty(), "Saved before enabling");

        executeCommand("org.example.ontouml.coloring.enable");
        var service = coloring(editor);
        check(service.isEnabled(), "Enabled through the OntoUML menu command");
        check(editor.part.isDirty(), "Enabling dirties the notation");
        same(PINK, shown(person), "The kind is main pink, over the stylesheet");
        same(LIGHT_PINK, shown(shape(editor, base, "Child")), "Its phase is light pink");
        same(GREEN, shown(shape(editor, base, "Contract")), "The relator is main green");
        same(LIGHT_GREEN, shown(shape(editor, base, "Draft Contract")), "Its phase is light green");
        consistent(editor, base);
        same(plainBefore, shown(plainShape), "A class without an OntoUML stereotype keeps its fill");
        var othersAfter = new LinkedHashMap<String, Object>();
        for (var contents = notation.getAllContents(); contents.hasNext();) {
            if (contents.next() instanceof View view && !(view instanceof Shape shape && shape.isSetElement()
                    && shape.getElement() instanceof Class)) {
                othersAfter.put(EcoreUtil.getURI(view).fragment(), view instanceof org.eclipse.gmf.runtime.notation.FillStyle fill
                        ? fill.getFillColor() + "/" + fill.getGradient() : view.getStyles().size());
            }
        }
        same(others, othersAfter, "Labels, compartments, edges and other elements are unchanged");
        rendered(editor, person, PINK);
        rendered(editor, shape(editor, base, "Draft Contract"), LIGHT_GREEN);
        notes.add(service.lastReport().message());
    }

    @AcceptanceTests.Test("AT-17")
    void at17DefaultsAndInheritanceWithoutStoredTags() throws Exception {
        var editor = example("c17", "role");
        String base = "c17/role";
        String uml = semantics(base + ".uml");
        coloring(editor).enable();
        Shape person = shape(editor, base, "Person");
        Shape employee = shape(editor, base, "Employee");
        same(PINK, shown(person), "The kind with an empty stored nature is main pink");
        same(LIGHT_PINK, shown(employee), "The role beneath it is light pink");
        same(List.of(), stored(type(person)), "The kind's stored tag stays empty");
        same(List.of(), stored(type(employee)), "The role's stored tag stays empty");
        editor.save();
        same(uml, semantics(base + ".uml"), "The semantic file is unchanged by coloring");
        rendered(editor, employee, LIGHT_PINK);
    }

    @AcceptanceTests.Test("AT-18")
    void at18AncestorChangesRecolorDescendants() throws Exception {
        // A referenced model with an ultimate sortal, read through a generalization.
        var resources = Harness.fixtures();
        Profile fixtureProfile = Harness.profile(resources, "OntoUML.profile.uml");
        Model lib = Harness.model(resources, fixtureProfile, "c18/lib18");
        Harness.type(lib, fixtureProfile, "Animal", "kind");
        h.save(lib);

        var editor = example("c18", "phase");
        String base = "c18/phase";
        var service = coloring(editor);
        service.enable();
        editor.save();
        Model root = editor.root(base);
        Class person = type(shape(editor, base, "Person"));
        Class contract = type(shape(editor, base, "Contract"));
        Class child = type(shape(editor, base, "Child"));
        Class adult = type(shape(editor, base, "Adult"));

        editor.edit("Person is a relator", () -> Harness.setNatures(person, "RELATOR"));
        same(GREEN, shown(shape(editor, base, "Person")), "The ancestor is recolored");
        same(LIGHT_GREEN, shown(shape(editor, base, "Adult")), "Its descendants are recolored");
        check(editor.part.isDirty(), "The notation is dirty");
        consistent(editor, base);

        editor.edit("Person is a category", () -> restereotype(person, "category"));
        same(ClassColors.GRAY, shown(shape(editor, base, "Person")), "A category without natures is gray");
        same(ClassColors.GRAY, shown(shape(editor, base, "Teenager")), "Phases without an ultimate sortal are gray");
        consistent(editor, base);

        editor.edit("Child is a contract", () -> child.getGeneralizations().get(0).setGeneral(contract));
        same(LIGHT_GREEN, shown(shape(editor, base, "Child")), "Retargeting a generalization recolors");
        Generalization[] removed = new Generalization[1];
        editor.edit("Adult stands alone", () -> {
            removed[0] = adult.getGeneralizations().get(0);
            removed[0].destroy();
        });
        same(ClassColors.GRAY, shown(shape(editor, base, "Adult")), "Removing a generalization recolors");
        editor.edit("Adult is a contract", () -> adult.createGeneralization(contract));
        same(LIGHT_GREEN, shown(shape(editor, base, "Adult")), "Adding a generalization recolors");
        consistent(editor, base);

        // A cycle: the resolver stops, and coloring follows it without failing.
        editor.edit("Cycle", () -> contract.createGeneralization(adult));
        consistent(editor, base);

        // An unsaved edit to a referenced model in the same editor.
        Model libInEditor = (Model) editor.modelSet.getResource(Harness.uri("c18/lib18.uml"), true).getContents().get(0);
        Class animal = (Class) libInEditor.getOwnedType("Animal");
        Shape petShape;
        Class[] pet = new Class[1];
        editor.edit("A pet", () -> {
            pet[0] = root.createOwnedClass("Pet", false);
            pet[0].applyStereotype(profile(root).getOwnedStereotype("role"));
            pet[0].createGeneralization(animal);
            duplicate(shape(editor, base, "Child"), pet[0]);
        });
        petShape = shape(editor, base, "Pet");
        same(LIGHT_PINK, shown(petShape), "A role under the external kind is light pink");
        try (var confirm = h.answer("Enable Write")) {
            editor.edit("Animal is a quantity... of relators", () -> Harness.setNatures(animal, "RELATOR"));
        }
        same(LIGHT_GREEN, shown(petShape), "An unsaved edit of the referenced model recolors the descendant");
        consistent(editor, base);
    }

    @AcceptanceTests.Test("AT-19")
    void at19SeveralShapesClosedTabsAndReopening() throws Exception {
        var editor = example("c19", "phase");
        String base = "c19/phase";
        var service = coloring(editor);
        service.enable();
        Shape person = shape(editor, base, "Person");
        Shape[] copies = new Shape[2];
        editor.edit("Two more Person shapes", () -> {
            copies[0] = duplicate(person, type(person));
            copies[1] = duplicate(person, type(person));
        });
        same(3, shapes(editor, base).get("Person").size(), "Three shapes of Person");
        for (Shape shape : shapes(editor, base).get("Person")) {
            same(PINK, shown(shape), "New shapes are colored and agree");
        }
        Diagram diagram = diagram(editor, base);
        var pages = editor.services.getService(org.eclipse.papyrus.infra.core.sashwindows.di.service.IPageManager.class);
        pages.closePage(diagram);
        h.spin();
        Class personClass = type(person);
        editor.edit("Person is a relator", () -> Harness.setNatures(personClass, "RELATOR"));
        for (Shape shape : shapes(editor, base).get("Person")) {
            same(GREEN, shown(shape), "Shapes in a closed tab are recolored too");
        }
        editor.save();
        editor.close();

        editor = h.open(base);
        h.spin();
        check(!editor.part.isDirty(), "Reopening a model with up-to-date fills leaves it clean");
        check(!editor.domain.getCommandStack().canUndo(), "Nothing was written");
        for (Shape shape : shapes(editor, base).get("Person")) {
            same(GREEN, shown(shape), "Saved colors survive reopening");
        }
        showDiagram(editor, base);
        rendered(editor, shapes(editor, base).get("Person").get(2), GREEN);
    }

    @AcceptanceTests.Test("AT-20")
    void at20GraysWhiteAndCommonTones() throws Exception {
        var editor = example("c20", "subkind");
        String base = "c20/subkind";
        var service = coloring(editor);
        service.enable();
        var names = new ArrayList<>(shapes(editor, base).keySet());
        Class empty = type(shape(editor, base, "Organization"));
        Class common = type(shape(editor, base, "Choir"));
        Class mixed = type(shape(editor, base, "Wine"));
        Class both = type(shape(editor, base, "Contract"));
        Class abstraction = type(shape(editor, base, "Ability"));
        editor.edit("Recast", () -> {
            restereotype(empty, "category");
            restereotype(common, "category");
            Harness.setNatures(common, "FUNCTIONAL_COMPLEX", "COLLECTIVE");
            restereotype(mixed, "mixin");
            Harness.setNatures(mixed, "FUNCTIONAL_COMPLEX", "RELATOR");
            restereotype(both, "kind", "role");
            restereotype(abstraction, "abstract");
        });
        same(ClassColors.GRAY, shown(shape(editor, base, "Organization")), "Empty effective natures: gray");
        same(LIGHT_PINK, shown(shape(editor, base, "Choir")), "Mixed same-color natures: the common tone");
        same(ClassColors.GRAY, shown(shape(editor, base, "Wine")), "Mixed different-color natures: gray");
        same(ClassColors.GRAY, shown(shape(editor, base, "Contract")), "Two class stereotypes: gray");
        same(WHITE, shown(shape(editor, base, "Ability")), "ABSTRACT: white");
        // White is the notation default: it must hold against a stylesheet too.
        Diagram diagram = diagram(editor, base);
        editor.edit("Red stylesheet", () -> {
            EmbeddedStyleSheet sheet = StylesheetsFactory.eINSTANCE.createEmbeddedStyleSheet();
            sheet.setContent("Class { fillColor: red; }");
            diagram.eResource().getContents().add(sheet);
            EObjectListValueStyle style = NotationFactory.eINSTANCE.createEObjectListValueStyle();
            style.setName(CSSStyles.CSS_DIAGRAM_STYLESHEETS_KEY);
            style.getEObjectListValue().add(sheet);
            diagram.getStyles().add(style);
        });
        h.spin();
        same(WHITE, shown(shape(editor, base, "Ability")), "White wins over the stylesheet");
        same(ClassColors.GRAY, shown(shape(editor, base, "Organization")), "Gray wins over the stylesheet");
        rendered(editor, shape(editor, base, "Ability"), WHITE);
        consistent(editor, base);
        notes.add("shapes: " + names);
    }

    @AcceptanceTests.Test("AT-21")
    void at21UndoRedoTogether() throws Exception {
        var editor = example("c21", "phase");
        String base = "c21/phase";
        var service = coloring(editor);
        service.enable();
        Class person = type(shape(editor, base, "Person"));
        int depth = undoDepth(editor);
        int triggers = service.triggerCommands();
        editor.edit("Person is a relator", () -> Harness.setNatures(person, "RELATOR"));
        same(depth + 1, undoDepth(editor), "One undo entry for the edit and its fills");
        same(triggers + 1, service.triggerCommands(), "One recoloring, no repaint loop");
        same(GREEN, shown(shape(editor, base, "Person")), "Recolored");
        Command undo = editor.domain.getCommandStack().getUndoCommand();
        same("Person is a relator", undo == null ? null : undo.getLabel(), "The entry is the modeler's edit");
        editor.domain.getCommandStack().undo();
        h.spin();
        same(List.of(), stored(person), "Undo restores the semantics");
        same(PINK, shown(shape(editor, base, "Person")), "and the fill");
        same(LIGHT_PINK, shown(shape(editor, base, "Adult")), "and the descendants' fills");
        same(depth, undoDepth(editor), "No extra undo entry");
        editor.domain.getCommandStack().redo();
        h.spin();
        same(GREEN, shown(shape(editor, base, "Person")), "Redo restores the fill");
        same(LIGHT_GREEN, shown(shape(editor, base, "Adult")), "and the descendants' fills");
        same(triggers + 1, service.triggerCommands(), "Undo and redo do not recolor again");
        consistent(editor, base);
    }

    @AcceptanceTests.Test("AT-22")
    void at22DisableRemovalAndValidation() throws Exception {
        var editor = example("c22", "phase");
        String base = "c22/phase";
        var service = coloring(editor);
        service.enable();
        editor.save();
        Class person = type(shape(editor, base, "Person"));

        // Validation with coloring enabled.
        int depth = undoDepth(editor);
        int triggers = service.triggerCommands();
        h.validateModel(editor.root(base));
        check(!editor.part.isDirty(), "Validation does not dirty the notation");
        same(depth, undoDepth(editor), "Validation adds no undo entry");
        same(triggers, service.triggerCommands(), "Validation does not repaint");

        // Removing the last class stereotype keeps the fill.
        Class child = type(shape(editor, base, "Child"));
        editor.edit("Child loses its stereotype", () -> restereotype(child));
        same(LIGHT_PINK, shown(shape(editor, base, "Child")), "The fill stays");

        // Disabling keeps fills and stops updates.
        executeCommand("org.example.ontouml.coloring.disable");
        check(!service.isEnabled(), "Disabled through the OntoUML menu command");
        same(PINK, shown(shape(editor, base, "Person")), "Fills are retained");
        editor.edit("Person is a relator", () -> Harness.setNatures(person, "RELATOR"));
        same(PINK, shown(shape(editor, base, "Person")), "No more updates");
    }

    @AcceptanceTests.Test("AT-23")
    void at23ApplyWithUnloadedReadOnlyAndUnrelatedDiagrams() throws Exception {
        // A model with two controlled sub-models, each with its own diagram, and an unrelated model.
        for (String name : List.of("phase", "role")) {
            for (String extension : List.of(".uml", ".notation")) {
                h.copy("examples/spec/" + name + extension, "c23/" + name + extension);
            }
        }
        uncolored("c23/phase.notation");
        uncolored("c23/role.notation");
        for (String extension : List.of(".uml", ".di", ".notation")) {
            h.copy("examples/spec/kind" + extension, "c23u/kind" + extension);
        }
        // The main model nests both examples by cross-resource containment, as Papyrus's Control does,
        // and applies the profile with the same application the examples use.
        String phase = new String(h.bytes("c23/phase.uml"), StandardCharsets.UTF_8);
        var application = java.util.regex.Pattern.compile("<profileApplication[\\s\\S]*?</profileApplication>")
                .matcher(phase);
        check(application.find(), "The example's profile application");
        String main = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<uml:Model xmi:version=\"20131001\" xmlns:xmi=\"http://www.omg.org/spec/XMI/20131001\""
                + " xmlns:ecore=\"http://www.eclipse.org/emf/2002/Ecore\""
                + " xmlns:uml=\"http://www.eclipse.org/uml2/5.0.0/UML\" xmi:id=\"_main\" name=\"main\">\n"
                + "  <packagedElement xmi:type=\"uml:Model\" href=\"phase.uml#_phase\"/>\n"
                + "  <packagedElement xmi:type=\"uml:Model\" href=\"role.uml#_role\"/>\n  "
                + application.group().replace("xmi:id=\"_phase.", "xmi:id=\"_main.") + "\n</uml:Model>\n";
        h.write("c23/main.uml", main.getBytes(StandardCharsets.UTF_8));
        h.papyrusFiles("c23/main");
        ResourceAttributes attributes = h.file("c23/role.notation").getResourceAttributes();
        attributes.setReadOnly(true);
        h.file("c23/role.notation").setResourceAttributes(attributes);
        try {
            var editor = h.open("c23/main");
            var service = coloring(editor);
            var unrelated = editor.modelSet.getResource(Harness.uri("c23u/kind.notation"), true);
            Map<String, Integer> unrelatedFills = new LinkedHashMap<>();
            unrelated.getAllContents().forEachRemaining(object -> {
                if (object instanceof Shape shape) {
                    unrelatedFills.put(EcoreUtil.getURI(shape).fragment(), shape.getFillColor());
                }
            });
            boolean phaseLoaded = editor.modelSet.getResource(Harness.uri("c23/phase.notation"), false) != null;
            notes.add("controlled notation loaded on opening: " + phaseLoaded);
            // An unloaded diagram resource of the model, as after Papyrus unloads a controlled part.
            Resource phaseNotation = editor.modelSet.getResource(Harness.uri("c23/phase.notation"), false);
            if (phaseNotation != null) {
                org.eclipse.papyrus.infra.emf.gmf.util.GMFUnsafe.write(editor.domain, () -> {
                    phaseNotation.unload();
                    editor.modelSet.getResources().remove(phaseNotation);
                });
            }
            check(editor.modelSet.getResource(Harness.uri("c23/phase.notation"), false) == null,
                    "The controlled sub-model's diagram is not loaded");
            service.enable();
            var report = service.applyToExistingDiagrams();
            check(report.painted() >= 4, "Apply paints the unloaded diagram's shapes: " + report);
            check(editor.modelSet.getResource(Harness.uri("c23/phase.notation"), false) != null,
                    "Apply loads the controlled sub-model's diagram");
            consistent(editor, "c23/phase");
            same(PINK, shown(shape(editor, "c23/phase", "Person")), "The controlled diagram is colored");
            check(report.skipped().stream().anyMatch(uri -> uri.endsWith("c23/role.notation")),
                    "The read-only diagram is reported: " + report);
            Shape employee = shape(editor, "c23/role", "Employee");
            check(!LIGHT_PINK.equals(shown(employee)), "The read-only diagram is not changed");
            Map<String, Integer> unrelatedAfter = new LinkedHashMap<>();
            unrelated.getAllContents().forEachRemaining(object -> {
                if (object instanceof Shape shape) {
                    unrelatedAfter.put(EcoreUtil.getURI(shape).fragment(), shape.getFillColor());
                }
            });
            same(unrelatedFills, unrelatedAfter, "The unrelated diagram is unchanged");
            notes.add(report.message());
        } finally {
            attributes.setReadOnly(false);
            h.file("c23/role.notation").setResourceAttributes(attributes);
        }
    }

    @AcceptanceTests.Test("AT-24")
    void at24ConstraintSelectionAndResolutionFailure() throws Exception {
        var editor = example("c24", "phase");
        String base = "c24/phase";
        var service = coloring(editor);
        service.enable();
        var before = new LinkedHashMap<String, Rgb>();
        shapes(editor, base).forEach((name, list) -> before.put(name, shown(list.get(0))));
        var descriptor = ConstraintRegistry.getInstance()
                .getDescriptor("org.example.ontouml.validation.papyrus.sortalMustSpecializeUltimateSortal");
        try {
            EMFModelValidationPreferences.setConstraintDisabled(descriptor.getId(), true);
            descriptor.setEnabled(false);
            service.applyToExistingDiagrams();
            var after = new LinkedHashMap<String, Rgb>();
            shapes(editor, base).forEach((name, list) -> after.put(name, shown(list.get(0))));
            same(before, after, "Constraint selection does not change colors");
        } finally {
            EMFModelValidationPreferences.setConstraintDisabled(descriptor.getId(), false);
            descriptor.setEnabled(true);
        }
        Class adult = type(shape(editor, base, "Adult"));
        Rgb adultBefore = shown(shape(editor, base, "Adult"));
        editor.edit("Adult specializes a missing class", () -> {
            Class missing = UMLFactory.eINSTANCE.createClass();
            ((InternalEObject) missing).eSetProxyURI(Harness.uri("c24/missing.uml").appendFragment("_gone"));
            adult.getGeneralizations().get(0).setGeneral(missing);
        });
        h.spin();
        same(adultBefore, shown(shape(editor, base, "Adult")), "A resolution failure keeps the fill, not gray");
        var report = service.lastReport();
        check(report != null && report.failures().stream().anyMatch(failure -> failure.contains("Adult")),
                "The coloring failure is reported: " + report);
        notes.add("failure: " + report.failures());
    }

    @AcceptanceTests.Test("AT-25")
    void at25ReferencedAncestorChangedElsewhere() throws Exception {
        var resources = Harness.fixtures();
        Profile fixtureProfile = Harness.profile(resources, "OntoUML.profile.uml");
        Model lib = Harness.model(resources, fixtureProfile, "c25/lib25");
        Harness.type(lib, fixtureProfile, "Vehicle", "kind");
        h.save(lib);
        var editor = example("c25", "kind");
        String base = "c25/kind";
        Class car = type(shape(editor, base, "Car"));
        Class vehicle = (Class) ((Model) editor.modelSet.getResource(Harness.uri("c25/lib25.uml"), true).getContents()
                .get(0)).getOwnedType("Vehicle");
        editor.edit("Car is a role of Vehicle", () -> {
            restereotype(car, "role");
            car.createGeneralization(vehicle);
        });
        coloring(editor).enable();
        same(LIGHT_PINK, shown(shape(editor, base, "Car")), "Car inherits the functional complex");
        editor.save();
        editor.close();

        var libEditor = h.open("c25/lib25");
        Class vehicleThere = (Class) libEditor.root("c25/lib25").getOwnedType("Vehicle");
        libEditor.edit("Vehicle is a relator", () -> Harness.setNatures(vehicleThere, "RELATOR"));
        libEditor.save();
        libEditor.close();

        editor = h.open(base);
        h.spin();
        h.spin();
        same(LIGHT_GREEN, shown(shape(editor, base, "Car")), "The out-of-date fill is reconciled on opening");
        check(!editor.domain.getCommandStack().canUndo(), "Without an undo entry");
        var report = coloring(editor).lastReport();
        check(editor.part.isDirty(), "The notation is marked dirty; report " + report + ", reconciled "
                + coloring(editor).reconciled() + ", stack save needed "
                + ((org.eclipse.emf.common.command.BasicCommandStack) editor.domain.getCommandStack()).isSaveNeeded());
        check(report != null && report.painted() == 1 && report.message().contains("updated"),
                "The status line reports the update: " + report);
        editor.save();
        check(!editor.part.isDirty(), "Saving clears it");
        editor.close();
        editor = h.open(base);
        h.spin();
        check(!editor.part.isDirty(), "Reconciled once: reopening again writes nothing");
        notes.add(report.message());
    }

    @AcceptanceTests.Test("AT-26b")
    void at26bDistributedExamplesAreColoredAndUpToDate() throws Exception {
        // docs/examples shows these diagrams: they must be what the coloring feature itself computes.
        var names = new ArrayList<String>();
        try (var files = java.nio.file.Files.list(h.repo.resolve("examples/spec"))) {
            files.map(path -> path.getFileName().toString()).filter(name -> name.endsWith(".di"))
                    .map(name -> name.substring(0, name.length() - 3)).sorted().forEach(names::add);
        }
        check(names.size() >= 44, "All example figures: " + names);
        for (String name : names) {
            for (String extension : List.of(".uml", ".di", ".notation")) {
                h.copy("examples/spec/" + name + extension, "c26b/" + name + extension);
            }
            var editor = h.open("c26b/" + name);
            h.spin();
            check(coloring(editor).isEnabled(), name + " is drawn with coloring enabled");
            check(!editor.part.isDirty(), name + " opens clean: its fills are up to date");
            consistent(editor, "c26b/" + name);
            editor.close();
        }
        notes.add(names.size() + " examples checked");
    }

    @AcceptanceTests.Test("AT-26")
    void at26SettingPersistsAndUndoRestores() throws Exception {
        var editor = example("c26", "phase");
        String base = "c26/phase";
        String uml = semantics(base + ".uml");
        var service = coloring(editor);
        var before = new LinkedHashMap<String, Rgb>();
        shapes(editor, base).forEach((name, list) -> before.put(name, shown(list.get(0))));
        service.enable();
        check(service.isEnabled(), "Enabled");
        editor.domain.getCommandStack().undo();
        h.spin();
        check(!service.isEnabled(), "Undoing the enablement disables coloring");
        var undone = new LinkedHashMap<String, Rgb>();
        shapes(editor, base).forEach((name, list) -> undone.put(name, shown(list.get(0))));
        same(before, undone, "Undoing the enablement restores the previous fills");
        service.enable();
        editor.save();
        same(uml, semantics(base + ".uml"), "Enabling does not change the semantic file");
        check(new String(h.bytes(base + ".notation"), StandardCharsets.UTF_8).contains(ColoringService.SETTING),
                "The setting is stored in the .notation file");
        editor.close();

        editor = h.open(base);
        h.spin();
        check(coloring(editor).isEnabled(), "Still enabled after reopening");
        check(!editor.part.isDirty(), "and clean");
        editor.close();

        // A copy elsewhere, as when the model is shared: the setting travels with the notation.
        for (String extension : List.of(".uml", ".di", ".notation")) {
            h.write("c26copy/phase" + extension, h.bytes(base + extension));
        }
        var copy = h.open("c26copy/phase");
        h.spin();
        check(coloring(copy).isEnabled(), "The copy is still enabled");
        check(!copy.part.isDirty(), "and clean");
        same(PINK, shown(shape(copy, "c26copy/phase", "Person")), "with its colors");
    }
}
