package org.example.ontouml.validation.core;

import java.io.IOException;

/**
 * The rule files and the inventory of one rule source, read once. Holds text only: no parsed
 * module, OCL environment or model.
 */
public final class RuleSet {
    private final String ocl;
    private final String evl;
    private final String evlLocation;
    private final RuleInventory inventory;

    private RuleSet(String ocl, String evl, String evlLocation, RuleInventory inventory) {
        this.ocl = ocl;
        this.evl = evl;
        this.evlLocation = evlLocation;
        this.inventory = inventory;
    }

    public static RuleSet load(RuleSource source) throws ExecutionFailure {
        String name = RuleSource.INVENTORY;
        try {
            String ocl = source.read(RuleSource.OCL);
            String evl = source.read(RuleSource.EVL);
            RuleInventory inventory = RuleInventory.read(source.read(name));
            return new RuleSet(ocl, evl, source.location(RuleSource.EVL), inventory);
        } catch (IOException exception) {
            throw new ExecutionFailure(ExecutionFailure.Kind.RULE_SYNTAX,
                    "Cannot read the OntoUML rules: " + exception.getMessage(), source.location(name), exception);
        } catch (RuntimeException exception) {
            throw new ExecutionFailure(ExecutionFailure.Kind.RULE_SYNTAX,
                    "Cannot read the OntoUML rule inventory: " + exception.getMessage(), source.location(name),
                    exception);
        }
    }

    public String ocl() {
        return ocl;
    }

    public String evl() {
        return evl;
    }

    public String evlLocation() {
        return evlLocation;
    }

    public RuleInventory inventory() {
        return inventory;
    }
}
