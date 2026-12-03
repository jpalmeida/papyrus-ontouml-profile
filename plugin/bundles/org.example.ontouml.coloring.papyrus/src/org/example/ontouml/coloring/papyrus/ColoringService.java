package org.example.ontouml.coloring.papyrus;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.Status;
import org.eclipse.emf.common.command.Command;
import org.eclipse.emf.common.notify.Adapter;
import org.eclipse.emf.common.notify.Notification;
import org.eclipse.emf.common.notify.impl.AdapterImpl;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EAnnotation;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EcoreFactory;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.transaction.NotificationFilter;
import org.eclipse.emf.transaction.RecordingCommand;
import org.eclipse.emf.transaction.ResourceSetChangeEvent;
import org.eclipse.emf.transaction.ResourceSetListenerImpl;
import org.eclipse.emf.transaction.TransactionalEditingDomain;
import org.eclipse.gmf.runtime.notation.Diagram;
import org.eclipse.gmf.runtime.notation.NotationPackage;
import org.eclipse.gmf.runtime.notation.Shape;
import org.eclipse.gmf.runtime.notation.View;
import org.eclipse.papyrus.infra.core.resource.ModelSet;
import org.eclipse.papyrus.infra.core.services.IService;
import org.eclipse.papyrus.infra.core.services.ServiceException;
import org.eclipse.papyrus.infra.core.services.ServicesRegistry;
import org.eclipse.papyrus.infra.emf.gmf.util.GMFUnsafe;
import org.eclipse.papyrus.infra.ui.editor.IMultiDiagramEditor;
import org.eclipse.papyrus.infra.ui.lifecycleevents.ISaveAndDirtyService;
import org.eclipse.swt.widgets.Display;
import org.eclipse.ui.ISaveablePart;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.Element;
import org.eclipse.uml2.uml.Generalization;
import org.eclipse.uml2.uml.Package;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.UMLPackage;
import org.eclipse.uml2.uml.util.UMLUtil;
import org.example.ontouml.coloring.ClassColors;
import org.example.ontouml.coloring.ClassColors.Rgb;
import org.example.ontouml.validation.core.ExecutionFailure;
import org.example.ontouml.validation.core.NatureResolver;
import org.example.ontouml.validation.core.OntoUmlProfiles;
import org.example.ontouml.validation.core.RuleSet;
import org.example.ontouml.validation.core.RuleSource;

/**
 * OntoUML class coloring for one Papyrus editor (one editing domain), specification section 6.
 *
 * <ul>
 * <li>The setting is a root {@link EAnnotation} with source {@value #SETTING} in the model's root
 * {@code .notation} resource (appendix A, A6).</li>
 * <li>Enable, disable and Apply colors are single undoable commands.</li>
 * <li>While enabled, a pre-commit trigger recolors the shapes of every class whose effective
 * natures an edit may change, and of their descendants, inside the edit's own transaction, so undo
 * and redo restore semantics and fills together.</li>
 * <li>Notation or models loaded later, including on opening, are reconciled by an unprotected
 * write that adds no undo entry; if fills changed, the editor is marked dirty until saved and the
 * status line says so.</li>
 * </ul>
 * Indexes and listeners belong to this editing domain and go with it.
 */
public class ColoringService implements IService {
    /** The source of the enablement annotation in the root notation resource. */
    public static final String SETTING = "org.example.ontouml/coloring";
    private static final String BUNDLE = "org.example.ontouml.coloring.papyrus";

    /** What a coloring operation did. */
    public record Report(int painted, Set<String> skipped, List<String> failures, String message) {
        static Report of(String message) {
            return new Report(0, Set.of(), List.of(), message);
        }
    }

    private record Plan(Map<Shape, Rgb> paints, Set<String> skipped, List<String> failures) {
        static Plan failed(String failure) {
            return new Plan(Map.of(), Set.of(), List.of(failure));
        }
    }

    private ServicesRegistry registry;
    private ModelSet modelSet;
    private TransactionalEditingDomain domain;
    private final DirtyPart dirtyPart = new DirtyPart();
    /** Set once the editor has opened: from then on edits recolor through the trigger. */
    private volatile boolean started;
    private final Trigger trigger = new Trigger();
    private final Adapter loads = new LoadListener();
    private Map<EObject, Set<Class>> descendants;
    private Map<Class, List<Shape>> shapes;
    private Collection<String> supportedProfiles;
    private boolean reconcileScheduled;
    private boolean disposed;
    private volatile Report lastReport;
    private int triggerCommands;

