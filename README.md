# OntoUML profile for Papyrus

Produce OntoUML models in [Eclipse Papyrus](https://eclipse.dev/papyrus/) and check them against the rules of the OntoUML specification. This repository gives you:

- **The OntoUML profile**, `examples/OntoUML.profile.uml`. It holds every class, relation and property stereotype of the specification with their tags (`restrictedTo`, `order`, `isPowertype`), ready to apply to a Papyrus model.
- **A validator** that you run from a terminal on a saved model. It reports broken UML and every breach of the constraints in chapters 10 to 13 of the OntoUML specification (2026-12-02), one line per problem, naming the rule and the element.
- **Two sample models**: a small university model that passes, and a model in which every rule fails at least once.
- **A conformance report**, [docs/conformance.html](docs/conformance.html). It traces every stereotype, meta-property and constraint of the specification to the rule or mechanism that implements it, says whether it is implemented as specified or adjusted, and shows the finding it produces on the invalid sample.

It is meant for modelers who know OntoUML. No Papyrus experience is needed: the walkthrough below starts from installing it. The project's own code is under the MIT license; see [Licenses and third-party notices](#licenses-and-third-party-notices).

## Quick start

1. Install [Papyrus Desktop 7.1.0](https://download.eclipse.org/modeling/mdt/papyrus/papyrus-desktop/rcp/2025-06/7.1.0/).
2. Copy `examples/OntoUML.profile.uml` into your Papyrus project and apply it to your model.
3. Draw classes and associations, and give each an OntoUML stereotype.
4. Save, then check the model from this repository's folder:

   ```bash
   ./scripts/bootstrap.sh    # once, see "Before you start"
   mvn -q compile exec:java '-Dexec.args=validate "/path/to/workspace/project/model.uml" rules'
   ```

Each step is explained in [Model with OntoUML in Papyrus](#model-with-ontouml-in-papyrus).

## Before you start

Papyrus needs nothing beyond its download, which includes its own Java runtime. The validator needs JDK 21 or newer, Maven 3.9, Bash and curl. Clone or download this repository, and run this once from its folder:

```bash
./scripts/bootstrap.sh
```

It downloads the Eclipse UML2 and OCL bundles from the Eclipse 2025-06 release and installs them into your local Maven repository. Maven fetches the remaining dependencies the first time you run the validator.

## Model with OntoUML in Papyrus

This walkthrough is for modelers who know OntoUML but are new to Papyrus. It takes you from an empty workspace to a validated OntoUML class diagram. Menu and button names follow Papyrus Desktop 7.1.0 and its documentation.

### 1. Install Papyrus

Download the standalone [Papyrus Desktop 7.1.0 package](https://download.eclipse.org/modeling/mdt/papyrus/papyrus-desktop/rcp/2025-06/7.1.0/) for your system, unpack it and start Papyrus. It comes with its own Java runtime. On first start it asks for a workspace folder, where your projects will live.

### 2. Create a project with a class diagram

1. Choose **File → New → Papyrus Project**.
2. Select the **UML** architecture context and click **Next**.
3. Name the project, for example `university`, and click **Next**.
4. On the initialization page, keep or change the root model name. Under the representation kinds, tick **Class Diagram**. Click **Finish**.

Papyrus creates the project with three files: `university.uml` is the model, `university.notation` holds the diagram layout, and `university.di` ties them together. It opens the empty class diagram. The **Model Explorer** shows the model's contents, the **palette** beside the diagram holds the elements you can draw, and the **Properties** view below shows the selected element.

### 3. Add the OntoUML profile to the project

Copy `examples/OntoUML.profile.uml` from this repository into your project. Drag the file onto the project in **Project Explorer** and choose to copy it. Alternatively, use **File → Import → General → File System**.

With the profile inside the project, Papyrus records it as a relative path. The project then stays usable when you move it or share it as one folder. When a new version of the profile comes out, replace this copy. Your models keep working as long as no stereotype they use has been renamed or removed.

### 4. Apply the profile to the model

1. In **Model Explorer**, select the root model.
2. In the **Properties** view, open the **Profile** tab.
3. Under **Applied profiles**, use **Apply profile from workspace** and select `OntoUML.profile.uml` in your project. If Papyrus asks which profiles to apply, select `OntoUML`.

`OntoUML` now appears under **Applied profiles**. Save the model. A profile is applied once per model, not once per diagram.

### 5. Draw classes and stereotype them

1. In the palette, pick **Class** and click in the diagram. Type the class name, for example `Person`.
2. With the class selected, open **Properties → Profile**. Under **Applied stereotypes**, add a stereotype, for example `kind`. The class now shows «kind». Papyrus offers only the stereotypes that can be applied: abstract ones, such as `Sortal` or `Parthood`, are not listed.
3. In the same tab, expand the stereotype and set its tags:
   - **`restrictedTo`** starts empty. On an ultimate sortal, such as `kind`, `relator` or `type`, you can leave it empty: the validator then takes the stereotype's own nature, FUNCTIONAL_COMPLEX for `Person` as a «kind». On a subkind, role, phase or historical role you can leave it empty too: it then has the natures of the ultimate sortal above it, so a «role» `Student` under `Person` is FUNCTIONAL_COMPLEX. Papyrus still shows the tag as empty, because the validator fills it in, not the model. Only non-sortals, such as `category` or `mixin`, need their natures set by hand.
   - **`order`** stays 1 for ordinary classes. Use 2 or more for a class whose instances are types, or `*` for an orderless one.
   - **`isPowertype`** stays false unless the class is a powertype.

Give every class exactly one OntoUML class stereotype. The `restrictedTo` values are:

| Stereotype | `restrictedTo` | When left empty |
| --- | --- | --- |
| `kind` | exactly FUNCTIONAL_COMPLEX | taken as FUNCTIONAL_COMPLEX |
| `collective`, `quantity`, `relator`, `quality`, `event`, `situation`, `abstract` | exactly the nature of the same name: COLLECTIVE, QUANTITY, RELATOR, … | taken as that nature |
| `intrinsicMode`, `extrinsicMode` | exactly INTRINSIC_MODE, EXTRINSIC_MODE | taken as that nature |
| `type` | exactly TYPE, with `order` 2 or more | taken as TYPE; `order` must still be set |
| `subkind`, `role`, `phase`, `historicalRole` | the natures of the class they specialize, or some of them | taken from the ultimate sortal above it; reported by `restrictedToNotEmpty` when there is none, or more than one |
| `category`, `mixin`, `roleMixin`, `phaseMixin`, `historicalRoleMixin` | every nature found among the classes that specialize it, for example FUNCTIONAL_COMPLEX and COLLECTIVE | reported by `restrictedToNotEmpty` |

A class may never list a nature that one of its parents lacks. The validator reports this as `restrictionCompatibleSpecialization`. An ultimate sortal set to any nature other than its own, such as a «kind» restricted to EVENT, is reported by the rule for its stereotype, here `kindRestrictedToFunctionalComplex`.

Non-sortals (`category`, `mixin`, `roleMixin`, `phaseMixin`, `historicalRoleMixin`) must be abstract classes: tick **Is abstract** in the class's **Properties → UML** tab. Papyrus then shows the name in italics.

### 6. Add generalizations and relations

- **Generalization**: pick **Generalization** in the palette and drag from the specific class to the general one. For example, drag from a «role» `Student` to the «kind» `Person`. Every subkind, role and phase needs a path up to exactly one kind (or another ultimate sortal). Each stereotype admits only certain stereotypes above and below it; for example, a «kind» can specialize only a «category» or «mixin». See `allowedSupertypes` under [Validation rules](#validation-rules).
- **Phases**: phases come in partitions. Select the generalizations from the phases to their common class, for example from `Child` and `Adult` to `Person`, and add them to one generalization set with **isDisjoint** and **isCovering** both true. Every class in that set must be a «phase».
- **Association**: pick **Association** in the palette and drag between two classes. Then select the association and, in **Properties → Profile**, apply a relation stereotype, for example `mediation` between a «relator» `Enrollment` and the `Student` it mediates. Always draw the association between two classes before stereotyping it. An association created in **Model Explorer** has no ends, and both UML and the OntoUML rules reject it. Which class goes at which end follows from their natures, so for most stereotypes the direction you draw in does not matter. For `historicalDependence`, draw from the dependent to the dependee.
- **Instantiation**: draw an `instantiation` between a class and the higher-order «type» that classifies it, for example between `Department` and a `DepartmentType` of order 2. Give the end at `Department` the multiplicity `0..*`. To use the type as the powertype of a generalization set, set the set's **powertype** to it.
- **Parthood** (`componenthood`, `membership`, `subCollection`, `subQuantity`, `participational`, `temporal`, `structural`): mark the whole. Select the association end typed by the part, in **Model Explorer** or in the association's properties, and set its **Aggregation** to `composite` or `shared`. UML then draws the diamond at the whole. Exactly one end may carry an aggregation.
- **Property stereotypes**: `begin`, `end` and `addOnly` apply to attributes and association ends. Select the attribute or end in **Model Explorer** and apply the stereotype in the same tab.

### 7. Save and check the model

Save with **File → Save**. Then check the model in two ways:

- **Papyrus's own UML checks**: right-click the root model in **Model Explorer** and choose **Validation → Validate model**. The results appear in the **Model Validation** view. These checks cover UML well-formedness, not OntoUML. The validator below repeats their errors, so this step is optional.
- **The OntoUML rules**: from this repository's folder, after the one-time setup in [Before you start](#before-you-start), run the validator on your model's `.uml` file, which is in your project inside the workspace folder:

  ```bash
  mvn -q compile exec:java '-Dexec.args=validate "/path/to/workspace/university/university.uml" rules'
  ```

  The validator prints `Validation passed`, or one line per problem followed by `Validation failed: N violations`. Each line names the rule, then the class, generalization or association in brackets, then what is wrong. Lines starting with `UML` come from UML's own well-formedness checks. For example: `EVL sortalMustSpecializeUltimateSortal [university::Student] Every class decorated with a subordinate sortal stereotype must specialize a unique class decorated with an ultimate sortal stereotype.` The rules are listed under [Validation rules](#validation-rules). Fix the model in Papyrus, save, and run the validator again.

### Explore the examples

To look at the sample models, choose **File → Open Projects from File System** and select this repository's `examples` folder. It holds the profile and two models: `valid.uml`, a small university model, and `invalid.uml`, where every rule fails at least once and most elements are named after the rule they break. The samples have no diagrams. To draw one, select a `.uml` file in Project Explorer and choose **New → Papyrus Model**. In **Init Papyrus Diagram**, use the UML architecture context and keep the suggested filename. Then add a **Class Diagram** from the model root's **New Diagram** menu and drag classes from **Model Explorer** onto it. Work on a copy if you want to keep the samples unchanged.

### Share a model

Share the `.uml`, `.notation` and `.di` files together with the profile, and keep their relative paths intact. The `.uml` file alone carries the full model, but not the diagram layout. It uses Eclipse UML2's UML namespace and dynamic stereotype applications, so whether another UML tool can import it depends on that tool's support for that format.

---

The rest of this file is reference material: the profile's stereotypes and tags, how each rule is checked, and how to build and test this project.

## The profile

The profile follows the MagicDraw 2026x export "2026-11-03 - OntoUML Profile.xml", with the differences listed [below](#differences-from-the-magicdraw-export). Eclipse UML2 and EMF save models as UML XMI; the validator runs Eclipse OCL and Epsilon EVL rules on the same files.

`profile/ontouml.properties` declares the profile: name and URI, the `OntologicalNature` enumeration, and the stereotypes with their parents, extensions and tags. Abstract stereotypes, shown in italics below, cannot be applied. They exist to organize the hierarchy and to give the rules their contexts. Only the three roots extend a UML metaclass; every other stereotype inherits its root's extension.

**Class stereotypes** extend Class through *OntoUMLClass*, which carries the tags:

| Tag | Type | Default |
| --- | --- | --- |
| `restrictedTo` | `OntologicalNature [0..*]`: FUNCTIONAL_COMPLEX, COLLECTIVE, QUANTITY, RELATOR, INTRINSIC_MODE, EXTRINSIC_MODE, QUALITY, EVENT, SITUATION, TYPE, ABSTRACT | none in UML; each ultimate sortal has a default nature, see below |
| `order` | `UnlimitedNatural [1]`, where `*` means orderless | 1 |
| `isPowertype` | `Boolean [1]` | false |

| Stereotype | Parent |
| --- | --- |
| *Sortal*, *NonSortal* | *OntoUMLClass* |
| *RigidSortal*, *AntiRigidSortal* | *Sortal* |
| *UltimateSortal*, `subkind` | *RigidSortal* |
| *FirstOrderUltimateSortal*, `type` | *UltimateSortal* |
| `kind`, `collective`, `quantity`, `relator`, `intrinsicMode`, `extrinsicMode`, `quality`, `event`, `situation`, `abstract` | *FirstOrderUltimateSortal* |
| `role`, `phase`, `historicalRole` | *AntiRigidSortal* |
| `category`, `mixin`, *AntiRigidNonSortal* | *NonSortal* |
| `roleMixin`, `phaseMixin`, `historicalRoleMixin` | *AntiRigidNonSortal* |

**Association stereotypes** extend Association through *OntoUMLAssociation*:

| Stereotype | Parent |
| --- | --- |
| `material`, `comparative`, *OntoUMLBinaryAssociation* | *OntoUMLAssociation* |
| *ExistentialDependence*, *Parthood*, `bringingAbout`, `creation`, `termination`, `participation`, `manifestation`, `triggering`, `instantiation`, `historicalDependence`, `presence`, `constitution`, `change` | *OntoUMLBinaryAssociation* |
| `characterization`, `externalDependence`, `mediation` | *ExistentialDependence* |
| `componenthood`, `membership`, `subCollection`, `subQuantity`, `participational`, `temporal`, `structural` | *Parthood* |

**Property stereotypes** extend Property through *OntoUMLProperty*: `begin`, `end` and `addOnly`.

### Differences from the MagicDraw export

- The export's `OntoUML Property` stereotype is named `OntoUMLProperty`, because a stereotype name becomes an Ecore class name in the profile definition.
- The profile is flat. The export's `ClassStereotypes`, `Association Stereotypes` and `Property Stereotypes` packages are not reproduced, so rules refer to `OntoUML::kind` and so on.
- The export repeats the base Class extension on several sub-stereotypes, and gives `addOnly` its own extension. Here only the roots extend a metaclass, and the sub-stereotypes inherit it.
- Each ultimate sortal has a default nature: `kind` has FUNCTIONAL_COMPLEX, `collective` has COLLECTIVE, …, `type` has TYPE. This is declared as `kind.defaults=restrictedTo:FUNCTIONAL_COMPLEX` in the properties file. The export has no such defaults. UML would need `restrictedTo` redefined in each sub-stereotype, and Ecore, which Papyrus turns stereotypes into, supports neither that nor defaults for multi-valued tags. The builder therefore records each default as an annotation on its stereotype in `OntoUML.profile.uml`. Papyrus ignores these annotations; the validator reads them.
- Subordinate sortals inherit natures. This is declared as `Sortal.inherits=restrictedTo:UltimateSortal`: a sortal left without natures takes those of the single class above it that is decorated with an ultimate sortal. The export has no such rule. It is recorded as an annotation, like the defaults.
- `restrictedTo` is `[0..*]`, where the export has `[1..*]`. An empty `restrictedTo` is meaningful here, through the defaults and inheritance above. A `[1..*]` tag would also make Papyrus's own validation report every class left empty. The rule `restrictedToNotEmpty` still requires at least one nature once defaults and inheritance have been applied.
- Not carried over: the stereotype `Natural`, which extends Element and is not used by anything else; the generalization sets between stereotypes, such as `{disjoint, complete}`, which are noted as comments in the properties file; and MagicDraw's own profiles and diagrams.

## Validation rules

The validator loads the saved model, resolves cross-references, and requires the defined OntoUML profile on its root package.

Validation also follows references to other model files that apply the same OntoUML profile or contain its stereotype applications, including references through intermediate models. Both OCL and EVL check those files, so findings may name elements in a referenced model. Profile definitions, UML metamodels, and libraries without OntoUML applications stay outside this scope. Defaults are filled across all selected model files before natures are inherited. Validation never saves any of them. `mvn test` covers cross-file inheritance, incompatible natures, referenced-model findings, transitive and cyclic references, and unchanged input files.

It first runs UML2's own well-formedness checks, the ones Papyrus runs under **Validation → Validate model**, on every model element and stereotype application. Each error becomes a `UML wellFormedness` finding. These catch broken UML that the OntoUML rules take for granted, such as an association without ends. Warnings are left to Papyrus.

It then runs two rule files. Their rules come from the OntoUML specification (2026-12-02), chapters 10 to 13, and use its rule names and messages. They include every rule of the MagicDraw export. The conformance report, [docs/conformance.html](docs/conformance.html), maps each item of these chapters to its rule and explains every adjustment. Open it in a browser from a local copy of the repository; GitHub shows only its source.

- `rules/ontouml.ocl` is a Complete OCL document over the profile's Ecore definition. It holds the rules that read only one class's tags:
  - `restrictedToNotEmpty`, which is not in the specification (see below);
  - `nonTypeClassesHaveOrderOneAndPowertypeFalse`, `exclusiveTypeNatureImpliesHighOrderOrOrderless`, `mixedTypeNatureImpliesOrderless`, `mixedTypeNatureImpliesIsPowertypeFalse`, `firstOrderRestrictions`, `secondOrderOrGreaterRestrictions`, `powertypeOrderConstraint`, `isFirstOrder` and `typeOrderedAndRestrictedToType`;
  - one rule per ultimate sortal for its nature: `kindRestrictedToFunctionalComplex`, `collectiveRestrictedTo`, `quantityRestrictedTo`, `relatorRestrictedToRelator`, `intrinsicModeRestrictedTo`, `extrinsicModeRestrictedTo`, `qualityRestrictedToQuality`, `eventRestrictedToEvent` and `situationRestrictedToSituation`.

  A `-- message <rule>: <text>` comment gives each rule's message. In Ecore, `order` is an integer, so `*` is written `-1`.
- `rules/ontouml.evl` holds the rules that need several elements. The model is registered as `OntoUML`, and the rules reach UML elements through each stereotype application's `base_Class`, `base_Association` or `base_Property`. [Epsilon Validation Language reference](https://eclipse.dev/epsilon/doc/evl/)

  | Elements | Rules |
  | --- | --- |
  | Classes | `classesMustHaveExactlyOneStereotype`, `sortalMustSpecializeUltimateSortal`, `restrictedToSingleNature`, `ultimateSortalUniqueNatureRestriction`, `rigidSortalCantSpecializeAntiRigid`, `ultimateSortalCantSpecializeAnotherSortal`, `antiRigidSortalCannotSpecializeAbstractOrEvent`, `antiRigidNonSortalCannotSpecializeAbstractOrEvent`, `nonSortalMustBeAbstract`, `nonSortalCantSpecializeSortal`, `nonSortalMustHaveSortalSpecialization`, `categoryCantSpecializeAntiRigid`, `mixinCantSpecializeAntiRigid`, `mixinHasToIncludeEndurantNatures`, `phaseMustBeDefinedInPartition`, `historicalRoleMustParticipateInEvent` |
  | Generalizations | `orderCompatibleSpecialization`, `restrictionCompatibleSpecialization`, `allowedSupertypes`, `allowedSubtypes` |
  | Generalization sets | `generalizationSetPowertypeRestrictedToType`, `generalizationSetPowertypeHasIsPowertypeFalse`, `generalizationSetPowertypeConnectedByInstantiation`, `completeGeneralizationSetRequiresMandatoryInstantiation`, `overlappingGeneralizationSetForbidsSingleInstantiation` |
  | Associations | `binaryAssociationHasTwoEnds`, `parthoodHasOneWhole`, one `<stereotype>AllowedEnds` rule per association stereotype, `constitutionEndsOfSameCategory`, `constitutionEndsOfDifferentKinds`, `historicalDependenceEventDependentRequiresEventDependee`, `instantiationHigherOrderEndRestrictedToType`, `instantiationOrderConstraint`, `instantiationBaseTypeEndMultiplicity`, `instantiationPowertypeEndMultiplicity` |
  | Properties | `beginOwnedByConcreteIndividualClass`, `beginIsReadOnly`, `beginValuedInADatatype`, `endOwnedByConcreteIndividualClass`, `endValuedInADatatype`, `addOnlyMultiplicity`, `addOnlyNotReadOnly` |

The specification gives no names to its "Allowed Supertypes", "Allowed Subtypes" and "Allowed Ends" sections. Here they are `allowedSupertypes`, which checks the general class against the specific class's list; `allowedSubtypes`, which checks the specific class against the general class's list; and `mediationAllowedEnds` and so on. Where the two lists disagree, such as a «role» under a «situation», which «role» allows and «situation» does not, only one of the two rules reports it.

### Association ends

The specification names each stereotype's ends, such as the relator end and the mediated end of a «mediation», but does not say which end of a UML association is which. The rules match ends to roles as follows:

- An "Allowed Ends" rule holds when the two ends can be matched to the two roles in either order. A class "restricted exactly to {EVENT}" is one whose natures, after defaults and inheritance, are EVENT and nothing else.
- For a parthood, the end with shared or composite aggregation is typed by the part, and the class at the other end is the whole. `parthoodHasOneWhole`, which is not in the specification, requires exactly one such end. `membershipAllowedEnds` then requires the whole to be the collective.
- For «instantiation», the higher-order type end is the end whose class can classify the other one: restricted to {TYPE}, with an order one higher or `*`. Failing that, it is the only end restricted to {TYPE}; failing that, the end the association is navigable to. The specification's OCL takes the second member end, but Papyrus lists the ends of an association drawn from A to B with B's end first, so that convention would depend on drawing direction.
- For «historicalDependence», the dependee is the end the association is navigable to: in Papyrus, the class the association was drawn to. When the association is navigable both ways or neither, `historicalDependenceEventDependentRequiresEventDependee` is not checked.

### Departures from the specification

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

## Build and test

### Toolchain

| Component | Version and role |
| --- | --- |
| Papyrus Desktop | 7.1.0 (2025‑06), the latest Desktop release listed on the official download page when checked on 2026‑12‑02. The standalone RCP includes a Java 21 runtime. |
| UML standard | UML 2.5, as documented by Papyrus. |
| Eclipse UML2 | Runtime bundle `org.eclipse.uml2.uml` **5.5.0.v20221116-1811**, verified in the Linux 7.1.0 archive. UML2 **5.6.0.v20260601-1345** is listed in the newer Eclipse 2026‑09 train and is outside this project's compatibility baseline. |
| Eclipse OCL | Classic Ecore binding **3.22.0.v20240902-1518** from Eclipse 2025‑06. |
| Epsilon EVL | **2.9.0** from Maven Central. |
| Build | JDK 21 or newer, Maven 3.9, Bash, and curl. The bundled Papyrus runtime is sufficient for the editor. |

Sources: [Papyrus releases](https://eclipse.dev/papyrus/download.html), [Papyrus 7.1.0 announcement](https://gitlab.eclipse.org/eclipse/papyrus/discussion/-/issues/17), [2025‑06 p2 repository](https://download.eclipse.org/releases/2025-06/202506111000/), [2026‑09 UML2 bundle](https://download.eclipse.org/releases/2026-09/202609091000/buildInfo/archive/download.eclipse.org/releases/2026-09/202609091000/index/org.eclipse.uml2.uml_5.6.0.v20260601-1345.html).

The bootstrap installs the exact UML2 and OCL p2 bundles into the local Maven repository. The POM pins Maven Central dependencies separately. The Java code uses `UMLResourcesUtil.init`, UML2's profile construction and definition APIs, Classic OCL's Ecore invariant API, and Epsilon's `InMemoryEmfModel` and `EvlModule`. [UML2 profile development](https://wiki.eclipse.org/MDT/UML2/Introduction_to_UML2_Profiles), [Eclipse OCL standalone configuration](https://help.eclipse.org/latest/topic/org.eclipse.ocl.doc/help/Standalone.html), [Eclipse OCL Classic programmer's guide](https://help.eclipse.org/latest/topic/org.eclipse.ocl.doc/help/ProgrammersGuide.html), [Epsilon downloads](https://eclipse.dev/epsilon/download/), [Running Epsilon from Java](https://eclipse.dev/epsilon/doc/articles/run-epsilon-from-java/).

### Run the tests

From the project root:

```bash
./scripts/bootstrap.sh
mvn test
./scripts/smoke.sh
mvn -q compile exec:java "-Dexec.args=validate examples/valid.uml rules"
mvn -q compile exec:java "-Dexec.args=validate examples/invalid.uml rules"
```

`.mvn/jvm.config` silences the `sun.misc.Unsafe` warnings that Maven 3.9 prints on JDK 24 and later. It sets `--sun-misc-unsafe-memory-access=allow`. It also sets `-XX:+IgnoreUnrecognizedVMOptions`, so that JDKs older than 23, which do not know that option, still start.

The valid example exits zero. The invalid example exits nonzero and reports 105 findings: every rule fails at least once, and most of its elements are named for what they break. The smoke script checks both the distributed XMI and an independently generated set of files. For a model path containing spaces, quote the argument inside `exec.args`, for example `'-Dexec.args=validate "my models/model.uml" rules'`.

### Build the profile and samples

The Java generator loads the UML metamodel and primitive types, builds the profile, calls `Profile.define()`, and writes the profile and the two sample models to the output directory:

```bash
mvn -q compile exec:java "-Dexec.args=generate profile/ontouml.properties target/demo"
```

To build only the profile:

```bash
mvn -q compile exec:java "-Dexec.args=build-profile profile/ontouml.properties target/OntoUML.profile.uml"
```

Saved files get XMI ids derived from each element's place in the model, such as `_OntoUML.kind`, instead of random UUIDs. Regenerating the profile reproduces the same ids, so models that reference it keep resolving, provided no stereotype is renamed or removed. Treat the distributed profile as a versioned artifact anyway. For a breaking change, assign a new profile URI and migrate existing models deliberately. The sample generator expects the stereotypes and tags above. If you change them, update `Examples.java` and the rules as needed.

Commit the declarative inputs, released profile, semantic models, and any diagram companions together when changing them. The `target/` directory is ignored.

### Regenerate the conformance report

`scripts/build_conformance.py` writes [docs/conformance.html](docs/conformance.html). It reads the constraints, allowed-type and allowed-end sections and stereotype sections from the specification's LaTeX sources, which are not part of this repository, and the rule files and profile from this one. It needs Python 3 and nothing else. Give it the LaTeX project's folder, and the validator's output on both samples:

```bash
mkdir -p target
mvn -q compile exec:java "-Dexec.args=validate examples/invalid.uml rules" > target/invalid.log
mvn -q compile exec:java "-Dexec.args=validate examples/valid.uml rules" > target/valid.log
python3 scripts/build_conformance.py /path/to/OntoUML-Specification . docs/conformance.html \
    target/invalid.log target/valid.log "$(git rev-parse --short HEAD)"
```

The script fails, and lists why, if an item of the specification is not traced to an implementation, if a traced rule is missing from the rule files, or if a traced rule never fires on `examples/invalid.uml`. When the rules or the specification change, update its tables to match.

### Status in Papyrus

The OntoUML profile has been applied in Papyrus 7.1.0 and used to stereotype classes and associations, and the validator checks models saved there. The previous Research profile was also checked by hand in Papyrus 7.1.0: applying the profile, saving the model, running native validation and reloading the result in the validator. The standalone build, generation and validation are covered by `mvn test` and `./scripts/smoke.sh`.

## Licenses and third-party notices

The project's original code uses the [MIT License](LICENSE). See [third-party notices](THIRD_PARTY_NOTICES.md)
for the dependency licenses, upstream attributions, source locations, redistribution
requirements, and the pending license of the source OntoUML profile.

The source OntoUML Profile XMI is being submitted to the Object Management Group
(OMG). Its authors intend to make it broadly usable without restrictions; the
final license and attribution terms will be recorded when available. This
expected future license is separate from this repository's MIT license.
