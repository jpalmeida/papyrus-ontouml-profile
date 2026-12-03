package org.example.ontouml.validation.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EEnum;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EPackage;
import org.eclipse.emf.ecore.impl.EPackageRegistryImpl;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.epsilon.emc.emf.InMemoryEmfModel;
import org.eclipse.epsilon.eol.execute.context.Variable;
import org.eclipse.epsilon.eol.types.EolSet;
import org.eclipse.epsilon.evl.EvlModule;
import org.eclipse.epsilon.evl.dom.ConstraintContext;
import org.eclipse.epsilon.evl.execute.UnsatisfiedConstraint;
import org.eclipse.ocl.OCLInput;
import org.eclipse.ocl.ecore.Constraint;
import org.eclipse.ocl.ecore.OCL;
import org.eclipse.uml2.uml.Package;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.UMLPackage;
import org.eclipse.uml2.uml.util.UMLUtil;

/**
 * Evaluates the OntoUML rules on a model as it stands, read-only. Both hosts call it: the CLI on a
 * model loaded from disk, the Papyrus adapter on the editor's model inside its read transaction.
 * Every rule reads effective natures from one {@link NatureResolver}; nothing is written into the
 * model, no resource is unloaded, and no adapter is left behind.
 *
 * <p>The enabled-rule filter is applied by the engine itself: disabled OCL invariants are not
 * evaluated, and disabled EVL constraints are removed from the module before it runs. Cancellation
 * is checked between phases: scope, OCL, EVL.
 */
public final class ValidationEngine {
    /** The EOL variable through which EVL's natures() reaches the resolver. */
    static final String EVL_NATURES = "ontoumlNatures";

    private ValidationEngine() {
    }

    /** Cancellation and progress between phases. */
    public interface Progress {
        Progress NONE = new Progress() {
        };

        default boolean isCanceled() {
            return false;
        }

        default void phase(String name) {
        }
    }

    /** The modeler cancelled: there is no result to publish. */
    public static final class Cancelled extends Exception {
        private static final long serialVersionUID = 1L;

        Cancelled() {
            super("Validation cancelled");
        }
    }

    /**
     * The result of one evaluation: findings for every element of the evaluation scope, in rule
     * order, each rule and target at most once per message.
     */
    public record Evaluation(Profile profile, List<Resource> scope, List<Finding> findings,
            NatureResolver resolver, Set<String> evaluatedRules) {
    }

    /** The compatible OntoUML profile that the root package of a resource applies, or a failure. */
    public static Profile requireProfile(Resource resource, RuleInventory inventory) throws ExecutionFailure {
        Package root = OntoUmlProfiles.rootPackage(resource);
        if (root == null) {
            throw new ExecutionFailure(ExecutionFailure.Kind.UNRESOLVED_RESOURCE,
                    "Expected a root UML model or package in " + resource.getURI(), String.valueOf(resource.getURI()));
        }
        Profile profile = OntoUmlProfiles.appliedProfile(root);
        if (profile == null) {
            throw new ExecutionFailure(ExecutionFailure.Kind.INCOMPATIBLE_PROFILE,
                    "The root package must apply the defined " + OntoUmlProfiles.NAME + " profile",
                    String.valueOf(resource.getURI()));
        }
        OntoUmlProfiles.requireCompatible(profile, inventory.supportedProfiles());
        return profile;
    }

    public static Evaluation evaluate(Resource resource, RuleSet rules, Predicate<String> enabled,
            Progress progress) throws ExecutionFailure, Cancelled {
        progress.phase("Resolving the OntoUML evaluation scope");
        Profile profile = requireProfile(resource, rules.inventory());
        List<Resource> scope = EvaluationScope.compute(resource, profile);
        checkCanceled(progress);

        var resolver = new NatureResolver();
        var findings = new LinkedHashMap<List<Object>, Finding>();
        var evaluated = new LinkedHashSet<String>();
        try {
            progress.phase("Checking the OntoUML rules written in OCL");
            evaluateOcl(scope, profile, rules, enabled, resolver, findings, evaluated);
            checkCanceled(progress);
            progress.phase("Checking the OntoUML rules written in EVL");
            evaluateEvl(scope, profile, rules, enabled, resolver, findings, evaluated);
            checkCanceled(progress);
        } catch (NatureResolver.ResolutionException exception) {
            throw new ExecutionFailure(ExecutionFailure.Kind.UNRESOLVED_RESOURCE, exception.getMessage(),
                    exception.resource(), exception);
        }
        return new Evaluation(profile, scope, List.copyOf(findings.values()), resolver, Set.copyOf(evaluated));
    }

    private static void checkCanceled(Progress progress) throws Cancelled {
        if (progress.isCanceled()) {
            throw new Cancelled();
        }
    }

