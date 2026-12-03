package org.example.ontouml.render;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.transaction.RecordingCommand;
import org.eclipse.emf.transaction.TransactionalEditingDomain;
import org.eclipse.equinox.app.IApplication;
import org.eclipse.equinox.app.IApplicationContext;
import org.eclipse.gmf.runtime.diagram.core.preferences.PreferencesHint;
import org.eclipse.gmf.runtime.diagram.core.services.ViewService;
import org.eclipse.gmf.runtime.diagram.ui.image.ImageFileFormat;
import org.eclipse.gmf.runtime.diagram.ui.render.util.CopyToImageUtil;
import org.eclipse.gmf.runtime.diagram.core.util.ViewUtil;
import org.eclipse.gmf.runtime.notation.BasicCompartment;
import org.eclipse.gmf.runtime.notation.Bounds;
import org.eclipse.gmf.runtime.notation.Connector;
import org.eclipse.gmf.runtime.notation.DecorationNode;
import org.eclipse.gmf.runtime.notation.Diagram;
import org.eclipse.gmf.runtime.notation.Edge;
import org.eclipse.gmf.runtime.notation.IdentityAnchor;
import org.eclipse.gmf.runtime.notation.Node;
import org.eclipse.gmf.runtime.notation.NotationFactory;
import org.eclipse.gmf.runtime.notation.RelativeBendpoints;
import org.eclipse.gmf.runtime.notation.StringValueStyle;
import org.eclipse.gmf.runtime.notation.Routing;
import org.eclipse.gmf.runtime.notation.View;
import org.eclipse.gmf.runtime.notation.datatype.RelativeBendpoint;
import org.eclipse.papyrus.infra.core.editor.ModelSetServiceFactory;
import org.eclipse.papyrus.infra.core.resource.EditingDomainServiceFactory;
import org.eclipse.papyrus.infra.core.resource.ModelSet;
import org.eclipse.papyrus.infra.core.resource.ModelsReader;
import org.eclipse.papyrus.infra.core.services.ExtensionServicesRegistry;
import org.eclipse.papyrus.infra.core.services.ServiceDescriptor;
import org.eclipse.papyrus.infra.core.services.ServiceDescriptor.ServiceTypeKind;
import org.eclipse.papyrus.infra.core.services.ServiceStartKind;
import org.eclipse.papyrus.infra.core.services.ServicesRegistry;
import org.eclipse.papyrus.infra.core.utils.ServiceUtils;
import org.eclipse.papyrus.infra.gmfdiag.style.PapyrusDiagramStyle;
import org.eclipse.papyrus.infra.gmfdiag.style.StylePackage;
import org.eclipse.papyrus.uml.diagram.clazz.edit.parts.ModelEditPart;
import org.eclipse.papyrus.uml.diagram.clazz.part.UMLDiagramEditorPlugin;
import org.eclipse.papyrus.uml.diagram.clazz.providers.UMLViewProvider;
import org.eclipse.swt.widgets.Display;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.application.WorkbenchAdvisor;
import org.eclipse.emf.ecore.EAnnotation;
import org.eclipse.emf.ecore.EcoreFactory;
import org.eclipse.gmf.runtime.notation.Shape;
import org.eclipse.uml2.uml.Association;
import org.example.ontouml.coloring.ClassColors;
import org.example.ontouml.coloring.papyrus.Painter;
import org.example.ontouml.validation.core.NatureResolver;
import org.eclipse.uml2.uml.Classifier;
import org.eclipse.uml2.uml.DataType;
import org.eclipse.uml2.uml.Dependency;
import org.eclipse.uml2.uml.Generalization;
import org.eclipse.uml2.uml.GeneralizationSet;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.NamedElement;
import org.eclipse.uml2.uml.Property;
import org.eclipse.uml2.uml.Stereotype;

