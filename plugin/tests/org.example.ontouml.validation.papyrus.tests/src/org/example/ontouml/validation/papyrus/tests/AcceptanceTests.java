package org.example.ontouml.validation.papyrus.tests;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.eclipse.core.resources.IMarker;
import org.eclipse.core.runtime.Platform;
import org.eclipse.emf.common.command.Command;
import org.eclipse.emf.ecore.EAttribute;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EReference;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.validation.preferences.EMFModelValidationPreferences;
import org.eclipse.emf.validation.service.ConstraintRegistry;
import org.eclipse.jface.dialogs.ProgressMonitorDialog;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.papyrus.infra.emf.gmf.command.GMFtoEMFCommandWrapper;
import org.eclipse.papyrus.infra.emf.utils.EMFHelper;
import org.eclipse.papyrus.infra.services.controlmode.ControlModeManager;
import org.eclipse.papyrus.infra.services.controlmode.ControlModeRequest;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.IViewPart;
import org.eclipse.ui.ide.IDE;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.Element;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.Package;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.UMLPackage;
import org.eclipse.uml2.uml.util.UMLUtil;
import org.example.ontouml.validation.core.ElementLabels;
import org.example.ontouml.validation.core.Finding;
import org.example.ontouml.validation.core.PublicationScope;
import org.example.ontouml.validation.core.Rule;
import org.example.ontouml.validation.core.RuleInventory;
import org.example.ontouml.validation.core.RuleSet;
import org.example.ontouml.validation.core.RuleSource;
import org.example.ontouml.validation.core.ValidationEngine;
import org.example.ontouml.validation.papyrus.ValidationProbe;

/**
 * The acceptance tests of docs/PAPYRUS_VALIDATION_PLUGIN.md §10 (AT-01 to AT-15), run in Papyrus
 * Desktop with the feature installed from its update site. Each test drives the real editor and the
 * commands behind Validation > Validate model / Validate subtree, and reads the workspace markers.
 */
