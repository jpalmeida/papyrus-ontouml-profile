package org.example.ontouml.validation.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.eclipse.emf.ecore.EClass;
import org.eclipse.epsilon.common.parse.Region;
import org.eclipse.epsilon.evl.EvlModule;
import org.eclipse.epsilon.evl.dom.Constraint;
import org.eclipse.epsilon.evl.dom.ConstraintContext;
import org.eclipse.uml2.uml.UMLPackage;

/**
 * The machine-readable list of rules that the engine, the plug-in's constraint descriptors and the
 * parity tests share. IDs, engines, sources, contexts and messages are generated from the rule
 * files; a small hand-written overlay adds each rule's target metaclass and, optionally, severity
 * and description. Generation fails on a rule the generator cannot account for, a duplicated ID, a
 * message that cannot be extracted, an overlay entry for an unknown rule, or a rule without a
 * target metaclass.
 */
public final class RuleInventory {
    /**
     * The code of the diagnostic that reports a validation that could not run. No rule may use it,
     * so a failure is never mistaken for a rule finding.
     */
    public static final String EXECUTION_FAILURE_ID = "ontoumlExecutionFailure";

    /** "-- message <invariant>: <text>" lines of a Complete OCL document. */
    static final Pattern OCL_MESSAGE = Pattern.compile("(?m)^\\s*--\\s*message\\s+(\\w+)\\s*:\\s*(.+?)\\s*$");
    private static final Pattern OCL_CONTEXT = Pattern.compile("^\\s*context\\s+(\\w+)");
    private static final Pattern OCL_INVARIANT = Pattern.compile("^\\s*inv\\s+(\\w+)\\s*:");
    private static final Pattern EVL_RULE = Pattern.compile("^\\s*(?:@\\w+\\s+)*(?:constraint|critique)\\s+(\\w+)");

    private final Map<String, Object> ruleSet;
    private final List<Rule> rules;
    private final Map<String, Rule> byId = new LinkedHashMap<>();

    private RuleInventory(Map<String, Object> ruleSet, List<Rule> rules) {
        this.ruleSet = ruleSet;
        this.rules = List.copyOf(rules);
        rules.forEach(rule -> byId.put(rule.id(), rule));
    }

    public List<Rule> rules() {
        return rules;
    }

    public Rule rule(String id) {
        return byId.get(id);
    }

    public String name() {
        return String.valueOf(ruleSet.get("name"));
    }

    /** The rule-set version, as declared in the overlay. */
    public String version() {
        return String.valueOf(ruleSet.get("version"));
    }

    /** URIs of the OntoUML profile versions these rules support. */
    @SuppressWarnings("unchecked")
    public List<String> supportedProfiles() {
        Object profiles = ruleSet.get("profiles");
        return profiles instanceof List<?> list ? (List<String>) list : List.of();
    }

    /** Reads a generated inventory, as written by {@link #toJson()}. */
    @SuppressWarnings("unchecked")
    public static RuleInventory read(String json) {
        var root = (Map<String, Object>) Json.parse(json);
        var rules = new ArrayList<Rule>();
        for (Object entry : (List<Object>) root.get("rules")) {
            var rule = (Map<String, Object>) entry;
            rules.add(new Rule((String) rule.get("id"), Rule.Engine.valueOf((String) rule.get("engine")),
                    (String) rule.get("source"), (String) rule.get("context"), (String) rule.get("message"),
                    (String) rule.get("target"), Rule.Severity.parse((String) rule.get("severity")),
                    (String) rule.get("description")));
        }
        return new RuleInventory((Map<String, Object>) root.get("ruleSet"), rules);
    }

    public String toJson() {
        var root = new LinkedHashMap<String, Object>();
        root.put("comment", "Generated from " + RuleSource.OCL + ", " + RuleSource.EVL + " and "
                + RuleSource.OVERLAY + ". Do not edit; regenerate with: mvn -q compile exec:java"
                + " \"-Dexec.args=inventory rules\"");
        root.put("ruleSet", ruleSet);
        var entries = new ArrayList<Object>();
        for (Rule rule : rules) {
            var entry = new LinkedHashMap<String, Object>();
            entry.put("id", rule.id());
            entry.put("engine", rule.engine().name());
            entry.put("source", rule.source());
            entry.put("context", rule.context());
            entry.put("target", rule.target());
            entry.put("severity", rule.severity().label());
            entry.put("message", rule.message());
            entry.put("description", rule.description());
            entries.add(entry);
        }
        root.put("rules", entries);
        return Json.write(root);
    }