/**
 * Headless Papyrus application that draws the class diagram of each example model with Papyrus's own
 * diagram editor code and exports it with Papyrus's renderer. For each figure of figures.txt it opens
 * MODEL_DIR/&lt;id&gt;.uml in a Papyrus model set, creates a class diagram that shows the figure's classes at
 * the given positions with every generalization, generalization set, association and dependency between
 * them, saves the .notation and .di files beside the model, and writes OUTPUT_DIR/&lt;id&gt;.svg.
 *
 * Arguments: FIGURES_FILE MODEL_DIR OUTPUT_DIR [FIGURE_ID...]
 */
public class RenderApp implements IApplication {
    private static final PreferencesHint HINT = UMLDiagramEditorPlugin.DIAGRAM_PREFERENCES_HINT;
    private static final Pattern TOKEN = Pattern.compile("(?:[^\\s\"]+|\"[^\"]*\")+");
    /** Scales figures.txt coordinates, read from the specification's figures, to Papyrus's larger shapes. */
    private static final double SCALE_X = 1.45;
    private static final double SCALE_Y = 1.2;
    private static final int MARGIN = 20;
    private static final String STEREOTYPE_COMPARTMENT = "StereotypeCompartment";

    private int failures;

    @Override
    public Object start(IApplicationContext context) throws Exception {
        String[] args = (String[]) context.getArguments().get(IApplicationContext.APPLICATION_ARGS);
        Display display = PlatformUI.createDisplay();
        try {
            // Papyrus's services need a running workbench; this one opens no window.
            PlatformUI.createAndRunWorkbench(display, new WorkbenchAdvisor() {
                @Override
                public String getInitialWindowPerspectiveId() {
                    return null;
                }

                @Override
                public boolean openWindows() {
                    return true;
                }

                @Override
                public void postStartup() {
                    display.asyncExec(() -> {
                        renderAll(args);
                        PlatformUI.getWorkbench().close();
                    });
                }
            });
        } finally {
            display.dispose();
        }
        return failures == 0 ? IApplication.EXIT_OK : Integer.valueOf(1);
    }

    @Override
    public void stop() {
    }

    private void renderAll(String[] args) {
        try {
            Map<String, Map<String, int[]>> figures = readPositions(Path.of(args[0]));
            Path models = Path.of(args[1]).toAbsolutePath();
            Path output = Path.of(args[2]).toAbsolutePath();
            Files.createDirectories(output);
            List<String> selected = args.length > 3 ? List.of(args).subList(3, args.length) : null;
            for (var figure : figures.entrySet()) {
                if (selected != null && !selected.contains(figure.getKey())) {
                    continue;
                }
                try {
                    render(models.resolve(figure.getKey() + ".uml"), figure.getValue(), output);
                } catch (Throwable e) {
                    failures++;
                    System.err.println("FAILED " + figure.getKey());
                    e.printStackTrace();
                }
            }
        } catch (IOException e) {
            failures++;
            e.printStackTrace();
        }
    }

    /**
     * The position of each class and datatype of each figure, from its "... @ x y" line, and a third value
     * that is 1 when the line asks for the stereotype's tag values to be shown.
     */
    private static Map<String, Map<String, int[]>> readPositions(Path file) throws IOException {
        Map<String, Map<String, int[]>> figures = new LinkedHashMap<>();
        Map<String, int[]> current = null;
        for (String line : Files.readAllLines(file)) {
            List<String> tokens = new ArrayList<>();
            Matcher matcher = TOKEN.matcher(line);
            while (matcher.find() && !matcher.group().startsWith("#")) {
                tokens.add(matcher.group().replace("\"", ""));
            }
            if (tokens.isEmpty()) {
                continue;
            }
            if (tokens.get(0).equals("figure")) {
                current = new LinkedHashMap<>();
                figures.put(tokens.get(1), current);
            } else if ((tokens.get(0).equals("class") || tokens.get(0).equals("datatype"))
                    && tokens.size() >= 3 && tokens.get(tokens.size() - 3).equals("@")) {
                current.put(tokens.get(1), new int[] {Integer.parseInt(tokens.get(tokens.size() - 2)),
                        Integer.parseInt(tokens.get(tokens.size() - 1)), tokens.contains("tags") ? 1 : 0});
            }
        }
        return figures;
    }

