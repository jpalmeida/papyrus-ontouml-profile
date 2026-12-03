package org.example.ontouml.validation.papyrus;

import java.util.LinkedHashSet;
import java.util.Set;

import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Status;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.validation.service.ConstraintRegistry;
import org.eclipse.emf.validation.service.IConstraintDescriptor;
import org.eclipse.emf.validation.service.ModelValidationService;
import org.eclipse.uml2.uml.Element;
import org.eclipse.uml2.uml.Package;
import org.example.ontouml.validation.core.ExecutionFailure;
import org.example.ontouml.validation.core.OntoUmlProfiles;
import org.example.ontouml.validation.core.Rule;
import org.example.ontouml.validation.core.RuleInventory;
import org.example.ontouml.validation.core.RuleSet;
import org.example.ontouml.validation.core.RuleSource;

/** The rules as this bundle ships them, and their EMF Validation identities. */
final class PapyrusRules {
    static final String BUNDLE_ID = "org.example.ontouml.validation.papyrus";

    /** Rule ID of the execution-failure diagnostic: distinct from every rule (see the inventory check). */
    static final String EXECUTION_FAILURE = RuleInventory.EXECUTION_FAILURE_ID;

    private static RuleSet rules;
    private static ExecutionFailure rulesFailure;

    private PapyrusRules() {
    }

    /** The bundled rule files and inventory: text only, shared between runs. */
    static synchronized RuleSet rules() throws ExecutionFailure {
        if (rules == null && rulesFailure == null) {
            try {
                rules = RuleSet.load(RuleSource.bundled());
            } catch (ExecutionFailure failure) {
                rulesFailure = failure;
            }
        }
        if (rulesFailure != null) {
            throw rulesFailure;
        }
        return rules;
    }

    /** The fully qualified ID of a rule's constraint descriptor. */
    static String descriptorId(String ruleId) {
        return BUNDLE_ID + "." + ruleId;
    }

    /** The rule ID of a constraint descriptor ID of this bundle. */
    static String ruleId(String descriptorId) {
        String prefix = BUNDLE_ID + ".";
        return descriptorId != null && descriptorId.startsWith(prefix) ? descriptorId.substring(prefix.length())
                : descriptorId;
    }

    /**
     * The rules whose constraints are enabled in the framework's constraint selection, now. The
     * framework registers XML-declared descriptors lazily, so they are loaded first.
     */
    static Set<String> enabledRules(RuleSet rules) {
        ModelValidationService.getInstance().loadXmlConstraintDeclarations();
        var enabled = new LinkedHashSet<String>();
        for (Rule rule : rules.inventory().rules()) {
            IConstraintDescriptor descriptor = ConstraintRegistry.getInstance().getDescriptor(descriptorId(rule.id()));
            if (descriptor != null && descriptor.isEnabled()) {
                enabled.add(rule.id());
            }
        }
        return enabled;
    }

    /**
     * Whether an element belongs to a model whose root package applies a profile named OntoUML,
     * compatible or not. Cheap: it walks up the containment and reads the applied profiles.
     */
    static boolean isOntoUmlModel(Object object) {
        if (!(object instanceof Element element) || element.eIsProxy()) {
            return false;
        }
        EObject root = EcoreUtil.getRootContainer(element);
        return root instanceof Package pkg && OntoUmlProfiles.appliedProfile(pkg) != null;
    }

    static void log(int severity, String message, Throwable exception) {
        ILog.of(PapyrusRules.class).log(new Status(severity, BUNDLE_ID, message, exception));
    }

    static void logError(String message, Throwable exception) {
        log(IStatus.ERROR, message, exception);
    }
}
