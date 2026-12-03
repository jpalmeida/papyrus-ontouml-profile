package org.example.ontouml.validation.core;

import java.util.Locale;

/**
 * One entry of the rule inventory. ID, engine, source, context and message are generated from the
 * rule files; target metaclass, severity and description come from the hand-written overlay.
 *
 * @param id          the rule name in the OCL or EVL source, unique across both
 * @param engine      OCL or EVL
 * @param source      file name of the rule source, such as ontouml.ocl
 * @param context     the rule's context: a stereotype or UML metaclass name
 * @param message     the rule's message; for EVL messages that are computed, the literal parts with
 *                    "…" for the computed ones
 * @param target      the UML metaclass that the rule's framework descriptor targets
 * @param severity    error unless the overlay says otherwise
 * @param description descriptor text; the message unless the overlay gives one
 */
public record Rule(String id, Engine engine, String source, String context, String message,
        String target, Severity severity, String description) {

    public enum Engine {
        OCL, EVL
    }

    public enum Severity {
        ERROR, WARNING, INFO;

        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Severity parse(String value) {
            return valueOf(value.toUpperCase(Locale.ROOT));
        }
    }
}