    @Override
    public void init(ServicesRegistry servicesRegistry) {
        this.registry = servicesRegistry;
    }

    @Override
    public void startService() throws ServiceException {
        modelSet = registry.getService(ModelSet.class);
        domain = registry.getService(TransactionalEditingDomain.class);
        domain.addResourceSetListener(trigger);
        modelSet.eAdapters().add(loads);
        for (Resource resource : List.copyOf(modelSet.getResources())) {
            resource.eAdapters().add(loads);
        }
        try {
            registry.getService(ISaveAndDirtyService.class).registerIsaveablePart(dirtyPart);
        } catch (ServiceException exception) {
            log(IStatus.WARNING, "OntoUML coloring cannot report reconciled fills as unsaved changes", exception);
        }
        scheduleReconcile();
    }

    @Override
    public void disposeService() {
        disposed = true;
        if (domain != null) {
            domain.removeResourceSetListener(trigger);
        }
        if (modelSet != null) {
            modelSet.eAdapters().remove(loads);
            for (Resource resource : List.copyOf(modelSet.getResources())) {
                resource.eAdapters().remove(loads);
            }
        }
        try {
            registry.getService(ISaveAndDirtyService.class).removeIsaveablePart(dirtyPart);
        } catch (ServiceException | RuntimeException exception) {
            // the editor is closing
        }
        descendants = null;
        shapes = null;
    }

    // ------------------------------------------------------------------------------------------
    // Model, notation and setting
    // ------------------------------------------------------------------------------------------

    private Resource sibling(String extension) {
        URI base = modelSet.getURIWithoutExtension();
        return base == null ? null : modelSet.getResource(base.appendFileExtension(extension), false);
    }

    /** The root package of the editor's model, or null. */
    public Package rootModel() {
        Resource uml = sibling("uml");
        if (uml == null) {
            return null;
        }
        return uml.getContents().stream().filter(Package.class::isInstance).map(Package.class::cast).findFirst()
                .orElse(null);
    }

    /** The root notation resource, beside the root model, which holds the setting. */
    public Resource rootNotation() {
        return sibling("notation");
    }

    private static EAnnotation setting(Resource notation) {
        if (notation == null) {
            return null;
        }
        for (EObject root : notation.getContents()) {
            if (root instanceof EAnnotation annotation && SETTING.equals(annotation.getSource())) {
                return annotation;
            }
        }
        return null;
    }

    public boolean isEnabled() {
        return setting(rootNotation()) != null;
    }

    /** Whether the model applies a profile named OntoUML. */
    public boolean isOntoUmlModel() {
        Package root = rootModel();
        return root != null && OntoUmlProfiles.appliedProfile(root) != null;
    }

    /** The loaded UML resources of the model: the root model's and its controlled sub-models'. */
    private List<Resource> modelUmlResources(Package root) {
        var resources = new ArrayList<Resource>();
        for (Resource resource : List.copyOf(modelSet.getResources())) {
            if (!resource.isLoaded() || resource.getContents().isEmpty() || !"uml".equals(resource.getURI().fileExtension())) {
                continue;
            }
            EObject first = resource.getContents().get(0);
            if (first == root || org.eclipse.emf.ecore.util.EcoreUtil.getRootContainer(first) == root) {
                resources.add(resource);
            }
        }
        return resources;
    }

    /** The loaded notation resources of the model: one beside each of its UML resources. */
    private List<Resource> modelNotationResources() {
        Package root = rootModel();
        var notations = new ArrayList<Resource>();
        if (root == null) {
            return notations;
        }
        for (Resource uml : modelUmlResources(root)) {
            Resource notation = modelSet.getResource(uml.getURI().trimFileExtension().appendFileExtension("notation"),
                    false);
            if (notation != null && notation.isLoaded()) {
                notations.add(notation);
            }
        }
        return notations;
    }

    // ------------------------------------------------------------------------------------------
    // Modeler actions
    // ------------------------------------------------------------------------------------------