    private static void render(Path uml, Map<String, int[]> positions, Path output) throws Exception {
        String base = uml.getFileName().toString().replaceFirst("\\.uml$", "");
        Path di = uml.resolveSibling(base + ".di");
        Path notation = uml.resolveSibling(base + ".notation");
        Files.writeString(di, "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<architecture:ArchitectureDescription xmi:version=\"2.0\" xmlns:xmi=\"http://www.omg.org/XMI\""
                + " xmlns:architecture=\"http://www.eclipse.org/papyrus/infra/core/architecture\""
                + " contextId=\"org.eclipse.papyrus.infra.services.edit.TypeContext\"/>\n");
        Files.writeString(notation, "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<xmi:XMI xmi:version=\"2.0\" xmlns:xmi=\"http://www.omg.org/XMI\"/>\n");

        // A model set with the services Papyrus's own batch export starts.
        ServicesRegistry registry = new ExtensionServicesRegistry();
        ServiceDescriptor descriptor = new ServiceDescriptor(ModelSet.class, ModelSetServiceFactory.class.getName(),
                ServiceStartKind.STARTUP, 10);
        descriptor.setServiceTypeKind(ServiceTypeKind.serviceFactory);
        registry.add(descriptor);
        descriptor = new ServiceDescriptor(TransactionalEditingDomain.class,
                EditingDomainServiceFactory.class.getName(), ServiceStartKind.STARTUP, 10,
                List.of(ModelSet.class.getName()));
        descriptor.setServiceTypeKind(ServiceTypeKind.serviceFactory);
        registry.add(descriptor);
        registry.startServicesByClassKeys(ModelSet.class, TransactionalEditingDomain.class);
        ModelSet modelSet = ServiceUtils.getInstance().getModelSet(registry);
        new ModelsReader().readModel(modelSet);
        modelSet.loadModels(URI.createFileURI(di.toString()));
        try {
            registry.startRegistry();
        } catch (Exception e) {
            // Without an editor some UI services cannot start; diagrams do not need them.
        }

        Resource umlResource = modelSet.getResource(URI.createFileURI(uml.toString()), true);
        Model model = (Model) umlResource.getContents().stream().filter(Model.class::isInstance).findFirst()
                .orElseThrow();
        Resource notationResource = modelSet.getResource(URI.createFileURI(notation.toString()), true);
        TransactionalEditingDomain domain = modelSet.getTransactionalEditingDomain();
        Diagram[] created = new Diagram[1];
        domain.getCommandStack().execute(new RecordingCommand(domain, "Draw " + base) {
            @Override
            protected void doExecute() {
                created[0] = draw(model, positions, notationResource);
            }
        });
        // Only the diagram is new; the model stays as SpecFigures wrote it.
        notationResource.save(Map.of());

        new CopyToImageUtil().copyToImage(created[0],
                new org.eclipse.core.runtime.Path(output.resolve(base + ".svg").toString()), ImageFileFormat.SVG,
                new NullProgressMonitor(), HINT);
        System.out.println("Rendered " + base);
        modelSet.unload();
        try {
            registry.disposeRegistry();
        } catch (Exception e) {
            // Papyrus's Sirius integration fails to close a session it never opened; nothing to release.
        }
        Path aird = uml.resolveSibling(base + ".aird");
        if (Files.exists(aird) && !Files.readString(aird).contains("ownedRepresentations")) {
            Files.delete(aird);
        }
    }

