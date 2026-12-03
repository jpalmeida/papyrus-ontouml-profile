package org.example.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;

import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.Stereotype;
import org.example.ontouml.validation.core.Rule;
import org.example.ontouml.validation.core.RuleInventory;
import org.example.ontouml.validation.core.RuleSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The inventory check that every build runs: the committed rules/ontouml.rules.json is what the rule
 * files and the overlay generate, and generation refuses inconsistent inputs.
 */
class RuleInventoryTest {
    @TempDir
    Path directory;

    @Test
    void committedInventoryIsCurrent() throws Exception {
        RuleInventoryFile.check(Path.of("rules"));
    }

    @Test
    void everyRuleIsInTheInventoryOnce() throws Exception {
        var inventory = RuleInventory.generate(RuleSource.directory(Path.of("rules")));
        var written = new LinkedHashSet<String>();
        for (String file : List.of("rules/ontouml.ocl", "rules/ontouml.evl")) {
            for (String line : Files.readAllLines(Path.of(file))) {
                var matcher = java.util.regex.Pattern.compile("^\\s*(?:constraint|critique|inv)\\s+(\\w+)").matcher(line);
                if (matcher.find()) {
                    written.add(matcher.group(1));
                }
            }
        }
        assertEquals(written, new LinkedHashSet<>(inventory.ids()));
        assertEquals(83, inventory.rules().size(), "update this count when rules are added or removed");
        assertTrue(inventory.rules().stream().allMatch(rule -> rule.severity() == Rule.Severity.ERROR),
                "1.0 assigns error to every rule");
        assertEquals(List.of("https://example.org/uml/profiles/ontouml/1"), inventory.supportedProfiles());
    }

    /** Each rule targets the UML metaclass that its context is, or that its stereotype extends. */
    @Test
    void overlayTargetsMatchTheProfile() throws Exception {
        Profile profile = ProfileBuilder.build(new UmlFiles(), Path.of("profile/ontouml.properties"),
                directory.resolve("OntoUML.profile.uml"));
        var inventory = RuleInventory.generate(RuleSource.directory(Path.of("rules")));
        for (Rule rule : inventory.rules()) {
            Stereotype stereotype = profile.getOwnedStereotype(rule.context());
            String expected = stereotype == null ? rule.context()
                    : stereotype.getAllExtendedMetaclasses().get(0).getName();
            assertEquals(expected, rule.target(), rule.id());
        }
    }

    @Test
    void refusesInconsistentRuleFiles() throws Exception {
        assertRefused(RuleSource.EVL, "constraint classesMustHaveExactlyOneStereotype", "constraint isFirstOrder",
                "Duplicated rule ID isFirstOrder");
        assertRefused(RuleSource.EVL, "constraint orderCompatibleSpecialization", "constraint allowedSupertypes",
                "Duplicated rule ID allowedSupertypes");
        assertRefused(RuleSource.OCL, "-- message isFirstOrder:", "-- isFirstOrder:", "No \"-- message isFirstOrder");
        assertRefused(RuleSource.OVERLAY, "\"rules\": {", "\"rules\": {\n    \"noSuchRule\": {\"target\": \"Class\"},",
                "noSuchRule");
        assertRefused(RuleSource.OVERLAY, "\"isFirstOrder\": {\"target\": \"Class\"},", "", "no target metaclass");
        assertRefused(RuleSource.OVERLAY, "\"isFirstOrder\": {\"target\": \"Class\"}",
                "\"isFirstOrder\": {\"target\": \"Clazz\"}", "not a UML metaclass");
        assertRefused(RuleSource.EVL, "message: \"Every class in an OntoUML model must have exactly one stereotype"
                + " defined in the OntoUML profile.\"", "message: self.name", "Cannot extract the message");
    }

    private void assertRefused(String file, String original, String replacement, String expected) throws Exception {
        Path rules = Files.createTempDirectory(directory, "rules");
        for (String name : List.of(RuleSource.OCL, RuleSource.EVL, RuleSource.OVERLAY)) {
            Files.copy(Path.of("rules", name), rules.resolve(name));
        }
        String text = Files.readString(rules.resolve(file));
        assertTrue(text.contains(original), original);
        Files.writeString(rules.resolve(file), text.replace(original, replacement));
        var exception = assertThrows(RuleInventory.InventoryException.class,
                () -> RuleInventory.generate(RuleSource.directory(rules)));
        assertTrue(exception.getMessage().contains(expected), exception.getMessage());
    }

    @Test
    void inventoryRoundTrips() throws Exception {
        var inventory = RuleInventory.generate(RuleSource.directory(Path.of("rules")));
        var read = RuleInventory.read(inventory.toJson());
        assertEquals(inventory.rules(), read.rules());
        assertEquals("1.0.0", read.version());
    }
}
