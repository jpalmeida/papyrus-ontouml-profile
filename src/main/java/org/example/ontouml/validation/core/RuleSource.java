package org.example.ontouml.validation.core;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Where the rule files come from: the CLI reads its rules directory, the plug-in its bundle's
 * resources. Both read the same four files.
 */
public interface RuleSource {
    String OCL = "ontouml.ocl";
    String EVL = "ontouml.evl";
    /** The rule inventory generated from the rule files and the overlay. */
    String INVENTORY = "ontouml.rules.json";
    /** The hand-written overlay: target metaclass, severity and description of each rule. */
    String OVERLAY = "ontouml.rules.overlay.json";

    String read(String name) throws IOException;

    /** A location for messages, such as a path or URL. */
    String location(String name);

    static RuleSource directory(Path directory) {
        return new RuleSource() {
            @Override
            public String read(String name) throws IOException {
                return Files.readString(directory.resolve(name), StandardCharsets.UTF_8);
            }

            @Override
            public String location(String name) {
                return directory.resolve(name).toString();
            }
        };
    }

    /**
     * The rules packaged as resources under /rules/ next to this class's bundle or jar. In OSGi,
     * the bundle's class loader reads its own entries.
     */
    static RuleSource bundled() {
        return new RuleSource() {
            @Override
            public String read(String name) throws IOException {
                URL url = RuleSource.class.getResource("/rules/" + name);
                if (url == null) {
                    throw new FileNotFoundException("Rule resource /rules/" + name + " is not packaged");
                }
                try (InputStream stream = url.openStream()) {
                    return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                }
            }

            @Override
            public String location(String name) {
                URL url = RuleSource.class.getResource("/rules/" + name);
                return url == null ? "/rules/" + name : url.toString();
            }
        };
    }
}