    private static void evaluateOcl(List<Resource> scope, Profile profile, RuleSet rules, Predicate<String> enabled,
            NatureResolver resolver, Map<List<Object>, Finding> findings, Set<String> evaluated)
            throws ExecutionFailure {
        Map<String, String> messages;
        try {
            messages = RuleInventory.oclMessages(rules.ocl());
        } catch (RuleInventory.InventoryException exception) {
            throw new ExecutionFailure(ExecutionFailure.Kind.RULE_SYNTAX, exception.getMessage(), RuleSource.OCL);
        }
        EPackage definition = profile.getDefinition();
        var registry = new EPackageRegistryImpl();
        registry.put(definition.getNsURI(), definition);
        var classStereotype = (EClass) definition.getEClassifier(OntoUmlProfiles.CLASS_STEREOTYPE);
        var natures = (EEnum) classStereotype.getEStructuralFeature(OntoUmlProfiles.RESTRICTED_TO).getEType();
        OCL ocl = OCL.newInstance(new ResolverOclEnvironmentFactory(registry, resolver, classStereotype, natures));
        try {
            List<Constraint> invariants;
            try {
                invariants = ocl.parse(new OCLInput(rules.ocl()));
            } catch (Exception exception) {
                throw new ExecutionFailure(ExecutionFailure.Kind.RULE_SYNTAX,
                        "Invalid OCL in " + RuleSource.OCL + ": " + exception.getMessage(), RuleSource.OCL, exception);
            }
            requireInventoryMatches(rules.inventory(), Rule.Engine.OCL,
                    invariants.stream().map(Constraint::getName).toList());
            for (Constraint invariant : invariants) {
                String id = invariant.getName();
                if (!enabled.test(id)) {
                    continue;
                }
                evaluated.add(id);
                Rule rule = rules.inventory().rule(id);
                var context = (EClass) invariant.getConstrainedElements().get(0);
                var query = ocl.createQuery(invariant);
                String message = messages.getOrDefault(id, rule.message());
                try {
                    for (Resource resource : scope) {
                        for (EObject candidate : properContents(resource)) {
                            if (context.isInstance(candidate) && !query.check(candidate)) {
                                add(findings, new Finding(id, Rule.Engine.OCL, rule.severity(), message,
                                        target(candidate)));
                            }
                        }
                    }
                } catch (NatureResolver.ResolutionException exception) {
                    throw exception;
                } catch (RuntimeException exception) {
                    throw new ExecutionFailure(ExecutionFailure.Kind.ENGINE,
                            "The OCL rule " + id + " failed: " + exception, RuleSource.OCL, exception);
                }
            }
        } finally {
            ocl.dispose();
        }
    }

    private static void evaluateEvl(List<Resource> scope, Profile profile, RuleSet rules, Predicate<String> enabled,
            NatureResolver resolver, Map<List<Object>, Finding> findings, Set<String> evaluated)
            throws ExecutionFailure {
        var module = new EvlModule();
        try {
            if (!module.parse(rules.evl()) || !module.getParseProblems().isEmpty()) {
                throw new ExecutionFailure(ExecutionFailure.Kind.RULE_SYNTAX,
                        "Invalid EVL in " + RuleSource.EVL + ": " + module.getParseProblems(), rules.evlLocation());
            }
        } catch (ExecutionFailure failure) {
            throw failure;
        } catch (Exception exception) {
            throw new ExecutionFailure(ExecutionFailure.Kind.RULE_SYNTAX,
                    "Invalid EVL in " + RuleSource.EVL + ": " + exception.getMessage(), rules.evlLocation(), exception);
        }
        var names = new ArrayList<String>();
        for (ConstraintContext context : module.getDeclaredConstraintContexts()) {
            context.getConstraints().forEach(constraint -> names.add(constraint.getName()));
        }
        requireInventoryMatches(rules.inventory(), Rule.Engine.EVL, names);
        // An EVL module runs every constraint it holds: remove the disabled ones first.
        for (ConstraintContext context : module.getConstraintContexts()) {
            context.getConstraints().removeIf(constraint -> !enabled.test(constraint.getName()));
        }
        module.getConstraints().removeIf(constraint -> !enabled.test(constraint.getName()));
        if (module.getConstraints().isEmpty()) {
            return;
        }
        module.getConstraints().forEach(constraint -> evaluated.add(constraint.getName()));

        var model = new ScopeModel(scope, profile.getDefinition());
        model.setExpand(false);
        model.setStoredOnDisposal(false);
        try {
            model.load();
        } catch (Exception exception) {
            throw new ExecutionFailure(ExecutionFailure.Kind.ENGINE,
                    "Cannot prepare the model for EVL: " + exception.getMessage(), rules.evlLocation(), exception);
        }
        var context = module.getContext();
        context.getModelRepository().addModel(model);
        context.getFrameStack().putGlobal(Variable.createReadOnlyVariable(EVL_NATURES, new EvlNatures(resolver)));
        try {
            for (UnsatisfiedConstraint violation : module.execute()) {
                String id = violation.getConstraint().getName();
                Rule rule = rules.inventory().rule(id);
                add(findings, new Finding(id, Rule.Engine.EVL, rule.severity(), violation.getMessage(),
                        target((EObject) violation.getInstance())));
            }
        } catch (Exception exception) {
            NatureResolver.ResolutionException resolution = cause(exception, NatureResolver.ResolutionException.class);
            if (resolution != null) {
                throw resolution;
            }
            String rule = exception instanceof org.eclipse.epsilon.eol.exceptions.EolRuntimeException runtime
                    && runtime.getAst() != null ? " at " + runtime.getAst().getRegion() : "";
            throw new ExecutionFailure(ExecutionFailure.Kind.ENGINE,
                    "The EVL rules failed" + rule + ": " + exception.getMessage(), rules.evlLocation(), exception);
        } finally {
            context.getModelRepository().dispose();
        }
    }