    /** Enables coloring and reconciles the model's loaded diagrams, as one undoable command. */
    public Report enable() {
        if (isEnabled()) {
            return report(Report.of("OntoUML class coloring is already enabled"));
        }
        Resource notation = rootNotation();
        if (notation == null || !isOntoUmlModel()) {
            return report(new Report(0, Set.of(), List.of("The model has no OntoUML profile or no notation file"), null));
        }
        if (domain.isReadOnly(notation)) {
            return report(new Report(0, Set.of(String.valueOf(notation.getURI())),
                    List.of("The notation file " + notation.getURI() + " is read-only"), null));
        }
        Report[] result = new Report[1];
        domain.getCommandStack().execute(new RecordingCommand(domain, "Enable OntoUML class coloring") {
            @Override
            protected void doExecute() {
                EAnnotation annotation = EcoreFactory.eINSTANCE.createEAnnotation();
                annotation.setSource(SETTING);
                annotation.getDetails().put("scheme", "OntoUML class colors 1.1");
                notation.getContents().add(annotation);
                result[0] = apply(plan(allShapes()), "OntoUML class coloring enabled");
            }
        });
        return report(result[0]);
    }

    /** Disables coloring, as one undoable command. Existing fills stay as they are. */
    public Report disable() {
        EAnnotation annotation = setting(rootNotation());
        if (annotation == null) {
            return report(Report.of("OntoUML class coloring is not enabled"));
        }
        domain.getCommandStack().execute(new RecordingCommand(domain, "Disable OntoUML class coloring") {
            @Override
            protected void doExecute() {
                annotation.eResource().getContents().remove(annotation);
            }
        });
        return report(Report.of("OntoUML class coloring disabled; existing fills are kept"));
    }

    /**
     * Loads the diagram notation of the model and its controlled sub-models, without scanning
     * other workspace models, and reconciles it, as one undoable command.
     */
    public Report applyToExistingDiagrams() {
        if (!isEnabled()) {
            return report(Report.of("Enable OntoUML class coloring first"));
        }
        Package root = rootModel();
        // Containment only: this loads controlled sub-models, not referenced models.
        for (var contents = root.eAllContents(); contents.hasNext();) {
            contents.next();
        }
        for (Resource uml : modelUmlResources(root)) {
            URI notation = uml.getURI().trimFileExtension().appendFileExtension("notation");
            if (modelSet.getResource(notation, false) == null && modelSet.getURIConverter().exists(notation, null)) {
                modelSet.getResource(notation, true);
            }
        }
        shapes = null;
        Report[] result = new Report[1];
        domain.getCommandStack().execute(new RecordingCommand(domain, "Apply OntoUML colors to existing diagrams") {
            @Override
            protected void doExecute() {
                result[0] = apply(plan(allShapes()), "OntoUML colors applied to existing diagrams");
            }
        });
        return report(result[0]);
    }

    // ------------------------------------------------------------------------------------------
    // Planning and painting
    // ------------------------------------------------------------------------------------------

    private Collection<String> supportedProfiles() throws ExecutionFailure {
        if (supportedProfiles == null) {
            supportedProfiles = RuleSet.load(RuleSource.bundled()).inventory().supportedProfiles();
        }
        return supportedProfiles;
    }

    /** The fills to write on the given shapes; reads the model only. */
    private Plan plan(Collection<Shape> candidates) {
        Package root = rootModel();
        Profile profile = root == null ? null : OntoUmlProfiles.appliedProfile(root);
        if (profile == null) {
            return new Plan(Map.of(), Set.of(), List.of());
        }
        try {
            OntoUmlProfiles.requireCompatible(profile, supportedProfiles());
        } catch (ExecutionFailure failure) {
            return Plan.failed(failure.getMessage());
        }
        var resolver = new NatureResolver();
        var colors = new IdentityHashMap<Class, Optional<Rgb>>();
        var failed = new IdentityHashMap<Class, Boolean>();
        var paints = new LinkedHashMap<Shape, Rgb>();
        var skipped = new TreeSet<String>();
        var failures = new ArrayList<String>();
        for (Shape shape : candidates) {
            if (!(shape.getElement() instanceof Class type) || failed.containsKey(type)) {
                continue;
            }
            Optional<Rgb> color = colors.get(type);
            if (color == null) {
                try {
                    color = ClassColors.fill(type, resolver);
                } catch (NatureResolver.ResolutionException | IllegalStateException exception) {
                    failed.put(type, true);
                    failures.add(type.getQualifiedName() + ": " + exception.getMessage());
                    continue;
                }
                colors.put(type, color);
            }
            if (color.isEmpty() || Painter.upToDate(shape, color.get())) {
                continue;
            }
            if (shape.eResource() == null || domain.isReadOnly(shape.eResource())) {
                skipped.add(shape.eResource() == null ? "?" : String.valueOf(shape.eResource().getURI()));
                continue;
            }
            paints.put(shape, color.get());
        }
        return new Plan(paints, skipped, failures);
    }