final class AcceptanceTests implements Suite {
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.METHOD)
    @interface Test {
        String value();
    }

    private static final String PROFILE = "OntoUML.profile.uml";
    private static final String FAILURE = RuleInventory.EXECUTION_FAILURE_ID;
    private static final String DESCRIPTOR_PREFIX = "org.example.ontouml.validation.papyrus.";

    private final Harness h;
    private RuleSet rules;
    private final List<String> notes = new ArrayList<>();

    AcceptanceTests(Harness harness) {
        this.h = harness;
    }

    @Override
    public void setUp() throws Exception {
        rules = RuleSet.load(RuleSource.bundled());
        h.ruleIds.addAll(rules.inventory().ids());
        h.ruleIds.add(FAILURE);
        h.copy("examples/" + PROFILE, PROFILE);
        for (String name : List.of("valid", "invalid")) {
            h.copy("examples/" + name + ".uml", name + ".uml");
            h.papyrusFiles(name);
        }
    }

    @Override
    public void tearDown() {
        h.closeAll();
    }

    /** Observations to keep in the report (spike results), cleared after each test. */
    @Override
    public String notes() {
        String text = notes.isEmpty() ? "" : "\n    note: " + String.join("\n    note: ", notes);
        notes.clear();
        return text;
    }

    // ------------------------------------------------------------------------------------------
    // Assertions and comparisons
    // ------------------------------------------------------------------------------------------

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

    /** A copy of a distributed example under a new name, with its Papyrus files. */
    private void example(String example, String base) throws Exception {
        h.copy("examples/" + example + ".uml", base + ".uml");
        h.papyrusFiles(base);
    }

    /** A finding as the CLI prints it: "ENGINE rule [label] message". */
    private String line(String ruleId, EObject target, String message) {
        Rule rule = rules.inventory().rule(ruleId);
        return (rule == null ? "?" : rule.engine().name()) + " " + ruleId + " [" + ElementLabels.label(target) + "] "
                + message;
    }

    /** The OntoUML markers of a file, as CLI lines, sorted (a multiset). */
    private List<String> markerLines(Harness.Editor editor, String file) throws Exception {
        var lines = new ArrayList<String>();
        for (Harness.Marker marker : h.ontoUml(file)) {
            if (marker.rule().equals(FAILURE)) {
                lines.add("FAILURE " + marker.message());
                continue;
            }
            EObject target = editor.resolve(marker.uri());
            check(target != null, "Marker target does not resolve: " + marker.uri() + " " + marker.message());
            String message = marker.message().substring(marker.rule().length() + 2);
            String participants = ElementLabels.participants(target);
            if (participants != null) {
                String suffix = " [" + participants + "]";
                check(message.endsWith(suffix), "Message must name the participants: " + marker.message());
                message = message.substring(0, message.length() - suffix.length());
            }
            lines.add(line(marker.rule(), target, message));
        }
        lines.sort(null);
        return lines;
    }

    /**
     * What the headless engine (the CLI's) reports for a saved model, restricted to the model's own
     * tree: read in a fresh resource set, not the editor's.
     */
    private List<String> engineLines(String file) throws Exception {
        Resource resource = new ResourceSetImpl().getResource(Harness.uri(file), true);
        var evaluation = ValidationEngine.evaluate(resource, rules, id -> true, ValidationEngine.Progress.NONE);
        EObject root = resource.getContents().get(0);
        var lines = new ArrayList<String>();
        for (Finding finding : PublicationScope.select(evaluation.findings(), root)) {
            lines.add(line(finding.ruleId(), finding.target(), finding.message()));
        }
        lines.sort(null);
        return lines;
    }

    private void noDuplicates(String file) throws Exception {
        var seen = new HashSet<String>();
        for (Harness.Marker marker : h.markers(file)) {
            check(seen.add(marker.uri() + "|" + marker.message()), "Duplicated marker: " + marker.message());
        }
    }

    private static List<Class> stereotyped(Package owner, String stereotype) {
        var classes = new ArrayList<Class>();
        for (var contents = owner.eAllContents(); contents.hasNext();) {
            if (contents.next() instanceof Class type && type.getAppliedStereotypes().stream()
                    .anyMatch(applied -> applied.getName().equals(stereotype))) {
                classes.add(type);
            }
        }
        return classes;
    }

    private static Profile appliedProfile(Package pkg) {
        return pkg.getAppliedProfiles().stream().filter(profile -> profile.getName().equals("OntoUML")).findFirst()
                .orElseThrow();
    }

    private static String uri(EObject object) {
        return EcoreUtil.getURI(object).toString();
    }

    private List<Harness.Marker> on(String file, EObject target) throws Exception {
        String uri = uri(target);
        return h.ontoUml(file).stream().filter(marker -> uri.equals(marker.uri())).toList();
    }

    private Harness.Marker failureMarker(String file) throws Exception {
        var markers = h.ontoUml(file);
        same(1, markers.size(), "Exactly one OntoUML diagnostic, the execution failure, in " + file + ": "
                + markers.stream().map(Harness.Marker::message).toList());
        Harness.Marker marker = markers.get(0);
        same(FAILURE, marker.rule(), "The diagnostic is the execution failure");
        same(IMarker.SEVERITY_ERROR, marker.severity(), "An execution failure is an error, never presented as success");
        check(marker.message().contains("OntoUML validation could not run"), marker.message());
        return marker;
    }

    /** A content fingerprint of a resource that reads the model without serializing or notifying. */
    static String fingerprint(Resource resource) {
        var text = new StringBuilder();
        for (var contents = resource.getAllContents(); contents.hasNext();) {
            EObject object = contents.next();
            text.append(object.eClass().getName()).append(' ').append(resource.getURIFragment(object)).append('{');
            for (var feature : object.eClass().getEAllStructuralFeatures()) {
                if (feature.isDerived() || feature.isTransient() || !object.eIsSet(feature)) {
                    continue;
                }
                text.append(feature.getName()).append('=');
                Object value = object.eGet(feature, false);
                if (feature instanceof EReference) {
                    var values = feature.isMany() ? (List<?>) value : List.of(value);
                    text.append(values.stream().map(v -> v instanceof EObject e ? EcoreUtil.getURI(e).toString() : "?")
                            .toList());
                } else if (feature instanceof EAttribute) {
                    text.append(value);
                }
                text.append(';');
            }
            text.append("}\n");
        }
        return text.toString();
    }

    private Map<String, byte[]> files(String base) throws Exception {
        var files = new TreeMap<String, byte[]>();
        for (String extension : List.of(".uml", ".di", ".notation")) {
            if (h.file(base + extension).exists()) {
                files.put(base + extension, h.bytes(base + extension));
            }
        }
        return files;
    }

    private void sameFiles(Map<String, byte[]> before, String base, String message) throws Exception {
        var after = files(base);
        same(before.keySet(), after.keySet(), message);
        for (String name : before.keySet()) {
            check(java.util.Arrays.equals(before.get(name), after.get(name)), message + ": " + name + " changed on disk");
        }
    }

    private static Map<Long, String> snapshot(List<Harness.Marker> markers) {
        var snapshot = new TreeMap<Long, String>();
        for (Harness.Marker marker : markers) {
            snapshot.put(marker.marker().getId(), marker.uri() + "|" + marker.message());
        }
        return snapshot;
    }

    // ------------------------------------------------------------------------------------------
    // AT-01 .. AT-15
    // ------------------------------------------------------------------------------------------

    @Test("AT-01")
    void at01ValidModelHasNoOntoUmlErrors() throws Exception {
        var editor = h.open("valid");
        h.validateModel(editor.root());
        same(List.of(), h.ontoUml("valid.uml").stream().map(Harness.Marker::message).toList(), "OntoUML findings");
        var run = ValidationProbe.lastRun();
        check(run != null && run.failure() == null, "The OntoUML rules ran: " + run);
        same(rules.inventory().ids().size(), run.evaluatedRules().size(), "Every rule was evaluated");
        for (Harness.Marker marker : h.markers("valid.uml")) {
            check(!marker.message().contains("restrictedTo"), "No multiplicity problem on restrictedTo: " + marker.message());
            notes.add("native UML marker on valid.uml: " + marker.message());
        }
        noDuplicates("valid.uml");
    }

    @Test("AT-02")
    void at02InvalidModelMatchesTheCli() throws Exception {
        var editor = h.open("invalid");
        h.validateModel(editor.root());
        var expected = Files.readAllLines(h.repo.resolve("target/plugin/test/cli-invalid.txt"), StandardCharsets.UTF_8)
                .stream().filter(line -> line.startsWith("OCL ") || line.startsWith("EVL ")).sorted().toList();
        check(!expected.isEmpty(), "The CLI baseline has findings");
        var actual = markerLines(editor, "invalid.uml");
        if (!expected.equals(actual)) {
            var missing = new ArrayList<>(expected);
            actual.forEach(missing::remove);
            var extra = new ArrayList<>(actual);
            expected.forEach(extra::remove);
            throw new AssertionError("Papyrus and CLI findings differ.\n  missing: " + missing + "\n  extra: " + extra);
        }
        noDuplicates("invalid.uml");
        notes.add(actual.size() + " OntoUML markers, " + (h.markers("invalid.uml").size() - actual.size())
                + " native UML markers");
    }

    @Test("AT-03")
    void at03UnsavedViolationIsReportedAndFilesUnchanged() throws Exception {
        example("valid", "at03");
        var editor = h.open("at03");
        var before = files("at03");
        Model root = editor.root();
        Profile profile = appliedProfile(root);
        Class[] orphan = new Class[1];
        editor.edit("Add role", () -> orphan[0] = Harness.type(root, profile, "Orphan", "role"));
        h.validateModel(root);
        check(!on("at03.uml", orphan[0]).isEmpty(), "The unsaved orphan role is reported: " + h.ontoUml("at03.uml"));
        sameFiles(before, "at03", "Validation does not save");
        check(editor.part.isDirty(), "The editor stays dirty");
    }

    @Test("AT-04")
    void at04CorrectedViolationLosesItsMarker() throws Exception {
        example("valid", "at04");
        var editor = h.open("at04");
        Model root = editor.root();
        h.validateModel(root);
        var baseline = snapshot(h.markers("at04.uml")).values().stream().sorted().toList();
        Profile profile = appliedProfile(root);
        Class kind = stereotyped(root, "kind").get(0);
        Class[] orphan = new Class[1];
        editor.edit("Add role", () -> orphan[0] = Harness.type(root, profile, "Orphan", "role"));
        h.validateModel(root);
        check(!on("at04.uml", orphan[0]).isEmpty(), "The violation is reported first");
        editor.edit("Specialize", () -> orphan[0].createGeneralization(kind));
        h.validateModel(root);
        same(List.of(), on("at04.uml", orphan[0]), "No marker remains on the corrected element");
        same(baseline, snapshot(h.markers("at04.uml")).values().stream().sorted().toList(),
                "Markers are back to the baseline: no duplicate or stale marker");
        noDuplicates("at04.uml");
    }

    @Test("AT-05")
    void at05MarkersNavigateToTheOriginalElements() throws Exception {
        var editor = h.open("invalid");
        h.validateModel(editor.root());
        var kinds = new TreeMap<String, Harness.Marker>();
        int unnamed = 0;
        for (Harness.Marker marker : h.ontoUml("invalid.uml")) {
            check(marker.message().startsWith(marker.rule() + ": "), "Starts with the rule ID: " + marker.message());
            EObject target = editor.resolve(marker.uri());
            check(target instanceof Element, "Targets a UML element: " + marker.uri());
            check(target.eClass().getEPackage() == UMLPackage.eINSTANCE && UMLUtil.getStereotype(target) == null,
                    "Targets the base element, not a stereotype application (A3): " + marker.uri());
            kinds.putIfAbsent(target.eClass().getName(), marker);
            if (ElementLabels.participants(target) != null) {
                unnamed++;
            }
        }
        for (String kind : List.of("Class", "Association", "Property", "Generalization")) {
            check(kinds.containsKey(kind), "A finding on a " + kind + ": " + kinds.keySet());
        }
        check(unnamed > 0, "Some findings are on unnamed elements or generalizations");
        // Navigation: Go to on each kind of marker selects its element.
        for (var entry : kinds.entrySet()) {
            Harness.Marker marker = entry.getValue();
            EObject target = editor.resolve(marker.uri());
            IDE.gotoMarker(editor.part, marker.marker());
            h.spin();
            var selected = selectedObjects(editor);
            check(selected.contains(target), "Go to " + entry.getKey() + " marker selects " + ElementLabels.label(target)
                    + ", selection was " + selected.stream().map(ElementLabels::label).toList());
        }
        notes.add("marker kinds: " + kinds.keySet() + "; findings naming participants: " + unnamed);
    }

    private List<EObject> selectedObjects(Harness.Editor editor) {
        var selected = new ArrayList<EObject>();
        Consumer<Object> add = selection -> {
            if (selection instanceof IStructuredSelection structured) {
                for (Object item : structured.toList()) {
                    EObject object = EMFHelper.getEObject(item);
                    if (object != null) {
                        selected.add(object);
                    }
                }
            }
        };
        add.accept(Harness.page().getSelection());
        add.accept(editor.part.getSite().getSelectionProvider() == null ? null
                : editor.part.getSite().getSelectionProvider().getSelection());
        IViewPart explorer = Harness.page().findView("org.eclipse.papyrus.views.modelexplorer.modelexplorer");
        if (explorer != null && explorer.getSite().getSelectionProvider() != null) {
            add.accept(explorer.getSite().getSelectionProvider().getSelection());
        }
        return selected;
    }

    /** Section 9: markers in Problems and Model Validation, decorations in Model Explorer and a diagram. */
    @Test("AT-05b")
    void at05bMarkersAndDecorationsAreVisible() throws Exception {
        for (String extension : List.of(".uml", ".di", ".notation")) {
            h.copy("examples/spec/kind" + extension, "spec/kind" + extension);
        }
        var editor = h.open("spec/kind");
        Model root = editor.root("spec/kind");
        Class car = editor.find(root, "kind::Car", Class.class);
        var notation = editor.modelSet.getResource(Harness.uri("spec/kind.notation"), true);
        var diagram = (org.eclipse.gmf.runtime.notation.Diagram) notation.getContents().get(0);
        var pages = editor.services.getService(org.eclipse.papyrus.infra.core.sashwindows.di.service.IPageManager.class);
        if (!pages.isOpen(diagram)) {
            pages.openPage(diagram);
        }
        h.spin();
        var viewer = diagramViewer(editor);
        int before = decorationFigures(viewer);
        editor.edit("Car is two natures", () -> Harness.setNatures(car, "COLLECTIVE", "QUANTITY"));
        h.validateModel(root);
        var markers = on("kind.uml", car);
        check(!markers.isEmpty(), "A finding on Car: " + h.ontoUml("kind.uml").stream().map(Harness.Marker::message).toList());

        // Problems shows problem markers; Model Validation shows Papyrus's validation markers.
        check(markers.get(0).marker().isSubtypeOf(IMarker.PROBLEM), "A problem marker, shown in Problems");
        var markerService = editor.services
                .getService(org.eclipse.papyrus.infra.services.validation.IValidationMarkersService.class);
        check(markerService.getMarkers(car).stream().anyMatch(marker -> marker.getAttribute(IMarker.MESSAGE, "")
                .startsWith(markers.get(0).rule() + ": ")), "Model Validation lists the finding");
        Harness.page().showView("org.eclipse.ui.views.ProblemView");
        Harness.page().showView("org.eclipse.papyrus.views.validation.ModelValidationView");
        h.spin();

        // Model Explorer and diagram decorations come from Papyrus's decoration service.
        var decorations = editor.services
                .getService(org.eclipse.papyrus.infra.services.decoration.DecorationService.class)
                .getDecorations(car, false);
        check(!decorations.isEmpty(), "Car is decorated");
        check(decorations.stream().anyMatch(decoration -> decoration.getDecorationImageForME() != null),
                "Model Explorer decoration");
        h.spin();
        int after = decorationFigures(diagramViewer(editor));
        check(after > before, "The diagram shows a decoration (" + before + " -> " + after + " decoration figures)");
        notes.add("decorations: " + decorations.size() + "; diagram decoration figures " + before + " -> " + after);
    }

    private static org.eclipse.gmf.runtime.diagram.ui.parts.IDiagramGraphicalViewer diagramViewer(Harness.Editor editor)
            throws Exception {
        var container = editor.services
                .getService(org.eclipse.papyrus.infra.core.sasheditor.editor.ISashWindowsContainer.class);
        var active = container.getActiveEditor();
        var part = active == null ? null
                : active.getAdapter(org.eclipse.gmf.runtime.diagram.ui.parts.IDiagramWorkbenchPart.class);
        if (part == null && active instanceof org.eclipse.gmf.runtime.diagram.ui.parts.IDiagramWorkbenchPart direct) {
            part = direct;
        }
        check(part != null, "A diagram editor is active: " + active);
        return part.getDiagramGraphicalViewer();
    }

    private static int decorationFigures(org.eclipse.gmf.runtime.diagram.ui.parts.IDiagramGraphicalViewer viewer) {
        var root = (org.eclipse.gmf.runtime.diagram.ui.editparts.DiagramRootEditPart) viewer.getRootEditPart();
        int count = 0;
        for (String layer : List.of(org.eclipse.gmf.runtime.diagram.ui.editparts.DiagramRootEditPart.DECORATION_PRINTABLE_LAYER,
                org.eclipse.gmf.runtime.diagram.ui.editparts.DiagramRootEditPart.DECORATION_UNPRINTABLE_LAYER)) {
            var figure = root.getLayer(layer);
            count += figure == null ? 0 : figure.getChildren().size();
        }
        return count;
    }

    @Test("AT-06")
    void at06ModelWithoutOntoUmlIsLeftToUml() throws Exception {
        var resources = Harness.fixtures();
        Model model = Harness.model(resources, null, "plain");
        Class type = model.createOwnedClass("Thing", false);
        var broken = type.createOwnedAttribute("broken", null);
        broken.setUpper(1);
        broken.setLower(2);
        h.save(model);
        var before = ValidationProbe.lastRun();
        var editor = h.open("plain");
        h.validateModel(editor.root());
        same(List.of(), h.ontoUml("plain.uml").stream().map(Harness.Marker::message).toList(), "No OntoUML diagnostic");
        check(ValidationProbe.lastRun() == before, "The OntoUML rules did not run");
        check(!h.markers("plain.uml").isEmpty(), "Native UML validation still reports the broken multiplicity");
        same(0, ValidationProbe.sessionCount(), "No session is kept");
    }

    @Test("AT-07")
    void at07DisabledConstraintIsNotEvaluated() throws Exception {
        String rule = "restrictionCompatibleSpecialization";
        example("invalid", "at07");
        var editor = h.open("at07");
        h.validateModel(editor.root());
        var all = markerLines(editor, "at07.uml");
        check(all.stream().anyMatch(line -> line.contains(" " + rule + " ")), "The rule has findings when enabled");
        var descriptor = ConstraintRegistry.getInstance().getDescriptor(DESCRIPTOR_PREFIX + rule);
        check(descriptor != null, "The rule has a constraint descriptor");
        try {
            EMFModelValidationPreferences.setConstraintDisabled(descriptor.getId(), true);
            descriptor.setEnabled(false);
            h.validateModel(editor.root());
            var run = ValidationProbe.lastRun();
            check(!run.evaluatedRules().contains(rule), "The disabled rule was not evaluated");
            same(rules.inventory().ids().size() - 1, run.evaluatedRules().size(), "Every other rule was evaluated");
            var expected = all.stream().filter(line -> !line.contains(" " + rule + " ")).toList();
            same(expected, markerLines(editor, "at07.uml"), "Only the disabled rule's findings are suppressed");
        } finally {
            EMFModelValidationPreferences.setConstraintDisabled(descriptor.getId(), false);
            descriptor.setEnabled(true);
        }
        h.validateModel(editor.root());
        same(all, markerLines(editor, "at07.uml"), "Re-enabled, the rule reports again");
    }

    @Test("AT-08")
    void at08ExternalUltimateSortal() throws Exception {
        var resources = Harness.fixtures();
        Profile profile = Harness.profile(resources, PROFILE);
        Model lib = Harness.model(resources, profile, "lib08");
        Class person = Harness.type(lib, profile, "Person", "kind");
        Model app = Harness.model(resources, profile, "app08");
        Class student = Harness.type(app, profile, "Student", "role", "FUNCTIONAL_COMPLEX");
        Class visitor = Harness.type(app, profile, "Visitor", "role");
        student.createGeneralization(person);
        visitor.createGeneralization(person);
        h.save(lib, app);

        var editor = h.open("app08");
        h.validateModel(editor.root());
        same(engineLines("app08.uml"), markerLines(editor, "app08.uml"), "Agrees with the CLI (saved state)");
        same(List.of(), markerLines(editor, "app08.uml"), "An empty and an explicit compatible nature are valid");

        // An unsaved edit of the referenced model, in the same editor.
        Model libInEditor = editor.root("lib08");
        Class personInEditor = editor.find(libInEditor, "lib08::Person", Class.class);
        // Papyrus asks before it lets the editor change a referenced model; the user confirms.
        try (var confirm = h.answer("Enable Write")) {
            editor.edit("Person is a collective", () -> Harness.setNatures(personInEditor, "COLLECTIVE"));
            notes.add("Papyrus asked to enable writing to the referenced model: " + confirm.answered());
        }
        h.validateModel(editor.root());
        var withEdit = markerLines(editor, "app08.uml");
        check(withEdit.stream().anyMatch(line -> line.contains("restrictionCompatibleSpecialization")),
                "The explicit nature of Student conflicts with the edited Person: " + withEdit);
        check(withEdit.stream().noneMatch(line -> line.contains("Visitor")),
                "Visitor inherits the edited nature: " + withEdit);
        editor.save();
        same(engineLines("app08.uml"), withEdit, "Agrees with the CLI once saved");

        // An unsaved edit in another editor is not seen until it is saved and reloaded.
        var other = h.open("lib08");
        Class personElsewhere = other.find(other.root(), "lib08::Person", Class.class);
        other.edit("Person is a functional complex", () -> Harness.setNatures(personElsewhere, "FUNCTIONAL_COMPLEX"));
        h.page().activate(editor.part);
        h.validateModel(editor.root());
        same(withEdit, markerLines(editor, "app08.uml"), "The other editor's unsaved edit is not seen");
        editor.close();
        other.save();
        editor = h.open("app08");
        h.validateModel(editor.root());
        same(List.of(), markerLines(editor, "app08.uml"), "The saved edit is seen once the model is reloaded");
    }

    @Test("AT-09")
    void at09TransitiveAndCyclicReferences() throws Exception {
        var resources = Harness.fixtures();
        Profile profile = Harness.profile(resources, PROFILE);
        Model a = Harness.model(resources, profile, "a09");
        Model b = Harness.model(resources, profile, "b09");
        Model c = Harness.model(resources, profile, "c09");
        Model unrelated = Harness.model(resources, profile, "u09");
        Class bKind = Harness.type(b, profile, "BKind", "kind");
        Class cKind = Harness.type(c, profile, "CKind", "kind");
        Class aKind = Harness.type(a, profile, "AKind", "kind");
        Harness.type(a, profile, "ARole", "role").createGeneralization(bKind);
        Harness.type(b, profile, "BRole", "role").createGeneralization(cKind);
        Harness.type(c, profile, "CRole", "role").createGeneralization(aKind);
        Harness.type(a, profile, "AOrphan", "role");
        Harness.type(b, profile, "BOrphan", "role");
        Harness.type(c, profile, "COrphan", "role");
        Harness.type(unrelated, profile, "UOrphan", "role");
        h.save(a, b, c, unrelated);

        var editor = h.open("a09");
        editor.modelSet.getResource(Harness.uri("u09.uml"), true);
        h.validateModel(editor.root());
        var lines = markerLines(editor, "a09.uml");
        check(!lines.isEmpty() && lines.stream().allMatch(line -> line.contains("[a09::AOrphan]")),
                "Only the validated model's own violation is reported: " + lines);
        same(engineLines("a09.uml"), lines, "Agrees with the CLI");
        same(lines.size(), new HashSet<>(lines).size(), "Each finding once");
        for (String file : List.of("b09.uml", "c09.uml", "u09.uml")) {
            same(List.of(), h.markers(file).stream().map(Harness.Marker::message).toList(), "No marker in " + file);
        }
        noDuplicates("a09.uml");
    }

    @Test("AT-10")
    void at10SubtreeWithExternalDependencies() throws Exception {
        var resources = Harness.fixtures();
        Profile profile = Harness.profile(resources, PROFILE);
        Model external = Harness.model(resources, profile, "ext10");
        Class person = Harness.type(external, profile, "Person", "kind");
        Model model = Harness.model(resources, profile, "sub10");
        Package first = model.createNestedPackage("First");
        Package second = model.createNestedPackage("Second");
        Harness.type(first, profile, "Student", "role").createGeneralization(person);
        Harness.type(first, profile, "FirstOrphan", "role");
        Harness.type(second, profile, "SecondOrphan", "role");
        h.save(external, model);

        var editor = h.open("sub10");
        Model root = editor.root();
        Package firstInEditor = editor.find(root, "sub10::First", Package.class);
        Class firstOrphan = editor.find(root, "sub10::First::FirstOrphan", Class.class);
        Class secondOrphan = editor.find(root, "sub10::Second::SecondOrphan", Class.class);
        Class personInEditor = (Class) ((Class) firstInEditor.getOwnedType("Student")).getGeneralizations().get(0).getGeneral();
        h.validateModel(root);
        check(!on("sub10.uml", firstOrphan).isEmpty() && !on("sub10.uml", secondOrphan).isEmpty(), "Both orphans reported");
        var outside = snapshot(on("sub10.uml", secondOrphan));
        editor.edit("Specialize", () -> firstOrphan.createGeneralization(personInEditor));
        h.validateSubtree(firstInEditor);
        same(List.of(), on("sub10.uml", firstOrphan), "The subtree's corrected element has no marker");
        same(outside, snapshot(on("sub10.uml", secondOrphan)), "Markers outside the subtree are untouched");
        same(List.of(), markerLines(editor, "sub10.uml").stream()
                .filter(line -> line.contains("Student")).toList(), "The external ultimate sortal was read");
        same(List.of(), h.markers("ext10.uml").stream().map(Harness.Marker::message).toList(), "No marker in ext10.uml");
    }

    @Test("AT-11")
    void at11CancellationAndEngineFailure() throws Exception {
        example("invalid", "at11");
        var editor = h.open("at11");
        Model root = editor.root();
        h.validateModel(root);
        var before = snapshot(h.markers("at11.uml"));
        check(!before.isEmpty(), "Markers to keep");
        Profile profile = appliedProfile(root);
        Class[] orphan = new Class[1];
        editor.edit("Add role", () -> orphan[0] = Harness.type(root, profile, "LateOrphan", "role"));

        // Cancel from the progress dialog, as the Cancel button does.
        AtomicBoolean cancelled = new AtomicBoolean();
        AtomicBoolean pressed = new AtomicBoolean();
        Runnable canceller = new Runnable() {
            @Override
            public void run() {
                if (cancelled.get()) {
                    return;
                }
                for (Shell shell : h.display.getShells()) {
                    if (shell.getData() instanceof ProgressMonitorDialog dialog && shell.isVisible()) {
                        dialog.getProgressMonitor().setCanceled(true);
                        cancelled.set(true);
                        pressed.set(true);
                        return;
                    }
                }
                h.display.timerExec(5, this);
            }
        };
        h.display.timerExec(5, canceller);
        h.validateModel(root);
        cancelled.set(true);
        check(pressed.get(), "The validation was cancelled from its progress dialog");
        check(on("at11.uml", orphan[0]).isEmpty(), "The cancelled validation published nothing");
        same(before, snapshot(h.markers("at11.uml")), "Cancelling leaves all previous markers unchanged");
        notes.add("after cancel, session held: " + ValidationProbe.holdsSession(editor.domain));
        h.validateModel(root);
        check(!on("at11.uml", orphan[0]).isEmpty(), "The next validation runs normally");
        check(!ValidationProbe.holdsSession(editor.domain), "Released by the next validation");

        // A rule-engine defect: one execution-failure diagnostic and no rule finding.
        ValidationProbe.injectEngineFault("injected rule-engine defect");
        h.validateModel(root);
        Harness.Marker failure = failureMarker("at11.uml");
        same(uri(root), failure.uri(), "Reported on the validated element");
        check(failure.message().contains("injected rule-engine defect"), failure.message());
        same("ENGINE", ValidationProbe.lastRun().failure(), "The failure kind");
        check(!ValidationProbe.holdsSession(editor.domain), "Released after the failed validation");
        h.validateModel(root);
        check(h.ontoUml("at11.uml").stream().noneMatch(marker -> marker.rule().equals(FAILURE)),
                "The failure marker goes with the next successful validation");

        // A session left by a cancelled validation is released when the editor closes.
        cancelled.set(false);
        pressed.set(false);
        h.display.timerExec(5, canceller);
        h.validateModel(root);
        cancelled.set(true);
        check(pressed.get(), "The second validation was cancelled too");
        check(ValidationProbe.holdsSession(editor.domain), "A cancelled validation leaves its session until later");
        editor.close();
        same(0, ValidationProbe.sessionCount(), "No session survives the editor");
    }

    @Test("AT-12")
    void at12TwoEditors() throws Exception {
        example("invalid", "at12a");
        example("valid", "at12b");
        var first = h.open("at12a");
        var second = h.open("at12b");
        var loadedFirst = first.loadedResources();
        var loadedSecond = second.loadedResources();
        h.page().activate(first.part);
        h.validateModel(first.root());
        var findings = markerLines(first, "at12a.uml");
        check(!findings.isEmpty(), "Findings in the first editor");
        same(0, ValidationProbe.sessionCount(), "Released");
        h.page().activate(second.part);
        h.validateModel(second.root());
        same(List.of(), markerLines(second, "at12b.uml"), "Nothing from the first editor leaks into the second");
        same(0, ValidationProbe.lastRun().findings(), "The second run had its own findings only");
        h.page().activate(first.part);
        h.validateModel(first.root());
        same(findings, markerLines(first, "at12a.uml"), "Repeated validation gives the same result");
        noDuplicates("at12a.uml");
        for (var entry : Map.of(first, loadedFirst, second, loadedSecond).entrySet()) {
            var now = entry.getKey().loadedResources();
            for (var resource : entry.getValue().entrySet()) {
                if (resource.getValue()) {
                    same(true, now.get(resource.getKey()), "Still loaded: " + resource.getKey());
                }
            }
        }
    }

    @Test("AT-13")
    void at13ExecutionFailures() throws Exception {
        // An incompatible profile: same name, another URI.
        String profileText = new String(h.bytes(PROFILE), StandardCharsets.UTF_8);
        String uri = "https://example.org/uml/profiles/ontouml/1";
        String otherUri = "https://example.org/uml/profiles/ontouml/2";
        h.write("OntoUML2.profile.uml", profileText.replace(uri, otherUri).getBytes(StandardCharsets.UTF_8));
        String valid = new String(h.bytes("valid.uml"), StandardCharsets.UTF_8);
        h.write("at13a.uml", valid.replace(uri, otherUri).replace(PROFILE, "OntoUML2.profile.uml")
                .getBytes(StandardCharsets.UTF_8));
        h.papyrusFiles("at13a");
        var editor = h.open("at13a");
        h.validateModel(editor.root());
        Harness.Marker incompatible = failureMarker("at13a.uml");
        check(incompatible.message().contains(otherUri) || incompatible.message().contains("OntoUML2.profile.uml"),
                "Identifies the profile: " + incompatible.message());
        same("INCOMPATIBLE_PROFILE", ValidationProbe.lastRun().failure(), "The failure kind");
        notes.add("incompatible: " + incompatible.message());
        editor.close();

        // Two physical copies of the profile in one model.
        h.write("copy/" + PROFILE, h.bytes(PROFILE));
        example("valid", "at13b");
        editor = h.open("at13b");
        Model root = editor.root();
        Profile copy = (Profile) editor.modelSet.getResource(Harness.uri("copy/" + PROFILE), true).getContents().get(0);
        editor.edit("Apply a second copy", () -> {
            Package other = root.createNestedPackage("Other");
            other.applyProfile(copy);
            Harness.type(other, copy, "Copied", "kind");
        });
        h.validateModel(root);
        Harness.Marker copies = failureMarker("at13b.uml");
        check(copies.message().contains("copy/" + PROFILE), "Identifies the second copy: " + copies.message());
        same("MULTIPLE_PROFILE_COPIES", ValidationProbe.lastRun().failure(), "The failure kind");
        notes.add("copies: " + copies.message());
        editor.close();

        // An unresolved dependency.
        var resources = Harness.fixtures();
        Profile profile = Harness.profile(resources, PROFILE);
        Model lib = Harness.model(resources, profile, "lib13");
        Class person = Harness.type(lib, profile, "Person", "kind");
        Model app = Harness.model(resources, profile, "at13c");
        Harness.type(app, profile, "Student", "role").createGeneralization(person);
        h.save(lib, app);
        h.file("lib13.uml").delete(true, null);
        editor = h.open("at13c");
        h.validateModel(editor.root());
        Harness.Marker unresolved = failureMarker("at13c.uml");
        check(unresolved.message().contains("lib13.uml"), "Identifies the missing resource: " + unresolved.message());
        same("UNRESOLVED_RESOURCE", ValidationProbe.lastRun().failure(), "The failure kind");
        notes.add("unresolved: " + unresolved.message());
    }

    @Test("AT-14")
    void at14ValidationChangesNothing() throws Exception {
        example("invalid", "at14");
        var files = files("at14");
        var editor = h.open("at14");
        Model root = editor.root();
        var stack = editor.domain.getCommandStack();
        String clean = fingerprint(root.eResource());
        h.validateModel(root);
        h.validateSubtree(root.getNestedPackages().isEmpty() ? root : root.getNestedPackages().get(0));
        check(!editor.part.isDirty(), "A clean editor stays clean");
        check(!stack.canUndo() && !stack.canRedo(), "No history is added");
        same(clean, fingerprint(root.eResource()), "Contents are unchanged");
        sameFiles(files, "at14", "Nothing is written");

        Profile profile = appliedProfile(root);
        editor.edit("Add role", () -> Harness.type(root, profile, "Orphan", "role"));
        editor.edit("Add kind", () -> Harness.type(root, profile, "Extra", "kind"));
        stack.undo();
        h.spin();
        Command undo = stack.getUndoCommand();
        Command redo = stack.getRedoCommand();
        String dirty = fingerprint(root.eResource());
        check(editor.part.isDirty(), "The editor is dirty");
        h.validateModel(root);
        h.validateSubtree(root);
        check(editor.part.isDirty(), "A dirty editor stays dirty");
        check(stack.getUndoCommand() == undo && stack.getRedoCommand() == redo, "Undo and redo history are unchanged");
        same(dirty, fingerprint(root.eResource()), "Contents are unchanged");
        sameFiles(files, "at14", "Nothing is written");
        stack.redo();
        h.spin();
        check(root.getOwnedType("Extra") != null, "Redo still works");
    }

    @Test("AT-15")
    void at15InstalledFeature() throws Exception {
        for (String bundle : List.of("org.example.ontouml.validation.core", "org.example.ontouml.validation.papyrus",
                "org.eclipse.epsilon.evl.engine", "org.apache.commons.collections")) {
            var installed = Platform.getBundle(bundle);
            check(installed != null, bundle + " is installed");
            var file = org.eclipse.core.runtime.FileLocator.getBundleFileLocation(installed).orElseThrow().toPath()
                    .toAbsolutePath().normalize();
            var install = java.nio.file.Path.of(Platform.getInstallLocation().getURL().toURI()).toAbsolutePath()
                    .normalize();
            check(file.startsWith(install.resolve("plugins")), bundle + " is installed in Papyrus: " + file);
            check(!file.startsWith(h.repo.resolve("target/plugin/site")) && !file.startsWith(h.repo.resolve("rules")),
                    bundle + " is not loaded from the checkout: " + file);
            notes.add(bundle + " " + installed.getVersion() + " state " + installed.getState());
        }
        int descriptors = 0;
        for (var descriptor : ConstraintRegistry.getInstance().getAllDescriptors()) {
            if (descriptor.getId().startsWith(DESCRIPTOR_PREFIX)) {
                descriptors++;
                check(!descriptor.isError(), "Descriptor in error: " + descriptor.getId());
            }
        }
        same(rules.inventory().ids().size() + 1, descriptors, "One descriptor per rule, plus the execution failure");
        var editor = h.open("invalid");
        h.validateModel(editor.root());
        check(!h.ontoUml("invalid.uml").isEmpty(), "Validate model reports OntoUML findings");
    }

    // ------------------------------------------------------------------------------------------
    // Spike results (Appendix A)
    // ------------------------------------------------------------------------------------------

    @Test("A4")
    void a4ControlledSubModels() throws Exception {
        example("valid", "a4");
        var editor = h.open("a4");
        Model root = editor.root();
        Profile profile = appliedProfile(root);
        Package[] part = new Package[1];
        Class[] orphan = new Class[1];
        editor.edit("Add package", () -> {
            part[0] = root.createNestedPackage("Part");
            orphan[0] = Harness.type(part[0], profile, "PartOrphan", "role");
        });
        editor.save();
        var request = new ControlModeRequest(editor.domain, part[0], Harness.uri("a4_Part.uml"));
        request.setIsUIAction(false);
        var control = ControlModeManager.getInstance().getControlCommand(request);
        check(control != null && control.canExecute(), "Control is possible");
        editor.domain.getCommandStack().execute(GMFtoEMFCommandWrapper.wrap(control));
        editor.save();
        check(h.file("a4_Part.uml").exists(), "The package is controlled into a4_Part.uml");
        check(part[0].eResource() != root.eResource(), "The package lives in its own resource");
        h.validateModel(root);
        var markers = new ArrayList<Harness.Marker>();
        markers.addAll(on("a4.uml", orphan[0]));
        markers.addAll(on("a4_Part.uml", orphan[0]));
        check(!markers.isEmpty(), "The controlled element is validated with the model");
        notes.add("markers for the controlled element are on " + markers.stream().map(Harness.Marker::file)
                .collect(Collectors.toCollection(java.util.TreeSet::new)));
        var lines = new ArrayList<String>(markerLines(editor, "a4.uml"));
        lines.addAll(markerLines(editor, "a4_Part.uml"));
        lines.sort(null);
        same(engineLines("a4.uml"), lines, "Agrees with the CLI");

        editor.close();
        editor = h.open("a4");
        h.validateModel(editor.root());
        var reopened = new ArrayList<String>(markerLines(editor, "a4.uml"));
        reopened.addAll(markerLines(editor, "a4_Part.uml"));
        reopened.sort(null);
        same(lines, reopened, "The same after reopening");
    }

}
