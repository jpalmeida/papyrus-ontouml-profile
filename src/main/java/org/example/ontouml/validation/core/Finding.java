package org.example.ontouml.validation.core;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.util.EcoreUtil;

/**
 * One violation of one rule. The target is the original semantic element that owns the problem: the
 * base element of a stereotype application, or the UML element itself. Labels are not identities;
 * compare findings by rule ID and target.
 *
 * @param ruleId      stable identity from the rule inventory
 * @param engine      the language the rule is written in
 * @param severity    from the rule inventory
 * @param message     the rule's message for this target, without the rule ID
 * @param target      the original element, never a copy
 */
public record Finding(String ruleId, Rule.Engine engine, Rule.Severity severity, String message,
        EObject target) {

    /** The URI of the resource that holds the target, or null. */
    public String resourceUri() {
        return target.eResource() == null ? null : String.valueOf(target.eResource().getURI());
    }

    /** The URI of the target, including its fragment, or null when it is not in a resource. */
    public String elementUri() {
        return target.eResource() == null ? null : String.valueOf(EcoreUtil.getURI(target));
    }
}