    /** Writes a plan; the caller provides the transaction. */
    private static Report apply(Plan plan, String what) {
        plan.paints().forEach(Painter::paint);
        String message = what + ": " + plan.paints().size() + " class shape(s) painted"
                + (plan.skipped().isEmpty() ? "" : "; read-only diagrams skipped: " + plan.skipped());
        return new Report(plan.paints().size(), plan.skipped(), plan.failures(), message);
    }

    private List<Shape> allShapes() {
        return shapeIndex().values().stream().flatMap(List::stream).toList();
    }

    private Map<Class, List<Shape>> shapeIndex() {
        if (shapes == null) {
            var index = new LinkedHashMap<Class, List<Shape>>();
            for (Resource notation : modelNotationResources()) {
                for (var contents = notation.getAllContents(); contents.hasNext();) {
                    if (contents.next() instanceof Shape shape && shape.isSetElement()
                            && shape.getElement() instanceof Class type) {
                        index.computeIfAbsent(type, key -> new ArrayList<>()).add(shape);
                    }
                }
            }
            shapes = index;
        }
        return shapes;
    }

    /** Direct specializations, by general classifier, over the loaded UML resources. */
    private Map<EObject, Set<Class>> descendantIndex() {
        if (descendants == null) {
            var index = new IdentityHashMap<EObject, Set<Class>>();
            for (Resource resource : List.copyOf(modelSet.getResources())) {
                if (!resource.isLoaded()) {
                    continue;
                }
                for (var contents = resource.getAllContents(); contents.hasNext();) {
                    if (contents.next() instanceof Generalization generalization
                            && generalization.getSpecific() instanceof Class specific) {
                        Object general = generalization.eGet(UMLPackage.Literals.GENERALIZATION__GENERAL, false);
                        if (general instanceof EObject key) {
                            index.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(specific);
                        }
                    }
                }
            }
            descendants = index;
        }
        return descendants;
    }

    private Set<Class> withDescendants(Set<Class> changed) {
        var all = new LinkedHashSet<Class>();
        var pending = new ArrayDeque<>(changed);
        var index = descendantIndex();
        while (!pending.isEmpty()) {
            Class next = pending.removeFirst();
            if (all.add(next)) {
                pending.addAll(index.getOrDefault(next, Set.of()));
            }
        }
        return all;
    }

    // ------------------------------------------------------------------------------------------
    // Edits: a pre-commit trigger
    // ------------------------------------------------------------------------------------------

    private final class Trigger extends ResourceSetListenerImpl {
        Trigger() {
            super(NotificationFilter.NOT_TOUCH);
        }

        @Override
        public boolean isPrecommitOnly() {
            return true;
        }

        @Override
        public Command transactionAboutToCommit(ResourceSetChangeEvent event) {
            // While the editor starts, other services run commands that Papyrus then drops from the
            // undo history and the dirty state; fills found out of date then are reconciled instead.
            if (disposed || !started) {
                return null;
            }
            var changed = new LinkedHashSet<Class>();
            for (Notification notification : event.getNotifications()) {
                classify(notification, changed);
            }
            if (changed.isEmpty() || !isEnabled()) {
                return null;
            }
            triggerCommands++;
            return new RecordingCommand(domain, "OntoUML class colors") {
                @Override
                protected void doExecute() {
                    var affected = withDescendants(changed);
                    var index = shapeIndex();
                    var candidates = new ArrayList<Shape>();
                    for (Class type : affected) {
                        candidates.addAll(index.getOrDefault(type, List.of()));
                    }
                    Plan plan = plan(candidates);
                    plan.paints().forEach(Painter::paint);
                    if (!plan.failures().isEmpty() || !plan.skipped().isEmpty()) {
                        Report report = new Report(plan.paints().size(), plan.skipped(), plan.failures(), null);
                        Display.getDefault().asyncExec(() -> report(report));
                    }
                }
            };
        }
    }

