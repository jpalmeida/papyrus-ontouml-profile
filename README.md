# OntoUML profile for Papyrus

The OntoUML stereotypes, with their validation rules, as a UML profile for Papyrus. The profile follows the MagicDraw 2026x export "2026-11-03 - OntoUML Profile.xml". Papyrus Desktop edits the diagrams and stereotype values. Eclipse UML2 and EMF save the semantic model as UML XMI. A standalone Maven command runs the Eclipse OCL and Epsilon EVL rules against the same file. The project can be edited in VS Code or Codex and its original code is licensed under MIT. Third-party dependencies and the source OntoUML profile retain their own terms; see [Licenses and third-party notices](#licenses-and-third-party-notices).

## Model with OntoUML in Papyrus

This walkthrough is for modelers who know OntoUML but are new to Papyrus. It takes you from an empty workspace to a validated OntoUML class diagram. Menu and button names follow Papyrus Desktop 7.1.0 and its documentation. The walkthrough has not yet been tried end to end with this profile; see [Status in Papyrus](#status-in-papyrus).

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

A class may never list a nature that one of its parents lacks. The validator reports this as `restrictionCompatibleSpecialization`. An ultimate sortal set to any nature other than its own, such as a «kind» restricted to EVENT, is reported as `ultimateSortalRestrictedToItsNature`.

### 6. Add generalizations and relations

- **Generalization**: pick **Generalization** in the palette and drag from the specific class to the general one. For example, drag from a «role» `Student` to the «kind» `Person`. Every subkind, role and phase needs a path up to exactly one kind (or another ultimate sortal).
- **Association**: pick **Association** in the palette and drag between two classes. Then select the association and, in **Properties → Profile**, apply a relation stereotype, for example `mediation` between a «relator» `Enrollment` and the `Student` it mediates. Always draw the association between two classes before stereotyping it. An association created in **Model Explorer** has no ends, and both UML and the OntoUML rules reject it.
- **Parthood** (`componenthood`, `membership`, `subCollection`, `subQuantity`, `participational`, `temporal`, `structural`): mark the whole. Select the association end typed by the part, in **Model Explorer** or in the association's properties, and set its **Aggregation** to `composite` or `shared`. UML then draws the diamond at the whole. Exactly one end may carry an aggregation.
- **Property stereotypes**: `begin`, `end` and `addOnly` apply to attributes and association ends. Select the attribute or end in **Model Explorer** and apply the stereotype in the same tab.

### 7. Save and check the model

Save with **File → Save**. Then check the model in two ways:

- **Papyrus's own UML checks**: right-click the root model in **Model Explorer** and choose **Validation → Validate model**. The results appear in the **Model Validation** view. These checks cover UML well-formedness, not OntoUML. The validator below repeats their errors, so this step is optional.
- **The OntoUML rules**: from this repository's folder, run the validator on your model's `.uml` file, which is in your project inside the workspace folder:

  ```bash
  mvn -q compile exec:java '-Dexec.args=validate "/path/to/workspace/university/university.uml" rules'
  ```

  The validator prints `Validation passed`, or one line per problem followed by `Validation failed: N violations`. Each line names the rule, then the class, generalization or association in brackets, then what is wrong. Lines starting with `UML` come from UML's own well-formedness checks. For example: `EVL sortalMustSpecializeUltimateSortal [university::Student] Every class decorated with a subordinate sortal stereotype must specialize a unique class decorated with an ultimate sortal stereotype.` The rules are listed under [Validation rules](#validation-rules). Fix the model in Papyrus, save, and run the validator again.

### Explore the examples

To look at the sample models, choose **File → Open Projects from File System** and select this repository's `examples` folder. It holds the profile and two models: `valid.uml`, a small university model, and `invalid.uml`, where each class is named after the rule it breaks. The samples have no diagrams. To draw one, select a `.uml` file in Project Explorer and choose **New → Papyrus Model**. In **Init Papyrus Diagram**, use the UML architecture context and keep the suggested filename. Then add a **Class Diagram** from the model root's **New Diagram** menu and drag classes from **Model Explorer** onto it. Work on a copy if you want to keep the samples unchanged.

### Share a model

Share the `.uml`, `.notation` and `.di` files together with the profile, and keep their relative paths intact. The `.uml` file alone carries the full model, but not the diagram layout. It uses Eclipse UML2's UML namespace and dynamic stereotype applications, so whether another UML tool can import it depends on that tool's support for that format.

## Toolchain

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

## Run from a terminal

From the project root:

```bash
./scripts/bootstrap.sh
mvn test
./scripts/smoke.sh
mvn -q compile exec:java "-Dexec.args=validate examples/valid.uml rules"
mvn -q compile exec:java "-Dexec.args=validate examples/invalid.uml rules"
```

`.mvn/jvm.config` silences the `sun.misc.Unsafe` warnings that Maven 3.9 prints on JDK 24 and later. It sets `--sun-misc-unsafe-memory-access=allow`. It also sets `-XX:+IgnoreUnrecognizedVMOptions`, so that JDKs older than 23, which do not know that option, still start.

The valid example exits zero. The invalid example exits nonzero and reports 38 named findings: every rule fails at least once, and each class and association in it is named for what it breaks. The smoke script checks both the distributed XMI and an independently generated set of files. For a model path containing spaces, quote the argument inside `exec.args`, for example `'-Dexec.args=validate "my models/model.uml" rules'`.

## The profile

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

## Build the profile and samples

The Java generator loads the UML metamodel and primitive types, builds the profile, calls `Profile.define()`, and writes the profile and the two sample models to the output directory:

```bash
mvn -q compile exec:java "-Dexec.args=generate profile/ontouml.properties target/demo"
```

To build only the profile:

```bash
mvn -q compile exec:java "-Dexec.args=build-profile profile/ontouml.properties target/OntoUML.profile.uml"
```

Saved files get XMI ids derived from each element's place in the model, such as `_OntoUML.kind`, instead of random UUIDs. Regenerating the profile reproduces the same ids, so models that reference it keep resolving, provided no stereotype is renamed or removed. Treat the distributed profile as a versioned artifact anyway. For a breaking change, assign a new profile URI and migrate existing models deliberately. The sample generator expects the stereotypes and tags above. If you change them, update `Examples.java` and the rules as needed.

## Validation rules

The validator loads the saved model, resolves cross-references, and requires the defined OntoUML profile on its root package.

Validation also follows references to other model files that apply the same OntoUML profile or contain its stereotype applications, including references through intermediate models. Both OCL and EVL check those files, so findings may name elements in a referenced model. Profile definitions, UML metamodels, and libraries without OntoUML applications stay outside this scope. Defaults are filled across all selected model files before natures are inherited. Validation never saves any of them. `mvn test` covers cross-file inheritance, incompatible natures, referenced-model findings, transitive and cyclic references, and unchanged input files.

It first runs UML2's own well-formedness checks, the ones Papyrus runs under **Validation → Validate model**, on every model element and stereotype application. Each error becomes a `UML wellFormedness` finding. These catch broken UML that the OntoUML rules take for granted, such as an association without ends. Warnings are left to Papyrus.

It then runs two rule files, using the rule names and messages of the export:

- `rules/ontouml.ocl` is a Complete OCL document over the profile's Ecore definition. It holds the rules that read only one class's tags: `nonTypeClassesHaveOrderOneAndPowertypeFalse`, `exclusiveTypeNatureImpliesHighOrderOrOrderless`, `mixedTypeNatureImpliesOrderless`, `mixedTypeNatureImpliesIsPowertypeFalse` and `typeOrderedAndRestrictedToType`. A `-- message <rule>: <text>` comment gives each rule's message. In Ecore, `order` is an integer, so `*` is written `-1`.
- `rules/ontouml.evl` holds the rules that need several elements: `classesMustHaveExactlyOneStereotype`, `orderCompatibleSpecialization`, `restrictionCompatibleSpecialization`, `sortalMustSpecializeUltimateSortal`, `cantSpecializeMoreThanOneUltimateSortal`, `rigidSortalCantSpecializeAntiRigid`, `ultimateSortalCantSpecializeAnotherSortal`, `antiRigidSortalCannotSpecializeAbstractOrEvent`, `antiRigidNonSortalCannotSpecializeAbstractOrEvent` and the added `ultimateSortalRestrictedToItsNature`. It also holds the association rules described below. The model is registered as `OntoUML`, and the rules reach UML generalizations through each stereotype application's `base_Class`. [Epsilon Validation Language reference](https://eclipse.dev/epsilon/doc/evl/)

Where the rules depart from the export:

- `sortalMustSpecializeUltimateSortal` looks for the ultimate sortal among all ancestors. The export's OCL looks only at parents and grandparents, so it rejects a «role» three levels below its «kind».
- Before any rule runs, the validator fills each empty `restrictedTo`. An ultimate sortal gets its default nature. A subordinate sortal then gets the natures of the single ultimate sortal above it. This happens in memory only; the model file is not changed. All rules, OCL and EVL alike, therefore see the same natures. For example, a «role» `Student` and its «kind» `Person`, both left empty, are both checked as FUNCTIONAL_COMPLEX.
- `ultimateSortalRestrictedToItsNature` is added. It requires an ultimate sortal to be restricted to exactly its stereotype's nature, as recorded in the profile. The export checks this only for «type», in `typeOrderedAndRestrictedToType`, so a «type» set to another nature is reported by both rules.
- `exclusiveTypeNatureImpliesHighOrderOrOrderless` ignores classes whose `restrictedTo` is still empty. In the export, an empty `restrictedTo` satisfies "all natures are TYPE", so every class left empty would fail it.
- `restrictedToNotEmpty` is added. It requires at least one nature, as the export's `[1..*]` multiplicity of `restrictedTo` did, but only after defaults and inheritance are applied. Ultimate sortals always pass it, and subordinate sortals pass it whenever there is a single ultimate sortal above them.
- `cantSpecializeMoreThanOneUltimateSortal` has no message in the export, so it has one written here.

### Association rules

The export constrains no association stereotype. The rules below are a draft from the OntoUML 2 rules, still to be reviewed. They read the natures of the classes at the ends, after defaults and inheritance. Except for parthood, they do not depend on which end is which, since a UML association has no fixed source and target.

| Rule | Applies to | Requires |
| --- | --- | --- |
| `binaryAssociationHasTwoEnds` | every stereotype under *OntoUMLBinaryAssociation* | exactly two ends, both typed |
| `bringingAboutConnectsEventAndSituation` | `bringingAbout` | an EVENT at one end and a SITUATION at the other |
| `triggeringConnectsSituationAndEvent` | `triggering` | a SITUATION at one end and an EVENT at the other |
| `mediationInvolvesRelator` | `mediation` | a RELATOR at one end |
| `characterizationInvolvesIntrinsicMoment` | `characterization` | an INTRINSIC_MODE or QUALITY at one end |
| `externalDependenceInvolvesMode` | `externalDependence` | an INTRINSIC_MODE or EXTRINSIC_MODE at one end |
| `creationInvolvesEvent`, `terminationInvolvesEvent`, `participationInvolvesEvent`, `manifestationInvolvesEvent` | `creation`, `termination`, `participation`, `manifestation` | an EVENT at one end |
| `instantiationInvolvesType` | `instantiation` | a TYPE at one end |
| `parthoodHasOneWhole` | every stereotype under *Parthood* | exactly one end with shared or composite aggregation, which marks the other end's class as the whole |
| `componenthoodConnectsFunctionalComplexes` | `componenthood` | FUNCTIONAL_COMPLEX at both ends |
| `subCollectionConnectsCollectives` | `subCollection` | COLLECTIVE at both ends |
| `subQuantityConnectsQuantities` | `subQuantity` | QUANTITY at both ends |
| `participationalConnectsEvents` | `participational` | EVENT at both ends |
| `membershipWholeIsCollective` | `membership` | a COLLECTIVE as the whole |

"An EVENT at one end" means that the class at that end is restricted to EVENT only. A class that may also be something else does not qualify. No rule yet covers `material`, `comparative`, `historicalDependence`, `presence`, `constitution` or `change`. The parthoods `temporal` and `structural` are covered only by `parthoodHasOneWhole`.

Commit the declarative inputs, released profile, semantic models, and any diagram companions together when changing them. The `target/` directory is ignored.

## Status in Papyrus

The previous Research profile was checked by hand in Papyrus 7.1.0. That check covered applying the profile, saving the model, running native validation and reloading the result in the validator. The OntoUML profile has not yet been opened in Papyrus. Its files are produced with the same UML2 version and APIs, but abstract stereotypes and multi-valued enumeration tags are new here. The standalone build, generation and validation are covered by `./scripts/smoke.sh`.

## Licenses and third-party notices

The project's original code uses the [MIT License](LICENSE). See [third-party notices](THIRD_PARTY_NOTICES.md)
for the dependency licenses, upstream attributions, source locations, redistribution
requirements, and the pending license of the source OntoUML profile.

The source OntoUML Profile XMI is being submitted to the Object Management Group
(OMG). Its authors intend to make it broadly usable without restrictions; the
final license and attribution terms will be recorded when available. This
expected future license is separate from this repository's MIT license.
