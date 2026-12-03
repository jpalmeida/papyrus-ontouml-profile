package org.example.profile;

import java.nio.file.Path;

public final class Main {
    public static void main(String[] args) throws Exception {
        var files = new UmlFiles();
        if (args.length == 3 && args[0].equals("build-profile")) {
            Path output = Path.of(args[2]);
            ProfileBuilder.build(files, Path.of(args[1]), output);
            System.out.println("Wrote profile to " + output);
        } else if (args.length == 3 && args[0].equals("generate")) {
            Path directory = Path.of(args[2]);
            var profile = ProfileBuilder.build(files, Path.of(args[1]),
                    directory.resolve(Validation.PROFILE + ".profile.uml"));
            Examples.write(files, profile, directory.resolve("valid.uml"), true);
            Examples.write(files, profile, directory.resolve("invalid.uml"), false);
            System.out.println("Wrote profile and example models to " + directory);
        } else if (args.length == 4 && args[0].equals("spec-figures")) {
            var profile = (org.eclipse.uml2.uml.Profile) files.load(Path.of(args[2])).getContents().get(0);
            SpecFigures.write(files, profile, Path.of(args[1]), Path.of(args[3]));
            System.out.println("Wrote the specification's example models to " + args[3]);
        } else if (args.length == 3 && args[0].equals("validate")) {
            var resource = files.load(Path.of(args[1]));
            var findings = Validation.run(resource, Path.of(args[2]));
            findings.stream().sorted().forEach(System.out::println);
            if (!findings.isEmpty()) {
                System.out.println("Validation failed: " + findings.size()
                        + (findings.size() == 1 ? " violation" : " violations"));
                // A findings report is an expected outcome, not a crash: exit without a stack trace.
                // Under exec:java this ends Maven's JVM too, with this status.
                System.exit(1);
            }
            System.out.println("Validation passed");
        } else if (args.length == 2 && args[0].equals("inventory")) {
            Path written = RuleInventoryFile.write(Path.of(args[1]));
            System.out.println("Wrote " + written);
        } else if (args.length == 4 && args[0].equals("plugin-xml")) {
            ConstraintDescriptors.write(Path.of(args[1]), Path.of(args[2]), Path.of(args[3]));
            System.out.println("Wrote " + args[3]);
        } else if (args.length == 2 && args[0].equals("inventory-check")) {
            RuleInventoryFile.check(Path.of(args[1]));
            System.out.println("The rule inventory is up to date");
        } else {
            throw new IllegalArgumentException(
                    "Usage: build-profile <profile.properties> <output.profile.uml>"
                    + " | generate <profile.properties> <output-directory>"
                    + " | spec-figures <figures.txt> <OntoUML.profile.uml> <output-directory>"
                    + " | validate <model.uml> <rules-directory>"
                    + " | inventory <rules-directory> | inventory-check <rules-directory>"
                    + " | plugin-xml <rules-directory> <plugin.xml.in> <plugin.xml>");
        }
    }
}
