package org.example.profile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.eclipse.emf.ecore.EEnum;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.uml2.uml.AggregationKind;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.Element;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.UMLFactory;

/** Writes the sample models: a valid one, and one that breaks every OntoUML rule in a known way. */
final class Examples {
    private static final String FC = "FUNCTIONAL_COMPLEX";
    private static final int ORDERLESS = -1; // order = * (UnlimitedNatural in Ecore)

    static void write(UmlFiles files, Profile profile, Path output, boolean valid) throws IOException {
        Model model = UMLFactory.eINSTANCE.createModel();
        model.setName(valid ? "University" : "Violations");
        files.create(output).getContents().add(model);
        model.applyProfile(profile);
        var builder = new Examples(model, profile);
        if (valid) {
            builder.university();
        } else {
            builder.violations();
        }
        files.save(output, model);
    }

    private final Model model;
    private final Profile profile;

    private Examples(Model model, Profile profile) {
        this.model = model;
        this.profile = profile;
    }

    private void university() {
        Class agent = ontoClass("Agent", "category", FC);
        Class person = ontoClass("Person", "kind", FC);
        // University, Enrollment and AcademicDegree leave restrictedTo empty: an ultimate sortal's
        // nature then comes from its stereotype (FUNCTIONAL_COMPLEX, RELATOR, TYPE).
        Class university = ontoClass("University", "kind");
        person.createGeneralization(agent);
        university.createGeneralization(agent);
        // Child, Adult and Student leave restrictedTo empty too: a subordinate sortal then has the
        // natures of the ultimate sortal it specializes (Person: FUNCTIONAL_COMPLEX).
        ontoClass("Child", "phase").createGeneralization(person);
        ontoClass("Adult", "phase").createGeneralization(person);
        Class student = ontoClass("Student", "role");
        student.createGeneralization(person);

        Class enrollment = ontoClass("Enrollment", "relator");
        mediation(enrollment, "EnrollmentStudent", student, "student");
        mediation(enrollment, "EnrollmentUniversity", university, "university");

        var degree = ontoClass("AcademicDegree", "type");
        tag(degree, "order", 2);
    }

    /** Each block breaks the rule it is named after, and no other. */
    private void violations() {
        // classesMustHaveExactlyOneStereotype
        model.createOwnedClass("Thing", false);

        // orderCompatibleSpecialization
        Class typeCategory = ontoClass("TypeCategory", "category", "TYPE");
        tag(typeCategory, "order", 2);
        Class higherOrderType = ontoClass("HigherOrderType", "type", "TYPE");
        tag(higherOrderType, "order", 3);
        higherOrderType.createGeneralization(typeCategory);

        // sortalMustSpecializeUltimateSortal, and restrictedToNotEmpty: with no ultimate sortal
        // above it, Orphan has no natures to inherit
        ontoClass("Orphan", "role");

        // restrictionCompatibleSpecialization
        Class organization = ontoClass("Organization", "kind", FC);
        ontoClass("Team", "subkind", "COLLECTIVE").createGeneralization(organization);

        // nonTypeClassesHaveOrderOneAndPowertypeFalse
        tag(ontoClass("Vehicle", "kind", FC), "order", 2);

        // rigidSortalCantSpecializeAntiRigid
        Class person = ontoClass("Person", "kind", FC);
        Class customer = ontoClass("Customer", "role", FC);
        customer.createGeneralization(person);
        ontoClass("VipCustomer", "subkind", FC).createGeneralization(customer);

        // ultimateSortalCantSpecializeAnotherSortal
        Class animal = ontoClass("Animal", "kind", FC);
        ontoClass("Dog", "kind", FC).createGeneralization(animal);

        // exclusiveTypeNatureImpliesHighOrderOrOrderless, through the default nature TYPE of «type»
        ontoClass("FlatType", "type");

        // mixedTypeNatureImpliesOrderless and mixedTypeNatureImpliesIsPowertypeFalse
        tag(ontoClass("MixedBag", "mixin", FC, "TYPE"), "isPowertype", true);

        // typeOrderedAndRestrictedToType
        tag(ontoClass("OrderlessType", "type", "TYPE"), "order", ORDERLESS);

        // antiRigidNonSortalCannotSpecializeAbstractOrEvent
        // Meeting is restricted to EVENT only through the default nature of «event».
        Class meeting = ontoClass("Meeting", "event");
        ontoClass("ScheduledThing", "roleMixin", "EVENT").createGeneralization(meeting);

        // antiRigidSortalCannotSpecializeAbstractOrEvent
        ontoClass("OngoingMeeting", "phase", "EVENT").createGeneralization(meeting);

        // cantSpecializeMoreThanOneUltimateSortal (and so sortalMustSpecializeUltimateSortal)
        Class hybrid = ontoClass("Hybrid", "role", FC);
        hybrid.createGeneralization(person);
        hybrid.createGeneralization(organization);

        // ultimateSortalRestrictedToItsNature
        ontoClass("Party", "kind", "EVENT");

        // restrictedToNotEmpty: a non-sortal has no default nature
        ontoClass("Unspecified", "mixin");
    }

    private Class ontoClass(String name, String stereotype, String... natures) {
        Class type = model.createOwnedClass(name, false);
        EObject application = type.applyStereotype(profile.getOwnedStereotype(stereotype));
        EStructuralFeature restrictedTo = application.eClass().getEStructuralFeature("restrictedTo");
        @SuppressWarnings("unchecked")
        var values = (List<Object>) application.eGet(restrictedTo);
        for (String nature : natures) {
            values.add(((EEnum) restrictedTo.getEType()).getEEnumLiteral(nature).getInstance());
        }
        return type;
    }

    private static void tag(Element element, String name, Object value) {
        EObject application = element.getStereotypeApplications().get(0);
        application.eSet(application.eClass().getEStructuralFeature(name), value);
    }

    private void mediation(Class relator, String name, Class mediated, String role) {
        // Each enrollment mediates exactly one student and one university; each of those can
        // take part in many enrollments.
        String relatorEnd = relator.getName().substring(0, 1).toLowerCase() + relator.getName().substring(1);
        var association = relator.createAssociation(true, AggregationKind.NONE_LITERAL, role, 1, 1,
                mediated, false, AggregationKind.NONE_LITERAL, relatorEnd, 1, -1);
        association.setName(name);
        association.applyStereotype(profile.getOwnedStereotype("mediation"));
    }
}