    /** Generates the inventory from the rule files and the overlay of a rule source. */
    public static RuleInventory generate(RuleSource source) throws IOException, InventoryException {
        var generated = new ArrayList<Rule>();
        generated.addAll(oclRules(source.read(RuleSource.OCL)));
        generated.addAll(evlRules(source.read(RuleSource.EVL), source.location(RuleSource.EVL)));
        var ids = new LinkedHashSet<String>();
        for (Rule rule : generated) {
            if (!ids.add(rule.id())) {
                throw new InventoryException("Duplicated rule ID " + rule.id());
            }
            if (rule.id().equals(EXECUTION_FAILURE_ID)) {
                throw new InventoryException("The rule ID " + EXECUTION_FAILURE_ID + " is reserved");
            }
        }
        return merge(generated, source.read(RuleSource.OVERLAY));
    }

    @SuppressWarnings("unchecked")
    private static RuleInventory merge(List<Rule> generated, String overlayJson) throws InventoryException {
        Map<String, Object> overlay;
        try {
            overlay = (Map<String, Object>) Json.parse(overlayJson);
        } catch (RuntimeException exception) {
            throw new InventoryException("Invalid overlay " + RuleSource.OVERLAY + ": " + exception.getMessage());
        }
        var ruleSet = (Map<String, Object>) overlay.get("ruleSet");
        if (ruleSet == null || !(ruleSet.get("version") instanceof String)
                || !(ruleSet.get("profiles") instanceof List<?> profiles) || profiles.isEmpty()) {
            throw new InventoryException("The overlay must declare ruleSet.version and ruleSet.profiles");
        }
        var entries = (Map<String, Object>) overlay.getOrDefault("rules", Map.of());
        var known = new LinkedHashSet<String>();
        generated.forEach(rule -> known.add(rule.id()));
        for (String id : entries.keySet()) {
            if (!known.contains(id)) {
                throw new InventoryException("The overlay names " + id + ", which is not a rule in "
                        + RuleSource.OCL + " or " + RuleSource.EVL);
            }
        }
        var merged = new ArrayList<Rule>();
        for (Rule rule : generated) {
            var entry = (Map<String, Object>) entries.get(rule.id());
            if (entry == null || !(entry.get("target") instanceof String target)) {
                throw new InventoryException("The overlay gives no target metaclass for rule " + rule.id());
            }
            if (!(UMLPackage.eINSTANCE.getEClassifier(target) instanceof EClass)) {
                throw new InventoryException("The target " + target + " of rule " + rule.id()
                        + " is not a UML metaclass");
            }
            for (String key : entry.keySet()) {
                if (!List.of("target", "severity", "description").contains(key)) {
                    throw new InventoryException("Unknown overlay field " + key + " for rule " + rule.id());
                }
            }
            Rule.Severity severity;
            try {
                severity = entry.get("severity") == null ? Rule.Severity.ERROR
                        : Rule.Severity.parse((String) entry.get("severity"));
            } catch (IllegalArgumentException exception) {
                throw new InventoryException("Unknown severity " + entry.get("severity") + " for rule " + rule.id());
            }
            String description = entry.get("description") instanceof String text ? text : rule.message();
            merged.add(new Rule(rule.id(), rule.engine(), rule.source(), rule.context(), rule.message(),
                    target, severity, description));
        }
        return new RuleInventory(ruleSet, merged);
    }

    /** Invariants and their "-- message" comments, in document order. */
    static List<Rule> oclRules(String document) throws InventoryException {
        var messages = oclMessages(document);
        var rules = new ArrayList<Rule>();
        String context = null;
        for (String line : document.split("\n", -1)) {
            String code = line.contains("--") ? line.substring(0, line.indexOf("--")) : line;
            Matcher matcher = OCL_CONTEXT.matcher(code);
            if (matcher.find()) {
                context = matcher.group(1);
            }
            matcher = OCL_INVARIANT.matcher(code);
            if (matcher.find()) {
                String id = matcher.group(1);
                String message = messages.remove(id);
                if (message == null) {
                    throw new InventoryException("No \"-- message " + id + ":\" comment for OCL invariant " + id);
                }
                if (context == null) {
                    throw new InventoryException("OCL invariant " + id + " has no context");
                }
                rules.add(new Rule(id, Rule.Engine.OCL, RuleSource.OCL, context, message, null, null, null));
            }
        }
        if (!messages.isEmpty()) {
            throw new InventoryException("Message comments for unknown OCL invariants: " + messages.keySet());
        }
        return rules;
    }

    /** The "-- message" comments of a Complete OCL document, by invariant name. */
    static Map<String, String> oclMessages(String document) throws InventoryException {
        var messages = new LinkedHashMap<String, String>();
        Matcher matcher = OCL_MESSAGE.matcher(document);
        while (matcher.find()) {
            if (messages.put(matcher.group(1), matcher.group(2)) != null) {
                throw new InventoryException("Two message comments for OCL invariant " + matcher.group(1));
            }
        }
        return messages;
    }

