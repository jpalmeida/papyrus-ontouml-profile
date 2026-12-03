package org.example.profile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.example.ontouml.validation.core.Rule;
import org.example.ontouml.validation.core.RuleInventory;
import org.example.ontouml.validation.core.RuleSource;

/**
 * Writes the Papyrus adapter's plugin.xml: the template with one EMF Validation constraint
 * descriptor per rule of the inventory. The descriptors are never edited by hand.
 */
final class ConstraintDescriptors {
    private static final String BUNDLE = "org.example.ontouml.validation.papyrus";

    private ConstraintDescriptors() {
    }

    static void write(Path rules, Path template, Path output) throws IOException, RuleInventory.InventoryException {
        RuleInventoryFile.check(rules);
        var inventory = RuleInventory.read(Files.readString(rules.resolve(RuleSource.INVENTORY), StandardCharsets.UTF_8));
        var constraints = new StringBuilder();
        int code = 1;
        for (Rule rule : inventory.rules()) {
            constraints.append("            <constraint\n")
                    .append("                  id=\"").append(rule.id()).append("\"\n")
                    .append("                  name=\"").append(rule.id()).append("\"\n")
                    .append("                  lang=\"Java\"\n")
                    .append("                  class=\"").append(BUNDLE).append(".RuleConstraint\"\n")
                    .append("                  mode=\"Batch\"\n")
                    .append("                  severity=\"").append(severity(rule.severity())).append("\"\n")
                    .append("                  statusCode=\"").append(code++).append("\">\n")
                    .append("               <description>").append(cdata(rule.engine() + " rule in " + rule.source()
                            + ", context " + rule.context() + ". " + rule.description())).append("</description>\n")
                    .append("               <message><![CDATA[{0}]]></message>\n")
                    .append("               <target class=\"").append(rule.target()).append("\"/>\n")
                    .append("            </constraint>\n");
        }
        String text = Files.readString(template, StandardCharsets.UTF_8)
                .replace("<!-- @GENERATED@ -->", "<!-- Generated from " + template.getFileName() + " and "
                        + RuleSource.INVENTORY + " by ConstraintDescriptors. Do not edit. -->")
                .replace("@CONSTRAINTS@\n", constraints.toString())
                .replace("@RULESET@", inventory.name() + " rule set " + inventory.version())
                .replace("@PROFILES@", String.join(", ", inventory.supportedProfiles()))
                .replace("@FAILURE@", RuleInventory.EXECUTION_FAILURE_ID)
                .replace("@FAILURE_CODE@", "1000");
        Files.createDirectories(output.toAbsolutePath().getParent());
        Files.writeString(output, text, StandardCharsets.UTF_8);
    }

    private static String severity(Rule.Severity severity) {
        return switch (severity) {
            case ERROR -> "ERROR";
            case WARNING -> "WARNING";
            case INFO -> "INFO";
        };
    }

    private static String cdata(String text) {
        return "<![CDATA[" + text.replace("]]>", "]]]]><![CDATA[>") + "]]>";
    }
}