    private static <T extends Throwable> T cause(Throwable throwable, Class<T> type) {
        for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
            if (type.isInstance(cause)) {
                return type.cast(cause);
            }
        }
        return null;
    }

    private static void requireInventoryMatches(RuleInventory inventory, Rule.Engine engine, List<String> parsed)
            throws ExecutionFailure {
        var expected = new LinkedHashSet<String>();
        inventory.rules().stream().filter(rule -> rule.engine() == engine).forEach(rule -> expected.add(rule.id()));
        if (!expected.equals(new LinkedHashSet<>(parsed))) {
            var missing = new LinkedHashSet<>(parsed);
            missing.removeAll(expected);
            var stale = new LinkedHashSet<>(expected);
            stale.removeAll(parsed);
            throw new ExecutionFailure(ExecutionFailure.Kind.RULE_SYNTAX,
                    "The rule inventory does not match the " + engine + " rules: not in the inventory " + missing
                            + ", not in the rules " + stale,
                    RuleSource.INVENTORY);
        }
    }

    private static void add(Map<List<Object>, Finding> findings, Finding finding) {
        findings.putIfAbsent(List.of(finding.ruleId(), finding.target(), finding.message()), finding);
    }

    /** The original semantic element: the base element of a stereotype application. */
    static EObject target(EObject object) {
        EObject base = UMLUtil.getBaseElement(object);
        return base != null ? base : object;
    }

    /** Each object of a resource once, without descending into other resources. */
    static List<EObject> properContents(Resource resource) {
        var contents = new ArrayList<EObject>();
        for (var iterator = EcoreUtil.<EObject>getAllProperContents(resource, false); iterator.hasNext();) {
            contents.add(iterator.next());
        }
        return contents;
    }

    /**
     * The evaluation scope as one Epsilon model. It reads the given resources only, never adds a
     * contents adapter to them (the model cannot change while it is evaluated), and its disposal
     * leaves them, and their resource set, untouched.
     */
    private static final class ScopeModel extends InMemoryEmfModel {
        private final List<Resource> resources;

        ScopeModel(List<Resource> resources, EPackage definition) {
            super("OntoUML", resources.get(0), List.of(definition, UMLPackage.eINSTANCE));
            this.resources = resources;
            // Anything cached while the superclass was being constructed saw only the first resource.
            clearCache();
        }

        @Override
        protected void addContentsAdapter() {
            // The editor's model must not carry Epsilon's adapters.
        }

        @Override
        protected void removeContentsAdapter() {
        }

        /** The scope; the superclass constructor calls in before this class has set it. */
        @Override
        protected List<Resource> getResources() {
            return resources != null ? resources : modelImpl == null ? List.of() : List.of(modelImpl);
        }

        @Override
        public boolean owns(Object object) {
            return object instanceof EObject element && getResources().contains(element.eResource());
        }

        @Override
        protected Collection<EObject> allContentsFromModel() {
            var contents = new ArrayList<EObject>();
            for (Resource resource : getResources()) {
                contents.addAll(properContents(resource));
            }
            return contents;
        }

        @Override
        public void disposeModel() {
            // Only this wrapper is discarded: the resources belong to the caller.
        }
    }

    /** The resolver as EVL sees it: nature names of an element, as an EOL set. */
    public static final class EvlNatures {
        private final NatureResolver resolver;

        EvlNatures(NatureResolver resolver) {
            this.resolver = resolver;
        }

        public Set<String> of(Object element) {
            var names = new EolSet<String>();
            names.addAll(resolver.natureNames(element));
            return names;
        }
    }
}