    /** Collects the classes whose fill an edit may change, and drops indexes it makes stale. */
    private void classify(Notification notification, Set<Class> changed) {
        Object notifier = notification.getNotifier();
        Object feature = notification.getFeature();
        if (notifier instanceof Resource) {
            if (notification.getFeatureID(Resource.class) != Resource.RESOURCE__CONTENTS) {
                return;
            }
            for (Object value : values(notification)) {
                if (value instanceof Diagram diagram) {
                    shapes = null;
                    collectShapes(diagram, changed);
                } else if (value instanceof EObject object && !(value instanceof EAnnotation)) {
                    if (NatureResolver.isClassApplication(object)
                            && UMLUtil.getBaseElement(object) instanceof Class base) {
                        changed.add(base);
                    } else if (object instanceof Element) {
                        descendants = null;
                    }
                }
            }
            return;
        }
        if (!(notifier instanceof EObject object) || feature == Painter.FILL || feature == Painter.GRADIENT
                || feature == Painter.TRANSPARENCY || notifier instanceof EAnnotation
                || notifier instanceof java.util.Map.Entry) {
            return;
        }
        if (object instanceof View view) {
            if (feature == NotationPackage.Literals.VIEW__ELEMENT) {
                shapes = null;
                if (notification.getNewValue() instanceof Class type && view instanceof Shape) {
                    changed.add(type);
                }
            } else if (feature == NotationPackage.Literals.VIEW__PERSISTED_CHILDREN
                    || feature == NotationPackage.Literals.VIEW__TRANSIENT_CHILDREN) {
                shapes = null;
                for (Object value : values(notification)) {
                    if (value instanceof View child) {
                        collectShapes(child, changed);
                    }
                }
            }
            return;
        }
        if (object instanceof Generalization generalization) {
            descendants = null;
            if (generalization.getSpecific() instanceof Class specific) {
                changed.add(specific);
            }
            if (notification.getOldValue() instanceof Class old) {
                changed.add(old);
            }
            return;
        }
        if (object instanceof Class type && feature == UMLPackage.Literals.CLASSIFIER__GENERALIZATION) {
            descendants = null;
            changed.add(type);
            return;
        }
        if (!(object instanceof Element) && NatureResolver.isClassApplication(object)) {
            if (UMLUtil.getBaseElement(object) instanceof Class base) {
                changed.add(base);
            }
            if (notification.getOldValue() instanceof Class old) {
                changed.add(old);
            }
            if (notification.getNewValue() instanceof Class added) {
                changed.add(added);
            }
        }
    }

    private static List<Object> values(Notification notification) {
        var values = new ArrayList<Object>();
        for (Object value : new Object[] { notification.getNewValue(), notification.getOldValue() }) {
            if (value instanceof Collection<?> many) {
                values.addAll(many);
            } else if (value != null) {
                values.add(value);
            }
        }
        return values;
    }