    /** Creates the class diagram, as Papyrus's class diagram creation command does, and fills it. */
    private static Diagram draw(Model model, Map<String, int[]> positions, Resource notationResource) {
        Diagram diagram = ViewService.createDiagram(model, ModelEditPart.MODEL_ID, HINT);
        diagram.setName(model.getName());
        diagram.setElement(model);
        PapyrusDiagramStyle style = (PapyrusDiagramStyle) diagram.createStyle(StylePackage.Literals.PAPYRUS_DIAGRAM_STYLE);
        style.setOwner(model);
        style.setDiagramKindId("org.eclipse.papyrus.uml.diagram.class");
        notationResource.getContents().add(diagram);
        // OntoUML class coloring (1.1) is enabled for the example, as its Enable command stores it
        // (ColoringService.SETTING), so the figure shows the scheme and stays in step when edited.
        EAnnotation coloring = EcoreFactory.eINSTANCE.createEAnnotation();
        coloring.setSource("org.example.ontouml/coloring");
        coloring.getDetails().put("scheme", "OntoUML class colors 1.1");
        notationResource.getContents().add(coloring);
        NatureResolver resolver = new NatureResolver();

        UMLViewProvider provider = new UMLViewProvider();
        Map<EObject, View> views = new LinkedHashMap<>();
        Map<EObject, Bounds> boxes = new HashMap<>();
        // Classes written at the same x in figures.txt form a column and share a centre line.
        Map<Integer, Integer> columnWidths = new HashMap<>();
        for (var entry : positions.entrySet()) {
            Classifier classifier = classifier(model, entry.getKey());
            columnWidths.merge(entry.getValue()[0], width(classifier, entry.getValue()[2] == 1), Math::max);
        }
        for (var entry : positions.entrySet()) {
            Classifier classifier = classifier(model, entry.getKey());
            boolean dataType = classifier instanceof DataType;
            Node node = dataType ? provider.createDataType_Shape(classifier, diagram, -1, true, HINT)
                    : provider.createClass_Shape(classifier, diagram, -1, true, HINT);
            List<Property> attributes = attributes(classifier);
            int tagRows = entry.getValue()[2] == 1 ? showTags(classifier, node) : 0;
            for (Object child : new ArrayList<>(node.getChildren())) {
                View compartment = (View) child;
                if (compartment.getType().endsWith("AttributeCompartment") && !attributes.isEmpty()) {
                    for (Property attribute : attributes) {
                        if (dataType) {
                            provider.createProperty_DataTypeAttributeLabel(attribute, compartment, -1, true, HINT);
                        } else {
                            provider.createProperty_ClassAttributeLabel(attribute, compartment, -1, true, HINT);
                        }
                    }
                } else if (compartment.getType().contains("Compartment")
                        && !compartment.getType().equals(STEREOTYPE_COMPARTMENT)) {
                    compartment.setVisible(false);
                }
            }
            int[] position = entry.getValue();
            int width = width(classifier, position[2] == 1);
            Bounds bounds = NotationFactory.eINSTANCE.createBounds();
            bounds.setX(MARGIN + (int) Math.round(position[0] * SCALE_X) + (columnWidths.get(position[0]) - width) / 2);
            bounds.setY(MARGIN + (int) Math.round(position[1] * SCALE_Y));
            bounds.setWidth(width);
            bounds.setHeight(44 + (attributes.isEmpty() ? 0 : 8 + 18 * attributes.size())
                    + (tagRows == 0 ? 0 : 8 + 18 * tagRows));
            node.setLayoutConstraint(bounds);
            if (classifier instanceof org.eclipse.uml2.uml.Class type) {
                try {
                    ClassColors.fill(type, resolver).ifPresent(color -> Painter.paint((Shape) node, color));
                } catch (NatureResolver.ResolutionException e) {
                    throw new IllegalStateException("Cannot color " + type.getQualifiedName(), e);
                }
            }
            views.put(classifier, node);
            boxes.put(classifier, bounds);
        }

        Map<Generalization, Edge> generalizations = new HashMap<>();
        for (EObject classifier : new ArrayList<>(views.keySet())) {
            for (Generalization generalization : ((Classifier) classifier).getGeneralizations()) {
                View general = views.get(generalization.getGeneral());
                if (general != null) {
                    Edge edge = provider.createGeneralization_Edge(generalization, diagram, -1, true, HINT);
                    edge.setSource(views.get(classifier));
                    edge.setTarget(general);
                    // Generalizations to one class share a trunk, as in the specification's figures.
                    ((Connector) edge).setRouting(Routing.TREE_LITERAL);
                    generalizations.put(generalization, edge);
                }
            }
        }
        Map<Association, Edge> associations = new LinkedHashMap<>();
        for (var member : model.getPackagedElements()) {
            if (member instanceof Association association && association.getMemberEnds().size() == 2) {
                Classifier sourceType = (Classifier) association.getMemberEnds().get(1).getType();
                Classifier targetType = (Classifier) association.getMemberEnds().get(0).getType();
                View source = views.get(sourceType);
                View target = views.get(targetType);
                if (source == null || target == null) {
                    continue;
                }
                Edge edge = provider.createAssociation_Edge(association, diagram, -1, true, HINT);
                edge.setSource(source);
                edge.setTarget(target);
                hideEmptyLabels(edge, association, sourceType);
                if (sourceType == targetType) {
                    loop(edge, boxes.get(sourceType));
                }
                associations.put(association, edge);
            }
        }
        separateParallel(associations.values(), boxes);
        for (var member : model.getPackagedElements()) {
            if (member instanceof Dependency dependency) {
                Edge client = associations.get(first(dependency.getClients()));
                View supplier = views.get(first(dependency.getSuppliers()));
                if (client != null && supplier != null) {
                    Edge edge = provider.createDependency_Edge(dependency, diagram, -1, true, HINT);
                    edge.setSource(client);
                    edge.setTarget(supplier);
                }
            } else if (member instanceof GeneralizationSet set && set.getGeneralizations().size() >= 2) {
                Edge from = generalizations.get(set.getGeneralizations().get(0));
                Edge to = generalizations.get(set.getGeneralizations().get(set.getGeneralizations().size() - 1));
                if (from != null && to != null) {
                    Edge edge = provider.createGeneralizationSet_Edge(set, diagram, -1, true, HINT);
                    edge.setSource(from);
                    edge.setTarget(to);
                }
            }
        }
        return diagram;
    }

