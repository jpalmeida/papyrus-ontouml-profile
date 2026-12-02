package org.example.profile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.eclipse.emf.ecore.EEnum;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.uml2.uml.AggregationKind;
import org.eclipse.uml2.uml.Association;
import org.eclipse.uml2.uml.Class;
import org.eclipse.uml2.uml.DataType;
import org.eclipse.uml2.uml.Element;
import org.eclipse.uml2.uml.Generalization;
import org.eclipse.uml2.uml.GeneralizationSet;
import org.eclipse.uml2.uml.Model;
import org.eclipse.uml2.uml.Property;
import org.eclipse.uml2.uml.Type;
import org.eclipse.uml2.uml.Profile;
import org.eclipse.uml2.uml.UMLFactory;
import org.eclipse.uml2.uml.UMLPackage;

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
        // Non-sortals are abstract.
        Class agent = ontoClass("Agent", "category", FC);
        agent.setIsAbstract(true);
        Class person = ontoClass("Person", "kind", FC);
        // University, Enrollment and AcademicDegree leave restrictedTo empty: an ultimate sortal's
        // nature then comes from its stereotype (FUNCTIONAL_COMPLEX, RELATOR, TYPE).
        Class university = ontoClass("University", "kind");
        person.createGeneralization(agent);
        university.createGeneralization(agent);
        // Child, Adult and Student leave restrictedTo empty too: a subordinate sortal then has the
        // natures of the ultimate sortal it specializes (Person: FUNCTIONAL_COMPLEX).
        // Phases come in a partition: a disjoint and complete generalization set.
        generalizationSet("LifePhase", true, true, null,
                ontoClass("Child", "phase").createGeneralization(person),
                ontoClass("Adult", "phase").createGeneralization(person));
        Class student = ontoClass("Student", "role");
        student.createGeneralization(person);

        Class enrollment = ontoClass("Enrollment", "relator");
        mediation(enrollment, "EnrollmentStudent", student);
        mediation(enrollment, "EnrollmentUniversity", university);

        var degree = ontoClass("AcademicDegree", "type");
        tag(degree, "order", 2);

        // Departments are components of a university: the aggregation marks University as the whole.
        Class department = ontoClass("Department", "kind");
        relation("UniversityDepartment", "componenthood", university, department, true);

        // Department types classify departments: the subkinds of Department are the instances of
        // the second-order DepartmentType, which is the powertype of their generalization set.
        // Every department has exactly one type.
        Class departmentType = ontoClass("DepartmentType", "type");
        tag(departmentType, "order", 2);
        associate("DepartmentClassification", "instantiation", department, 0, -1, departmentType, 1, 1,
                AggregationKind.NONE_LITERAL);
        generalizationSet("DepartmentsByType", true, true, departmentType,
                ontoClass("AcademicDepartment", "subkind").createGeneralization(department),
                ontoClass("AdministrativeDepartment", "subkind").createGeneralization(department));

        Class graduation = ontoClass("Graduation", "event");
        DataType instant = (DataType) model.createPackagedElement("Instant", UMLPackage.Literals.DATA_TYPE);
        property(graduation, "startTime", instant, "begin", true);
        property(graduation, "endTime", instant, "end", true);
        Class graduated = ontoClass("GraduateStatus", "situation");
        relation("GraduationBringsAbout", "bringingAbout", graduation, graduated, false);
        // A graduate is a person who took part in at least one graduation.
        Class graduate = ontoClass("Graduate", "historicalRole");
        graduate.createGeneralization(person);
        associate("GraduateParticipation", "participation", graduate, 0, -1, graduation, 1, -1,
                AggregationKind.NONE_LITERAL);
    }

    /**
     * Each block breaks the rules named in its comment. Some classes break more than one rule,
     * because the specification's rules overlap, and later blocks reuse earlier classes.
     */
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
        Class team = ontoClass("Team", "subkind", "COLLECTIVE");
        team.createGeneralization(organization);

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

        // restrictedToNotEmpty: a non-sortal has no default nature (and, as a non-sortal that is
        // not abstract and has no sortal below it, nonSortalMustBeAbstract and
        // nonSortalMustHaveSortalSpecialization)
        ontoClass("Unspecified", "mixin");

        // restrictedToSingleNature (and restrictionCompatibleSpecialization: Organization is FC only)
        ontoClass("Squad", "subkind", FC, "COLLECTIVE").createGeneralization(organization);

        // ultimateSortalUniqueNatureRestriction and collectiveRestrictedTo
        ontoClass("Crowd", "collective", "COLLECTIVE", FC);

        // quantityRestrictedTo, relatorRestrictedToRelator, intrinsicModeRestrictedTo,
        // extrinsicModeRestrictedTo, qualityRestrictedToQuality, eventRestrictedToEvent and
        // situationRestrictedToSituation: each ultimate sortal restricted to ABSTRACT
        for (String stereotype : List.of("quantity", "relator", "intrinsicMode", "extrinsicMode", "quality",
                "event", "situation")) {
            ontoClass(stereotype.substring(0, 1).toUpperCase() + stereotype.substring(1) + "OfAbstracts",
                    stereotype, "ABSTRACT");
        }

        // categoryCantSpecializeAntiRigid and mixinCantSpecializeAntiRigid, and with them
        // allowedSupertypes and allowedSubtypes, twice each: a «roleMixin» admits neither
        // «category» nor «mixin» below it. Person keeps all three non-sortals specialized.
        Class insured = abstractClass("Insured", "roleMixin", FC);
        Class insurable = abstractClass("Insurable", "category", FC);
        Class coverable = abstractClass("Coverable", "mixin", FC);
        insurable.createGeneralization(insured);
        coverable.createGeneralization(insured);
        person.createGeneralization(insurable);
        person.createGeneralization(coverable);

        // mixinHasToIncludeEndurantNatures
        meeting.createGeneralization(abstractClass("Occurrent", "mixin", "EVENT"));

        // historicalRoleMustParticipateInEvent
        ontoClass("Veteran", "historicalRole").createGeneralization(person);

        // Generalization sets over Ship and Boat, whose powertypes break:
        // - VesselType: generalizationSetPowertypeHasIsPowertypeFalse, and through the
        //   «instantiation» VesselClassification, completeGeneralizationSetRequiresMandatoryInstantiation,
        //   overlappingGeneralizationSetForbidsSingleInstantiation, instantiationBaseTypeEndMultiplicity
        //   and instantiationPowertypeEndMultiplicity
        // - Fleet: generalizationSetPowertypeRestrictedToType and
        //   generalizationSetPowertypeConnectedByInstantiation
        Class vessel = ontoClass("Vessel", "kind");
        Generalization ship = ontoClass("Ship", "subkind").createGeneralization(vessel);
        Generalization boat = ontoClass("Boat", "subkind").createGeneralization(vessel);
        Class vesselType = ontoClass("VesselType", "type");
        tag(vesselType, "order", 2);
        tag(vesselType, "isPowertype", true);
        associate("VesselClassification", "instantiation", vessel, 1, 1, vesselType, 0, 1,
                AggregationKind.NONE_LITERAL);
        generalizationSet("VesselsByType", false, true, vesselType, ship, boat);
        generalizationSet("VesselsByFleet", true, false, ontoClass("Fleet", "collective"), ship, boat);

        // instantiationAllowedEnds and instantiationOrderConstraint: Thing has no OntoUML stereotype
        associate("ThingClassification", "instantiation", (Class) model.getOwnedType("Thing"), 0, -1,
                vesselType, 1, -1, AggregationKind.NONE_LITERAL);

        // Property stereotypes. Amount, an «abstract», cannot own «begin» or «end».
        DataType instant = (DataType) model.createPackagedElement("Instant", UMLPackage.Literals.DATA_TYPE);
        Class amount = ontoClass("Amount", "abstract");
        property(amount, "since", instant, "begin", true); // beginOwnedByConcreteIndividualClass
        property(amount, "until", instant, "end", true); // endOwnedByConcreteIndividualClass
        property(meeting, "startTime", instant, "begin", false); // beginIsReadOnly
        property(meeting, "startedBy", person, "begin", true); // beginValuedInADatatype
        property(meeting, "endedBy", person, "end", true); // endValuedInADatatype
        property(person, "nickname", instant, "addOnly", false).setLower(1); // addOnlyMultiplicity
        property(person, "aliases", instant, "addOnly", true).setUpper(-1); // addOnlyNotReadOnly

        // Association rules, one broken association each (Person and Animal are kinds, so
        // functional complexes; Team is a collective; Meeting is an event).
        // binaryAssociationHasTwoEnds, plus UML's own checks, for an association without ends
        var endless = (Association) model.createPackagedElement("EndlessBringingAbout",
                UMLPackage.Literals.ASSOCIATION);
        endless.applyStereotype(profile.getOwnedStereotype("bringingAbout"));
        relation("BringingAboutWithoutSituation", "bringingAbout", meeting, person, false);
        relation("TriggeringWithoutSituation", "triggering", meeting, person, false);
        relation("MediationWithoutRelator", "mediation", person, animal, false);
        relation("CharacterizationWithoutMoment", "characterization", person, animal, false);
        relation("ExternalDependenceWithoutMode", "externalDependence", person, animal, false);
        relation("CreationWithoutEvent", "creation", person, animal, false);
        relation("TerminationWithoutEvent", "termination", person, animal, false);
        relation("ParticipationWithoutEvent", "participation", person, animal, false);
        relation("ManifestationWithoutEvent", "manifestation", person, animal, false);
        relation("InstantiationWithoutType", "instantiation", person, animal, false);
        relation("ComponenthoodOfCollective", "componenthood", organization, team, true);
        relation("SubCollectionOfPerson", "subCollection", team, person, true);
        relation("SubQuantityOfAnimal", "subQuantity", person, animal, true);
        relation("ParticipationalOfPerson", "participational", meeting, person, true);
        relation("MembershipInPerson", "membership", person, animal, true);
        relation("MembershipWithoutWhole", "membership", team, person, false);
        relation("MaterialWithEvent", "material", meeting, person, false);
        relation("ComparativeWithAbstract", "comparative", person, amount, false);
        relation("ChangeWithoutEvent", "change", person, animal, false);
        relation("StructuralOfPerson", "structural", meeting, person, true);
        relation("TemporalOfPerson", "temporal", meeting, person, true);
        relation("PresenceWithoutSituation", "presence", person, animal, false);
        // constitutionAllowedEnds, constitutionEndsOfSameCategory, constitutionEndsOfDifferentKinds
        relation("ConstitutionOfAbstract", "constitution", amount, person, false);
        relation("ConstitutionOfEvent", "constitution", meeting, person, false);
        relation("ConstitutionOfSameKind", "constitution", customer, person, false);
        // historicalDependenceAllowedEnds; then, drawn from the dependent Meeting to the dependee
        // Person, historicalDependenceEventDependentRequiresEventDependee
        Class crisis = ontoClass("Crisis", "situation");
        relation("HistoricalDependenceOnSituation", "historicalDependence", crisis, person, false);
        relation("EventDependingOnPerson", "historicalDependence", meeting, person, false);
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

    private Class abstractClass(String name, String stereotype, String... natures) {
        Class type = ontoClass(name, stereotype, natures);
        type.setIsAbstract(true);
        return type;
    }

    private static void tag(Element element, String name, Object value) {
        EObject application = element.getStereotypeApplications().get(0);
        application.eSet(application.eClass().getEStructuralFeature(name), value);
    }

    /**
     * A stereotyped binary association from {@code source} to {@code target}, with both ends
     * [0..*]. For a parthood, {@code source} is the whole: the end typed by the part gets
     * composite aggregation, which UML draws as a diamond at the whole.
     */
    private void relation(String name, String stereotype, Class source, Class target, boolean parthood) {
        associate(name, stereotype, source, 0, -1, target, 0, -1,
                parthood ? AggregationKind.COMPOSITE_LITERAL : AggregationKind.NONE_LITERAL);
    }

    /**
     * A stereotyped binary association navigable from {@code source} to {@code target}, as Papyrus
     * draws it from the source. Each pair of bounds is the multiplicity of the end typed by that
     * class; {@code targetAggregation} goes on the end typed by the target.
     */
    private void associate(String name, String stereotype, Class source, int sourceLower, int sourceUpper,
            Class target, int targetLower, int targetUpper, AggregationKind targetAggregation) {
        var association = source.createAssociation(true, targetAggregation, lowerFirst(target.getName()),
                targetLower, targetUpper, target,
                false, AggregationKind.NONE_LITERAL, lowerFirst(source.getName()), sourceLower, sourceUpper);
        association.setName(name);
        association.applyStereotype(profile.getOwnedStereotype(stereotype));
    }

    private void generalizationSet(String name, boolean disjoint, boolean covering, Class powertype,
            Generalization... generalizations) {
        var set = (GeneralizationSet) model.createPackagedElement(name, UMLPackage.Literals.GENERALIZATION_SET);
        set.setIsDisjoint(disjoint);
        set.setIsCovering(covering);
        set.setPowertype(powertype);
        set.getGeneralizations().addAll(List.of(generalizations));
    }

    /** An attribute [1] of {@code owner}, decorated with a property stereotype. */
    private Property property(Class owner, String name, Type type, String stereotype, boolean readOnly) {
        Property attribute = owner.createOwnedAttribute(name, type);
        attribute.setIsReadOnly(readOnly);
        attribute.applyStereotype(profile.getOwnedStereotype(stereotype));
        return attribute;
    }

    private static String lowerFirst(String name) {
        return name.substring(0, 1).toLowerCase() + name.substring(1);
    }

    private void mediation(Class relator, String name, Class mediated) {
        // Each enrollment mediates exactly one student and one university; each of those can
        // take part in many enrollments.
        associate(name, "mediation", relator, 1, -1, mediated, 1, 1, AggregationKind.NONE_LITERAL);
    }
}