    private static void collectShapes(View view, Set<Class> changed) {
        if (view instanceof Shape shape && shape.isSetElement() && shape.getElement() instanceof Class type) {
            changed.add(type);
        }
        for (var contents = view.eAllContents(); contents.hasNext();) {
            if (contents.next() instanceof Shape shape && shape.isSetElement() && shape.getElement() instanceof Class type) {
                changed.add(type);
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Loading: reconciliation without an undo entry
    // ------------------------------------------------------------------------------------------

    private final class LoadListener extends AdapterImpl {
        @Override
        public void notifyChanged(Notification notification) {
            if (disposed) {
                return;
            }
            if (notification.getNotifier() instanceof ResourceSet
                    && notification.getFeatureID(ResourceSet.class) == ResourceSet.RESOURCE_SET__RESOURCES) {
                for (Object value : values(notification)) {
                    if (value instanceof Resource resource && notification.getEventType() != Notification.REMOVE
                            && notification.getEventType() != Notification.REMOVE_MANY
                            && !resource.eAdapters().contains(this)) {
                        resource.eAdapters().add(this);
                        if (resource.isLoaded()) {
                            loaded();
                        }
                    }
                }
            } else if (notification.getNotifier() instanceof Resource
                    && notification.getFeatureID(Resource.class) == Resource.RESOURCE__IS_LOADED) {
                loaded();
            }
        }

        private void loaded() {
            descendants = null;
            shapes = null;
            scheduleReconcile();
        }
    }

    private void scheduleReconcile() {
        if (reconcileScheduled || disposed) {
            return;
        }
        reconcileScheduled = true;
        Display.getDefault().asyncExec(() -> {
            reconcileScheduled = false;
            started = true;
            reconcileQuietly();
        });
    }

    /**
     * Brings the loaded notation up to date without an undo entry. Writes nothing when it already
     * is; otherwise marks the editor dirty and reports on the status line.
     */
    public Report reconcileQuietly() {
        if (disposed || !isEnabled()) {
            return null;
        }
        try {
            Plan[] planned = new Plan[1];
            domain.runExclusive(() -> planned[0] = plan(allShapes()));
            Plan plan = planned[0];
            if (plan.paints().isEmpty()) {
                if (!plan.failures().isEmpty() || !plan.skipped().isEmpty()) {
                    return report(new Report(0, plan.skipped(), plan.failures(), null));
                }
                return null;
            }
            dirtyPart.dirty = true;
            Report[] result = new Report[1];
            GMFUnsafe.write(domain, () -> result[0] = apply(plan,
                    "OntoUML class colors updated to the current natures; save to keep them"));
            return report(result[0]);
        } catch (InterruptedException | org.eclipse.emf.transaction.RollbackException | RuntimeException exception) {
            log(IStatus.ERROR, "OntoUML class coloring could not reconcile the diagrams", exception);
            return report(new Report(0, Set.of(), List.of(String.valueOf(exception.getMessage())), null));
        }
    }

    // ------------------------------------------------------------------------------------------
    // Reporting, dirty state, tests
    // ------------------------------------------------------------------------------------------

    private Report report(Report report) {
        lastReport = report;
        String error = report.failures().isEmpty() ? null
                : "OntoUML coloring failed; affected fills were left unchanged: " + String.join("; ", report.failures());
        if (error != null) {
            log(IStatus.ERROR, error, null);
        }
        if (!report.skipped().isEmpty()) {
            log(IStatus.WARNING, "OntoUML coloring skipped read-only diagrams: " + report.skipped(), null);
        }
        try {
            var editor = registry.getService(IMultiDiagramEditor.class);
            var status = editor.getEditorSite().getActionBars().getStatusLineManager();
            if (error != null) {
                status.setErrorMessage(error);
            } else {
                status.setErrorMessage(null);
                status.setMessage(report.message());
            }
        } catch (ServiceException | RuntimeException exception) {
            // no editor UI (headless): the log has it
        }
        return report;
    }

    private static void log(int severity, String message, Throwable exception) {
        ILog.of(ColoringService.class).log(new Status(severity, BUNDLE, message, exception));
    }

    /** The last report: what the status line showed. For tests and diagnostics. */
    public Report lastReport() {
        return lastReport;
    }

    /** Whether fills were reconciled without an undo entry and not yet saved. For tests. */
    public boolean reconciled() {
        return dirtyPart.dirty;
    }

    /** How many trigger commands this service has returned. For tests. */
    public int triggerCommands() {
        return triggerCommands;
    }

    /** The fill the scheme gives a class now, or empty for none. For tests. */
    public Optional<Rgb> computed(Class type) {
        return ClassColors.fill(type, new NatureResolver());
    }

    /** Reports fills reconciled without an undo entry as unsaved, until the next save. */
    private static final class DirtyPart implements ISaveablePart {
        volatile boolean dirty;

        @Override
        public boolean isDirty() {
            return dirty;
        }

        @Override
        public void doSave(IProgressMonitor monitor) {
            dirty = false; // the model set saves the notation itself
        }

        @Override
        public void doSaveAs() {
            dirty = false;
        }

        @Override
        public boolean isSaveAsAllowed() {
            return false;
        }

        @Override
        public boolean isSaveOnCloseNeeded() {
            return dirty;
        }
    }
}