    /**
     * Hides the labels of an association that would show nothing but UML's "+" visibility marker or a
     * default multiplicity: role names of unnamed ends, multiplicities that the model leaves unspecified,
     * and the name of an unnamed association. Multiplicity labels named Source show the end typed by the source
     * class; role labels are the other way round: Papyrus's Association_TargetRoleLabel shows the role of the
     * end typed by the source class, beside it, and Association_SourceRoleLabel the role at the target.
     */
    private static void hideEmptyLabels(Edge edge, Association association, Classifier sourceType) {
        Property sourceEnd = association.getMemberEnds().stream().filter(end -> end.getType() == sourceType)
                .findFirst().orElseThrow();
        Property targetEnd = association.getMemberEnds().get(association.getMemberEnds().get(0) == sourceEnd ? 1 : 0);
        for (Object child : edge.getChildren()) {
            View label = (View) child;
            Property end = switch (label.getType()) {
                case "Association_SourceMultiplicityLabel", "Association_TargetRoleLabel" -> sourceEnd;
                case "Association_TargetMultiplicityLabel", "Association_SourceRoleLabel" -> targetEnd;
                default -> null;
            };
            boolean empty = switch (label.getType()) {
                case "Association_NameLabel" -> isEmpty(association.getName());
                case "Association_SourceRoleLabel", "Association_TargetRoleLabel" -> isEmpty(end.getName());
                case "Association_SourceMultiplicityLabel", "Association_TargetMultiplicityLabel" ->
                        end.getLowerValue() == null && end.getUpperValue() == null;
                default -> false;
            };
            if (empty) {
                label.setVisible(false);
            }
        }
    }

    private static boolean isEmpty(String text) {
        return text == null || text.isEmpty();
    }

