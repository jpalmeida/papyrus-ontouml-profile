package org.example.ontouml.validation.core;

/**
 * A validation that could not be carried out: never a rule finding, and never a clean result. The
 * message names the failing operation, rule or resource; {@link #resource()} identifies the
 * affected resource or profile where there is one.
 */
public class ExecutionFailure extends Exception {
    private static final long serialVersionUID = 1L;

    public enum Kind {
        /** No OntoUML profile, or one that the resolver and rules cannot use. */
        INCOMPATIBLE_PROFILE,
        /** More than one physical copy of the OntoUML profile in the evaluation scope. */
        MULTIPLE_PROFILE_COPIES,
        /** A missing resource or an unresolved reference needed for evaluation. */
        UNRESOLVED_RESOURCE,
        /** A shipped rule that does not parse, or a rule inventory that does not match the rules. */
        RULE_SYNTAX,
        /** An exception raised while a rule was evaluated. */
        ENGINE
    }

    private final Kind kind;
    private final String resource;

    public ExecutionFailure(Kind kind, String message, String resource) {
        this(kind, message, resource, null);
    }

    public ExecutionFailure(Kind kind, String message, String resource, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.resource = resource;
    }

    public Kind kind() {
        return kind;
    }

    /** The URI of the affected resource or profile, or null. */
    public String resource() {
        return resource;
    }
}
