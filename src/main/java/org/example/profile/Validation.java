package org.example.profile;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.emf.common.util.Diagnostic;
import org.eclipse.emf.ecore.EDataType;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.emf.ecore.EValidator;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.util.Diagnostician;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.example.ontouml.validation.core.ElementLabels;
import org.example.ontouml.validation.core.Finding;
import org.example.ontouml.validation.core.OntoUmlProfiles;
import org.example.ontouml.validation.core.RuleSet;
import org.example.ontouml.validation.core.RuleSource;
import org.example.ontouml.validation.core.ValidationEngine;

/**
 * The CLI host of the shared validation engine: it runs UML2's own well-formedness checks and the
 * OntoUML rules on a saved model and formats every finding as one line. Its findings include those
 * in referenced models. The model is only read: effective natures come from the engine's resolver.
 */
final class Validation {
    static final String PROFILE = OntoUmlProfiles.NAME;

    static List<String> run(Resource resource, Path rules) throws Exception {
        var ruleSet = RuleSet.load(RuleSource.directory(rules));
        var evaluation = ValidationEngine.evaluate(resource, ruleSet, rule -> true, ValidationEngine.Progress.NONE);
        var findings = new ArrayList<String>();
        checkUml(evaluation.scope(), findings);
        for (Finding finding : evaluation.findings()) {
            findings.add(format(finding));
        }
        return findings;
    }

    /** One line: engine, rule ID, the element in brackets, then the message. */
    static String format(Finding finding) {
        return finding.engine() + " " + finding.ruleId() + " [" + label(finding.target()) + "] " + finding.message();
    }

    /**
     * Runs UML2's own well-formedness checks, the ones Papyrus runs under Validation → Validate
     * model, on every model element and stereotype application, and reports their errors. These
     * catch broken UML that the OntoUML rules take for granted, such as an association without
     * ends. Warnings are left to Papyrus.
     */
    private static void checkUml(List<Resource> resources, List<String> findings) {
        Map<Object, Object> context = new HashMap<>();
        context.put(EValidator.SubstitutionLabelProvider.class, new EValidator.SubstitutionLabelProvider() {
            @Override
            public String getObjectLabel(EObject object) {
                return label(object);
            }

            @Override
            public String getFeatureLabel(EStructuralFeature feature) {
                return feature.getName();
            }

            @Override
            public String getValueLabel(EDataType type, Object value) {
                return EcoreUtil.convertToString(type, value);
            }
        });
        for (Resource resource : resources) {
            for (EObject root : resource.getContents()) {
                collectErrors(Diagnostician.INSTANCE.validate(root, context), findings);
            }
        }
    }

    private static void collectErrors(Diagnostic diagnostic, List<String> findings) {
        if (diagnostic.getChildren().isEmpty()) {
            if (diagnostic.getSeverity() == Diagnostic.ERROR) {
                Object subject = diagnostic.getData().isEmpty() ? null : diagnostic.getData().get(0);
                String where = subject instanceof EObject element ? label(element) : "model";
                findings.add("UML wellFormedness [" + where + "] " + diagnostic.getMessage());
            }
            return;
        }
        diagnostic.getChildren().forEach(child -> collectErrors(child, findings));
    }

    /** A readable name for a finding: the element itself, or the element a stereotype decorates. */
    static String label(EObject object) {
        return ElementLabels.label(object);
    }
}