    /**
     * Shows the tag values of the classifier's stereotype in a stereotype compartment, built as Papyrus's
     * "show stereotype properties in compartment" command builds it. Only the tags that the model sets are
     * shown. Returns the number of rows shown.
     */
    private static int showTags(Classifier classifier, Node node) {
        int rows = 0;
        for (Stereotype stereotype : classifier.getAppliedStereotypes()) {
            EObject application = classifier.getStereotypeApplication(stereotype);
            List<Property> tags = stereotype.getAllAttributes().stream()
                    .filter(tag -> !tag.getName().startsWith("base_")
                            && application.eClass().getEStructuralFeature(tag.getName()) != null)
                    .toList();
            if (tags.stream().noneMatch(tag -> isSet(application, tag))) {
                continue;
            }
            BasicCompartment compartment = NotationFactory.eINSTANCE.createBasicCompartment();
            compartment.setLayoutConstraint(NotationFactory.eINSTANCE.createBounds());
            compartment.getStyles().add(NotationFactory.eINSTANCE.createTitleStyle());
            StringValueStyle name = NotationFactory.eINSTANCE.createStringValueStyle();
            name.setName("stereotype");
            name.setStringValue(stereotype.getQualifiedName());
            compartment.getStyles().add(name);
            compartment.setElement(stereotype);
            compartment.setType(STEREOTYPE_COMPARTMENT);
            ViewUtil.insertChildView(node, compartment, ViewUtil.APPEND, true);
            compartment.setMutable(true);
            // Papyrus's theme hides stereotype compartments; showing one forces the value over the theme, as
            // Papyrus does when the user shows it. The title would repeat the stereotype already shown above.
            org.eclipse.emf.ecore.EAnnotation forced = org.eclipse.emf.ecore.EcoreFactory.eINSTANCE.createEAnnotation();
            forced.setSource("PapyrusCSSForceValue");
            forced.getDetails().put("visible", "true");
            forced.getDetails().put("showTitle", "true");
            compartment.getEAnnotations().add(forced);
            compartment.setVisible(true);
            for (Property tag : tags) {
                DecorationNode label = NotationFactory.eINSTANCE.createDecorationNode();
                label.setType("StereotypeProperty");
                label.setLayoutConstraint(NotationFactory.eINSTANCE.createLocation());
                label.setElement(tag);
                // Without a font of its own the label uses the system font, larger than the class's labels.
                var classFont = (org.eclipse.gmf.runtime.notation.FontStyle) node
                        .getStyle(org.eclipse.gmf.runtime.notation.NotationPackage.Literals.FONT_STYLE);
                var font = NotationFactory.eINSTANCE.createFontStyle();
                if (classFont != null) {
                    font.setFontName(classFont.getFontName());
                    font.setFontHeight(classFont.getFontHeight());
                }
                label.getStyles().add(font);
                ViewUtil.insertChildView(compartment, label, ViewUtil.APPEND, true);
                label.setMutable(true);
                // Papyrus adds a view for every tag; the ones the model leaves at their default stay hidden.
                if (isSet(application, tag)) {
                    rows++;
                } else {
                    label.setVisible(false);
                }
            }
        }
        return rows;
    }

    private static boolean isSet(EObject application, Property tag) {
        return application.eIsSet(application.eClass().getEStructuralFeature(tag.getName()));
    }