    /** Constraints and critiques of an EVL module, in document order, with their message text. */
    static List<Rule> evlRules(String document, String location) throws InventoryException {
        var module = new EvlModule();
        try {
            if (!module.parse(document) || !module.getParseProblems().isEmpty()) {
                throw new InventoryException("Invalid EVL in " + location + ": " + module.getParseProblems());
            }
        } catch (InventoryException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new InventoryException("Invalid EVL in " + location + ": " + exception.getMessage());
        }
        String[] lines = document.split("\n", -1);
        var rules = new ArrayList<Rule>();
        for (ConstraintContext context : module.getDeclaredConstraintContexts()) {
            String type = context.getTypeName();
            String contextName = type.contains("!") ? type.substring(type.indexOf('!') + 1) : type;
            for (Constraint constraint : context.getConstraints()) {
                String id = constraint.getName();
                if (constraint.getMessageBlock() == null) {
                    throw new InventoryException("EVL constraint " + id + " has no message");
                }
                String message = messageTemplate(text(lines, constraint.getMessageBlock().getRegion()));
                if (message == null) {
                    throw new InventoryException("Cannot extract the message of EVL constraint " + id);
                }
                rules.add(new Rule(id, Rule.Engine.EVL, RuleSource.EVL, contextName, message, null, null, null));
            }
        }
        // Every constraint written in the file must have been parsed into a context.
        var written = new ArrayList<String>();
        for (String line : lines) {
            String code = line.contains("//") ? line.substring(0, line.indexOf("//")) : line;
            Matcher matcher = EVL_RULE.matcher(code);
            if (matcher.find()) {
                written.add(matcher.group(1));
            }
        }
        var parsed = rules.stream().map(Rule::id).toList();
        if (!written.equals(parsed)) {
            var missing = new ArrayList<>(written);
            missing.removeAll(parsed);
            throw new InventoryException("EVL rules missing from the generated inventory: "
                    + (missing.isEmpty() ? written : missing));
        }
        return rules;
    }

    /** The source text of a region: lines count from 1, columns from 0. */
    private static String text(String[] lines, Region region) {
        if (region == null) {
            return null;
        }
        int startLine = region.getStart().getLine() - 1;
        int endLine = region.getEnd().getLine() - 1;
        var builder = new StringBuilder();
        for (int line = startLine; line <= endLine && line < lines.length; line++) {
            String text = lines[line];
            int from = line == startLine ? Math.min(region.getStart().getColumn(), text.length()) : 0;
            int to = line == endLine ? Math.min(region.getEnd().getColumn(), text.length()) : text.length();
            builder.append(text, from, Math.max(from, to)).append(line == endLine ? "" : "\n");
        }
        return builder.toString();
    }

    /**
     * The literal parts of an EVL message expression, with "…" for each computed part; null when
     * the expression has no string literal.
     */
    static String messageTemplate(String expression) {
        if (expression == null) {
            return null;
        }
        String body = expression.trim().replaceFirst("^message\\s*:", "").trim();
        var parts = new ArrayList<String>();
        var current = new StringBuilder();
        int depth = 0;
        for (int index = 0; index < body.length(); index++) {
            char next = body.charAt(index);
            if (next == '"' || next == '\'') {
                int end = index + 1;
                while (end < body.length() && body.charAt(end) != next) {
                    end += body.charAt(end) == '\\' ? 2 : 1;
                }
                current.append(body, index, Math.min(end + 1, body.length()));
                index = end;
            } else if (next == '(' || next == '[' || next == '{') {
                depth++;
                current.append(next);
            } else if (next == ')' || next == ']' || next == '}') {
                depth--;
                current.append(next);
            } else if (next == '+' && depth == 0) {
                parts.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(next);
            }
        }
        parts.add(current.toString().trim());
        var template = new StringBuilder();
        boolean literal = false;
        for (String part : parts) {
            if (part.length() >= 2 && (part.startsWith("\"") && part.endsWith("\"")
                    || part.startsWith("'") && part.endsWith("'"))) {
                template.append(unescape(part.substring(1, part.length() - 1)));
                literal = true;
            } else if (!template.toString().endsWith("…")) {
                template.append('…');
            }
        }
        return literal ? template.toString() : null;
    }

    private static String unescape(String literal) {
        var builder = new StringBuilder();
        for (int index = 0; index < literal.length(); index++) {
            char next = literal.charAt(index);
            if (next == '\\' && index + 1 < literal.length()) {
                char escaped = literal.charAt(++index);
                builder.append(escaped == 'n' ? '\n' : escaped == 't' ? '\t' : escaped);
            } else {
                builder.append(next);
            }
        }
        return builder.toString();
    }

    /** Problems in the rule files or the overlay that must fail the build. */
    public static final class InventoryException extends Exception {
        private static final long serialVersionUID = 1L;

        public InventoryException(String message) {
            super(message);
        }
    }

    /** IDs in document order: OCL first, then EVL. */
    public List<String> ids() {
        return Collections.unmodifiableList(new ArrayList<>(byId.keySet()));
    }
}
