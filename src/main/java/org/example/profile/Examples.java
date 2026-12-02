package org.example.profile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.eclipse.uml2.uml.AggregationKind;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.Element;
import org.eclipse.uml2.uml.Enumeration;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.Stereotype;
import org.eclipse.uml2.uml.UMLFactory;
import org.eclipse.uml2.uml.UMLPackage;

final class Examples {
    static void write(UmlFiles files, Profile profile, Path output, boolean valid) throws IOException {
        var model = UMLFactory.eINSTANCE.createModel();
        model.setName(valid ? "ValidStudy" : "InvalidStudy");
        files.create(output).getContents().add(model);
        model.applyProfile(profile);

        Class participant = model.createOwnedClass("Participant", true);
        Class control = model.createOwnedClass("ControlParticipant", false);
        Class treatment = model.createOwnedClass("TreatmentParticipant", false);
        Class study = model.createOwnedClass("Study", false);

        Stereotype subject = apply(control, profile, "Subject");
        control.setValue(subject, "registryId", "CTRL");
        control.setValue(subject, "priority", 1);

        Stereotype reviewed = apply(treatment, profile, "ReviewedSubject");
        treatment.setValue(reviewed, "registryId", valid ? "TRT" : " ");
        treatment.setValue(reviewed, "priority", valid ? 2 : 0);
        var evidence = (Enumeration) profile.getOwnedType("EvidenceLevel");
        treatment.setValue(reviewed, "evidenceLevel", evidence.getOwnedLiteral("Reviewed"));

        var partition = (org.eclipse.uml2.uml.GeneralizationSet)
                model.createPackagedElement("StudyArms", UMLPackage.Literals.GENERALIZATION_SET);
        partition.getGeneralizations().addAll(List.of(
                control.createGeneralization(participant), treatment.createGeneralization(participant)));
        partition.setIsDisjoint(valid);
        partition.setIsCovering(valid);
        Stereotype partitionType = apply(partition, profile, "Partition");
        partition.setValue(partitionType, "rationale", "Each participant belongs to one study arm.");

        var association = study.createAssociation(true, AggregationKind.NONE_LITERAL, "participant",
                0, -1, participant, false, AggregationKind.NONE_LITERAL, "study", 1, 1);
        association.setName("Enrollment");
        Stereotype trace = apply(association, profile, "TraceLink");
        association.setValue(trace, "verified", valid);
        files.save(output, model);
    }

    private static Stereotype apply(Element element, Profile profile, String name) {
        Stereotype stereotype = profile.getOwnedStereotype(name);
        element.applyStereotype(stereotype);
        return stereotype;
    }
}