    /**
     * Draws associations that join the same two classes side by side instead of on top of each other, by
     * anchoring the k-th of n such edges at k/(n+1) across the facing sides of both classes.
     */
    private static void separateParallel(java.util.Collection<Edge> edges, Map<EObject, Bounds> boxes) {
        Map<java.util.Set<View>, List<Edge>> pairs = new LinkedHashMap<>();
        for (Edge edge : edges) {
            if (edge.getSource() != edge.getTarget()) {
                pairs.computeIfAbsent(java.util.Set.of(edge.getSource(), edge.getTarget()), key -> new ArrayList<>())
                        .add(edge);
            }
        }
        for (List<Edge> parallel : pairs.values()) {
            if (parallel.size() < 2) {
                continue;
            }
            Bounds a = boxes.get(parallel.get(0).getSource().getElement());
            Bounds b = boxes.get(parallel.get(0).getTarget().getElement());
            double dx = Math.abs((a.getX() + a.getWidth() / 2.0) - (b.getX() + b.getWidth() / 2.0));
            double dy = Math.abs((a.getY() + a.getHeight() / 2.0) - (b.getY() + b.getHeight() / 2.0));
            for (int k = 0; k < parallel.size(); k++) {
                double f = (k + 1.0) / (parallel.size() + 1);
                String id = dx >= dy ? "(0.5," + f + ")" : "(" + f + ",0.5)";
                for (boolean sourceEnd : new boolean[] {true, false}) {
                    IdentityAnchor anchor = NotationFactory.eINSTANCE.createIdentityAnchor();
                    anchor.setId(id);
                    if (sourceEnd) {
                        parallel.get(k).setSourceAnchor(anchor);
                    } else {
                        parallel.get(k).setTargetAnchor(anchor);
                    }
                }
            }
        }
    }

    /** Routes an association from a class to itself as a loop above the class. */
    private static void loop(Edge edge, Bounds box) {
        IdentityAnchor source = NotationFactory.eINSTANCE.createIdentityAnchor();
        source.setId("(0.15,0.0)");
        IdentityAnchor target = NotationFactory.eINSTANCE.createIdentityAnchor();
        target.setId("(0.85,0.0)");
        edge.setSourceAnchor(source);
        edge.setTargetAnchor(target);
        int span = (int) Math.round(box.getWidth() * 0.7);
        int rise = 60;
        RelativeBendpoints bendpoints = NotationFactory.eINSTANCE.createRelativeBendpoints();
        bendpoints.setPoints(List.of(new RelativeBendpoint(0, 0, -span, 0), new RelativeBendpoint(0, -rise, -span, -rise),
                new RelativeBendpoint(span, -rise, 0, -rise), new RelativeBendpoint(span, 0, 0, 0)));
        edge.setBendpoints(bendpoints);
        ((Connector) edge).setRouting(Routing.MANUAL_LITERAL);
    }

    private static <T> T first(List<T> list) {
        return list.isEmpty() ? null : list.get(0);
    }

    private static Classifier classifier(Model model, String name) {
        NamedElement member = model.getOwnedMember(name);
        if (member instanceof Classifier classifier) {
            return classifier;
        }
        throw new IllegalArgumentException("No classifier " + name + " in " + model.getName());
    }

    private static List<Property> attributes(Classifier classifier) {
        return classifier.getAttributes().stream().filter(attribute -> attribute.getAssociation() == null).toList();
    }

    /** A width that fits the stereotype, name and attribute labels in Papyrus's default font. */
    private static int width(Classifier classifier, boolean tags) {
        int characters = classifier.getName().length() + 4;
        if (tags) {
            for (var stereotype : classifier.getAppliedStereotypes()) {
                EObject application = classifier.getStereotypeApplication(stereotype);
                for (var feature : application.eClass().getEAllStructuralFeatures()) {
                    if (!feature.getName().startsWith("base_") && application.eIsSet(feature)) {
                        characters = Math.max(characters, feature.getName().length() + 5
                                + String.valueOf(application.eGet(feature)).length());
                    }
                }
            }
        }
        for (var stereotype : classifier.getAppliedStereotypes()) {
            characters = Math.max(characters, stereotype.getName().length() + 2);
        }
        for (Property attribute : attributes(classifier)) {
            int length = attribute.getName().length() + 3
                    + (attribute.getType() == null ? 0 : attribute.getType().getName().length());
            for (var stereotype : attribute.getAppliedStereotypes()) {
                length += stereotype.getName().length() + 3;
            }
            characters = Math.max(characters, length + 2);
        }
        return Math.max(90, 10 * ((int) Math.ceil(characters * 6.6 + 30) / 10));
    }
}
