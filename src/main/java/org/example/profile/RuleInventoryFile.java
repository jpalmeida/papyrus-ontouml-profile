package org.example.profile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.example.ontouml.validation.core.RuleInventory;
import org.example.ontouml.validation.core.RuleSource;

/**
 * Generates rules/ontouml.rules.json from the rule files and the overlay, and checks that the
 * committed file is current. The build runs the check (RuleInventoryTest), so a rule missing from
 * the inventory, a duplicated ID, a message that cannot be extracted, or an overlay entry for an
 * unknown rule fails it.
 */
final class RuleInventoryFile {
    private RuleInventoryFile() {
    }

    static Path write(Path rules) throws IOException, RuleInventory.InventoryException {
        Path inventory = rules.resolve(RuleSource.INVENTORY);
        Files.writeString(inventory, RuleInventory.generate(RuleSource.directory(rules)).toJson(),
                StandardCharsets.UTF_8);
        return inventory;
    }

    static void check(Path rules) throws IOException, RuleInventory.InventoryException {
        String expected = RuleInventory.generate(RuleSource.directory(rules)).toJson();
        Path inventory = rules.resolve(RuleSource.INVENTORY);
        String actual = Files.exists(inventory) ? Files.readString(inventory, StandardCharsets.UTF_8) : "";
        if (!expected.equals(actual)) {
            throw new IllegalStateException(inventory + " is out of date. Regenerate it with:"
                    + " mvn -q compile exec:java \"-Dexec.args=inventory " + rules + "\"");
        }
    }
}
