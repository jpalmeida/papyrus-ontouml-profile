# Conformance to the OntoUML specification

This document explains how the OntoUML profile for Papyrus and its validator implement the OntoUML specification (2026-12-02), chapters 10 to 13, and why they depart from it where they do. For how to use the profile, see the [README](../README.md).

The specification defines the profile in a tool-neutral way, but UML tools implement profiles differently. Papyrus turns each stereotype into an Ecore class, which cannot redefine an inherited tag or give a multi-valued tag a default. It stores an association's member ends in an order that depends on the direction it was drawn in. And parts of the specification's OCL either cannot be evaluated as written or contradict its text. The sections below record the solution chosen for each such point.

[The conformance report](conformance.html) complements this document. It traces every stereotype, meta-property, constraint and "Allowed Supertypes", "Allowed Subtypes" and "Allowed Ends" section to its implementation, states whether it is implemented as specified, adjusted, or read from prose, and shows the finding each rule produces on `examples/invalid.uml`. Read it on the [project site](https://jpalmeida.github.io/papyrus-ontouml-profile/conformance-report.html), or open `docs/conformance.html` in a browser from a local copy of the repository; GitHub shows only its source.

## Differences from the MagicDraw export

- The export's `OntoUML Property` stereotype is named `OntoUMLProperty`, because a stereotype name becomes an Ecore class name in the profile definition.
- The profile is flat. The export's `ClassStereotypes`, `Association Stereotypes` and `Property Stereotypes` packages are not reproduced, so rules refer to `OntoUML::kind` and so on.
- The export repeats the base Class extension on several sub-stereotypes, and gives `addOnly` its own extension. Here only the roots extend a metaclass, and the sub-stereotypes inherit it.
- Each ultimate sortal has a default nature: `kind` has FUNCTIONAL_COMPLEX, `collective` has COLLECTIVE, …, `type` has TYPE. This is declared as `kind.defaults=restrictedTo:FUNCTIONAL_COMPLEX` in the properties file. The export has no such defaults. UML would need `restrictedTo` redefined in each sub-stereotype, and Ecore, which Papyrus turns stereotypes into, supports neither that nor defaults for multi-valued tags. The builder therefore records each default as an annotation on its stereotype in `examples/OntoUML.profile.uml`. Papyrus ignores these annotations; the validator reads them.
- Subordinate sortals inherit natures. This is declared as `Sortal.inherits=restrictedTo:UltimateSortal`: a sortal left without natures takes those of the single class above it that is decorated with an ultimate sortal. The export has no such rule. It is recorded as an annotation, like the defaults.
- `restrictedTo` is `[0..*]`, where the export has `[1..*]`. An empty `restrictedTo` is meaningful here, through the defaults and inheritance above. A `[1..*]` tag would also make Papyrus's own validation report every class left empty. The rule `restrictedToNotEmpty` still requires at least one nature once defaults and inheritance have been applied.
- Not carried over: the stereotype `Natural`, which extends Element and is not used by anything else; the generalization sets between stereotypes, such as `{disjoint, complete}`, which are noted as comments in the properties file; and MagicDraw's own profiles and diagrams.

## The rules

The validator first runs UML2's own well-formedness checks, then two rule files. Their rules come from the specification's chapters 10 to 13 and use its rule names and messages. They include every rule of the MagicDraw export.

- [`rules/ontouml.ocl`](../rules/ontouml.ocl) is a Complete OCL document over the profile's Ecore definition. It holds the rules that read only one class's tags:
  - `restrictedToNotEmpty`, which is not in the specification (see [Departures from the specification](#departures-from-the-specification));
  - `nonTypeClassesHaveOrderOneAndPowertypeFalse`, `exclusiveTypeNatureImpliesHighOrderOrOrderless`, `mixedTypeNatureImpliesOrderless`, `mixedTypeNatureImpliesIsPowertypeFalse`, `firstOrderRestrictions`, `secondOrderOrGreaterRestrictions`, `powertypeOrderConstraint`, `isFirstOrder` and `typeOrderedAndRestrictedToType`;
  - one rule per ultimate sortal for its nature: `kindRestrictedToFunctionalComplex`, `collectiveRestrictedTo`, `quantityRestrictedTo`, `relatorRestrictedToRelator`, `intrinsicModeRestrictedTo`, `extrinsicModeRestrictedTo`, `qualityRestrictedToQuality`, `eventRestrictedToEvent` and `situationRestrictedToSituation`.

  A `-- message <rule>: <text>` comment gives each rule's message. In Ecore, `order` is an integer, so `*` is written `-1`.
- [`rules/ontouml.evl`](../rules/ontouml.evl) holds the rules that need several elements. The model is registered as `OntoUML`, and the rules reach UML elements through each stereotype application's `base_Class`, `base_Association` or `base_Property`. [Epsilon Validation Language reference](https://eclipse.dev/epsilon/doc/evl/)

  | Elements | Rules |
  | --- | --- |
  | Classes | `classesMustHaveExactlyOneStereotype`, `sortalMustSpecializeUltimateSortal`, `restrictedToSingleNature`, `ultimateSortalUniqueNatureRestriction`, `rigidSortalCantSpecializeAntiRigid`, `ultimateSortalCantSpecializeAnotherSortal`, `antiRigidSortalCannotSpecializeAbstractOrEvent`, `antiRigidNonSortalCannotSpecializeAbstractOrEvent`, `nonSortalMustBeAbstract`, `nonSortalCantSpecializeSortal`, `nonSortalMustHaveSortalSpecialization`, `categoryCantSpecializeAntiRigid`, `mixinCantSpecializeAntiRigid`, `mixinHasToIncludeEndurantNatures`, `phaseMustBeDefinedInPartition`, `historicalRoleMustParticipateInEvent` |
  | Generalizations | `orderCompatibleSpecialization`, `restrictionCompatibleSpecialization`, `allowedSupertypes`, `allowedSubtypes` |
  | Generalization sets | `generalizationSetPowertypeRestrictedToType`, `generalizationSetPowertypeHasIsPowertypeFalse`, `generalizationSetPowertypeConnectedByInstantiation`, `completeGeneralizationSetRequiresMandatoryInstantiation`, `overlappingGeneralizationSetForbidsSingleInstantiation` |
  | Associations | `binaryAssociationHasTwoEnds`, `parthoodHasOneWhole`, one `<stereotype>AllowedEnds` rule per association stereotype, `constitutionEndsOfSameCategory`, `constitutionEndsOfDifferentKinds`, `historicalDependenceEventDependentRequiresEventDependee`, `instantiationHigherOrderEndRestrictedToType`, `instantiationOrderConstraint`, `instantiationBaseTypeEndMultiplicity`, `instantiationPowertypeEndMultiplicity` |
  | Properties | `beginOwnedByConcreteIndividualClass`, `beginIsReadOnly`, `beginValuedInADatatype`, `endOwnedByConcreteIndividualClass`, `endValuedInADatatype`, `addOnlyMultiplicity`, `addOnlyNotReadOnly` |

The specification gives no names to its "Allowed Supertypes", "Allowed Subtypes" and "Allowed Ends" sections. Here they are `allowedSupertypes`, which checks the general class against the specific class's list; `allowedSubtypes`, which checks the specific class against the general class's list; and `mediationAllowedEnds` and so on. Where the two lists disagree, such as a «role» under a «situation», which «role» allows and «situation» does not, only one of the two rules reports it.

## Association ends

The specification names each stereotype's ends, such as the relator end and the mediated end of a «mediation», but does not say which end of a UML association is which. The rules match ends to roles as follows:

- An "Allowed Ends" rule holds when the two ends can be matched to the two roles in either order. A class "restricted exactly to {EVENT}" is one whose natures, after defaults and inheritance, are EVENT and nothing else.
- For a parthood, the end with shared or composite aggregation is typed by the part, and the class at the other end is the whole. `parthoodHasOneWhole`, which is not in the specification, requires exactly one such end. `membershipAllowedEnds` then requires the whole to be the collective.
- For «instantiation», the higher-order type end is the end whose class can classify the other one: restricted to {TYPE}, with an order one higher or `*`. Failing that, it is the only end restricted to {TYPE}; failing that, the end the association is navigable to. The specification's OCL takes the second member end, but Papyrus lists the ends of an association drawn from A to B with B's end first, so that convention would depend on drawing direction.
- For «historicalDependence», the dependee is the end the association is navigable to: in Papyrus, the class the association was drawn to. When the association is navigable both ways or neither, `historicalDependenceEventDependentRequiresEventDependee` is not checked.

## Departures from the specification

- Before any rule runs, the validator fills each empty `restrictedTo`. An ultimate sortal gets its default nature. A subordinate sortal then gets the natures of the single ultimate sortal above it. This happens in memory only; the model file is not changed. All rules, OCL and EVL alike, therefore see the same natures. The specification derives the natures of subkinds and anti-rigid sortals from their parents instead. The results are the same unless a sortal also specializes a non-sortal, and the validator never overrides natures set by hand.
- `restrictedToNotEmpty` is added. It requires at least one nature, as the export's `[1..*]` multiplicity of `restrictedTo` did, but only after defaults and inheritance are applied.
- `binaryAssociationHasTwoEnds` and `parthoodHasOneWhole` are added; see above.
- `sortalMustSpecializeUltimateSortal` looks for the ultimate sortal among all ancestors, as the specification's text says. Its OCL looks only at parents and grandparents.
- `exclusiveTypeNatureImpliesHighOrderOrOrderless` and `secondOrderOrGreaterRestrictions` pass a class whose `restrictedTo` is empty, which `restrictedToNotEmpty` reports instead. In the specification, an empty `restrictedTo` satisfies "all natures are TYPE".
- `restrictedToSingleNature` checks subordinate sortals and `ultimateSortalUniqueNatureRestriction` checks ultimate sortals, so a sortal with two natures is reported once.
- These rules follow the specification's text where its OCL differs:
  - `antiRigidNonSortalCannotSpecializeAbstractOrEvent` checks EVENT as well as ABSTRACT.
  - `phaseMustBeDefinedInPartition` requires a disjoint, complete set of at least two phases. The OCL asks for two non-phases and no non-phase at once, which nothing satisfies.
  - `addOnlyMultiplicity` accepts `[0..1]` and `*`. The OCL (`upper > 1`) rejects both.
- `participationAllowedEnds` takes the participant to be any endurant, as the text says. The specification refers to "object natures", which it does not define.
- The specification's lists write «instrinsicMode» and «exstrinsicMode», and «mode» among the supertypes of «historicalRole». These are read as «intrinsicMode» and «extrinsicMode».
- Rules stated only in prose are read as follows:
  - `mixinHasToIncludeEndurantNatures`: at least one of the mixin's natures is an endurant nature.
  - `constitutionEndsOfSameCategory`: both ends are substantials {FUNCTIONAL_COMPLEX, COLLECTIVE, QUANTITY}, both aspects {RELATOR, INTRINSIC_MODE, EXTRINSIC_MODE, QUALITY}, or both events.
  - `constitutionEndsOfDifferentKinds`: the ends do not get their identity from the same ultimate sortal.
  - The two multiplicity rules on generalization sets apply to the «instantiation» from the set's general class to its powertype.
- The export's `cantSpecializeMoreThanOneUltimateSortal` is dropped. `sortalMustSpecializeUltimateSortal` already requires a unique ultimate sortal.

## Regenerate the conformance report

`scripts/build_conformance.py` writes [conformance.html](conformance.html). It reads the constraints, allowed-type and allowed-end sections and stereotype sections from the specification's LaTeX sources, which are not part of this repository, and the rule files and profile from this one. It needs Python 3 and nothing else. From the repository root, give it the LaTeX project's folder, and the validator's output on both samples:

```bash
mkdir -p target
mvn -q compile exec:java "-Dexec.args=validate examples/invalid.uml rules" > target/invalid.log
mvn -q compile exec:java "-Dexec.args=validate examples/valid.uml rules" > target/valid.log
python3 scripts/build_conformance.py /path/to/OntoUML-Specification . docs/conformance.html \
    target/invalid.log target/valid.log "$(git rev-parse --short HEAD)"
```

The script fails, and lists why, if an item of the specification is not traced to an implementation, if a traced rule is missing from the rule files, or if a traced rule never fires on `examples/invalid.uml`. When the rules or the specification change, update its tables to match.
