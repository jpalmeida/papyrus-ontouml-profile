# OntoUML profile for Papyrus

Produce OntoUML models in [Eclipse Papyrus](https://eclipse.dev/papyrus/) and check them against the rules of the OntoUML specification. This repository gives you:

- **The OntoUML profile**, `examples/OntoUML.profile.uml`. It holds every class, relation and property stereotype of the specification with their tags (`restrictedTo`, `order`, `isPowertype`), ready to apply to a Papyrus model.
- **OntoUML validation inside Papyrus**: a feature that adds the rules to Papyrus's own **Validation → Validate model**. It reports every breach of the constraints in chapters 10 to 13 of the OntoUML specification (2026-12-02) as a validation marker naming the rule, on the element concerned, including unsaved edits; see [docs/PAPYRUS_PLUGIN.md](docs/PAPYRUS_PLUGIN.md). An optional second feature fills OntoUML classes in diagrams by their ontological nature; see [Color classes by nature](docs/PAPYRUS_PLUGIN.md#color-classes-by-nature).
- **A command-line validator** with the same rules, for saved models, scripts and CI. It also reports broken UML, one line per problem.
- **Two sample models**: a small university model that passes, and a model in which every rule fails at least once.
- **The specification's examples, drawn in Papyrus**: each example figure of chapters 10 to 13 as a model with its class diagram, rendered by Papyrus itself; see [docs/EXAMPLES.md](docs/EXAMPLES.md).
- **A record of how the specification is implemented**, item by item; see [How the profile implements the specification](#how-the-profile-implements-the-specification).

The [project site](https://jpalmeida.github.io/papyrus-ontouml-profile/) publishes this README, the [tutorial](docs/TUTORIAL.md) and the other documents of `docs`, including the conformance report.

It is meant for modelers who know OntoUML. No Papyrus experience is needed: the walkthrough below starts from installing it. The project's own code is under the MIT license; see [Licenses and third-party notices](#licenses-and-third-party-notices).

## Quick start

1. Install [Papyrus Desktop 7.1.0](https://download.eclipse.org/modeling/mdt/papyrus/papyrus-desktop/rcp/2025-06/7.1.0/).
2. Build the OntoUML validation feature and install it in Papyrus from `target/plugin/ontouml-validation-site.zip` with **Help → Install New Software…**; see [Install](docs/PAPYRUS_PLUGIN.md#install):

   ```bash
   ./scripts/bootstrap.sh    # once, see "Before you start"
   plugin/build.sh
   ```

3. Copy `examples/OntoUML.profile.uml` into your Papyrus project and apply it to your model.
4. Draw classes and associations, and give each an OntoUML stereotype.
5. Right-click the model in **Model Explorer** and choose **Validation → Validate model**. The OntoUML findings appear in **Problems** and **Model Validation**.

Each step is explained in [Model with OntoUML in Papyrus](#model-with-ontouml-in-papyrus). For a guided example with screenshots, from a new project to a validation error and its fix, see the [tutorial](docs/TUTORIAL.md). Without the feature, or in a script, check a saved model from this repository's folder instead:

```bash
mvn -q compile exec:java '-Dexec.args=validate "/path/to/workspace/project/model.uml" rules'
```

## Before you start

Papyrus needs nothing beyond its download, which includes its own Java runtime. Building the validation feature and running the command-line validator need JDK 21 or newer, Maven 3.9, Bash and curl; the feature build also needs Papyrus Desktop 7.1.0 on macOS (see [For developers](docs/PAPYRUS_PLUGIN.md#for-developers)). Once installed, the feature needs none of them. Clone or download this repository, and run this once from its folder:

```bash
./scripts/bootstrap.sh
```

It downloads the Eclipse UML2 and OCL bundles from the Eclipse 2025-06 release and installs them into your local Maven repository. Maven fetches the remaining dependencies the first time you run the validator.

## Model with OntoUML in Papyrus

This walkthrough is for modelers who know OntoUML but are new to Papyrus. [docs/TUTORIAL.md](docs/TUTORIAL.md) follows the same steps with screenshots, building an employment model. It takes you from an empty workspace to a validated OntoUML class diagram. Menu and button names follow Papyrus Desktop 7.1.0 and its documentation.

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

- **Generalization**: pick **Generalization** in the palette and drag from the specific class to the general one. For example, drag from a «role» `Student` to the «kind» `Person`. Every subkind, role and phase needs a path up to exactly one kind (or another ultimate sortal). Each stereotype admits only certain stereotypes above and below it; for example, a «kind» can specialize only a «category» or «mixin». The specification lists them under "Allowed Supertypes" and "Allowed Subtypes", and the validator reports a breach as `allowedSupertypes` or `allowedSubtypes`.
- **Phases**: phases come in partitions. Select the generalizations from the phases to their common class, for example from `Child` and `Adult` to `Person`, and add them to one generalization set with **isDisjoint** and **isCovering** both true. Every class in that set must be a «phase».
- **Association**: pick **Association** in the palette and drag between two classes. Then select the association and, in **Properties → Profile**, apply a relation stereotype, for example `mediation` between a «relator» `Enrollment` and the `Student` it mediates. Always draw the association between two classes before stereotyping it. An association created in **Model Explorer** has no ends, and both UML and the OntoUML rules reject it. Which class goes at which end follows from their natures, so for most stereotypes the direction you draw in does not matter. For `historicalDependence`, draw from the dependent to the dependee.
- **Instantiation**: draw an `instantiation` between a class and the higher-order «type» that classifies it, for example between `Department` and a `DepartmentType` of order 2. Give the end at `Department` the multiplicity `0..*`. To use the type as the powertype of a generalization set, set the set's **powertype** to it.
- **Parthood** (`componenthood`, `membership`, `subCollection`, `subQuantity`, `participational`, `temporal`, `structural`): mark the whole. Select the association end typed by the part, in **Model Explorer** or in the association's properties, and set its **Aggregation** to `composite` or `shared`. UML then draws the diamond at the whole. Exactly one end may carry an aggregation.
- **Property stereotypes**: `begin`, `end` and `addOnly` apply to attributes and association ends. Select the attribute or end in **Model Explorer** and apply the stereotype in the same tab.

### 7. Check the model

Right-click the root model in **Model Explorer** and choose **Validation → Validate model**. With the OntoUML validation feature installed, Papyrus checks UML well-formedness and the OntoUML rules together, on the model as it is in the editor, whether saved or not. The results appear in the **Problems** and **Model Validation** views, and as decorations in **Model Explorer** and on diagrams. Each OntoUML message starts with the rule's name, for example `sortalMustSpecializeUltimateSortal: Every class decorated with a subordinate sortal stereotype must specialize a unique class decorated with an ultimate sortal stereotype.` Double-click a marker to go to the element. Fix the model and validate again. [docs/PAPYRUS_PLUGIN.md](docs/PAPYRUS_PLUGIN.md) explains rule selection, **Validate subtree**, referenced models and what each kind of result means.

Without the feature, Papyrus's **Validate model** checks UML only. You can then check the OntoUML rules with the command-line validator, which is also the way to check models in scripts and CI:

- Save with **File → Save**. Then, from this repository's folder, after the one-time setup in [Before you start](#before-you-start), run the validator on your model's `.uml` file, which is in your project inside the workspace folder:

  ```bash
  mvn -q compile exec:java '-Dexec.args=validate "/path/to/workspace/university/university.uml" rules'
  ```

  The validator prints `Validation passed`, or one line per problem followed by `Validation failed: N violations`. Each line names the rule, then the class, generalization or association in brackets, then what is wrong. Lines starting with `UML` come from UML's own well-formedness checks. For example: `EVL sortalMustSpecializeUltimateSortal [university::Student] Every class decorated with a subordinate sortal stereotype must specialize a unique class decorated with an ultimate sortal stereotype.` The rules are listed in [docs/CONFORMANCE.md](docs/CONFORMANCE.md#the-rules). Fix the model in Papyrus, save, and run the validator again.

### Explore the examples

To look at the sample models, choose **File → Open Projects from File System** and select this repository's `examples` folder. It holds the profile and two models: `valid.uml`, a small university model, and `invalid.uml`, where every rule fails at least once and most elements are named after the rule they break. The samples have no diagrams. To draw one, select a `.uml` file in Project Explorer and choose **New → Papyrus Model**. In **Init Papyrus Diagram**, use the UML architecture context and keep the suggested filename. Then add a **Class Diagram** from the model root's **New Diagram** menu and drag classes from **Model Explorer** onto it. Work on a copy if you want to keep the samples unchanged.

The `examples/spec` folder holds one model per example figure of the specification, each with its class diagram. Open its `.di` file in Papyrus to see the diagram. [docs/EXAMPLES.md](docs/EXAMPLES.md) shows all the diagrams, with the result of validating each model.

### Share a model

Share the `.uml`, `.notation` and `.di` files together with the profile, and keep their relative paths intact. The `.uml` file alone carries the full model, but not the diagram layout. It uses Eclipse UML2's UML namespace and dynamic stereotype applications, so whether another UML tool can import it depends on that tool's support for that format.

## How the profile implements the specification

The profile and its rules result from a careful analysis of the OntoUML specification (2026-12-02), chapters 10 to 13. Every stereotype, meta-property and constraint is implemented, and so is every "Allowed Supertypes", "Allowed Subtypes" and "Allowed Ends" section.

A specification can't be carried over to a UML tool as is, because UML tools differ in how they support profiles. UML lets a sub-stereotype redefine an inherited tag, for example, but Papyrus, which turns stereotypes into Ecore classes, supports neither that nor defaults for multi-valued tags. Tools also differ in the order in which they store an association's ends, which the specification's OCL relies on. Each such point was given a solution that works with Papyrus and Eclipse UML2, so that a model is checked as the specification intends. For example, each ultimate sortal's default nature is recorded in the profile and applied by the validator, and an association's ends are told apart by their aggregation and navigability rather than by their order. Where the specification's OCL can't be evaluated as written, or contradicts its own text, the rules follow the text.

To look deeper:

- [docs/CONFORMANCE.md](docs/CONFORMANCE.md) explains these solutions: how the profile differs from the MagicDraw export, which rule implements which constraint, how association ends are matched to their roles, and where and why the rules depart from the specification.
- [The conformance report](docs/conformance.html) traces each item of the specification to its implementation, and shows the finding each rule produces on the invalid sample. Read it on the [project site](https://jpalmeida.github.io/papyrus-ontouml-profile/conformance-report.html), or open `docs/conformance.html` in a browser from a local copy of the repository; GitHub shows only its source.

---

The rest of this file is reference material: the profile's stereotypes and tags, what the validator checks, and how to build and test this project.

## The profile

The profile follows the MagicDraw 2026x export "2026-11-03 - OntoUML Profile.xml", with the differences listed in [docs/CONFORMANCE.md](docs/CONFORMANCE.md#differences-from-the-magicdraw-export). Eclipse UML2 and EMF save models as UML XMI; the validator runs Eclipse OCL and Epsilon EVL rules on the same files.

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

## Validation rules

In Papyrus, the OntoUML validation feature runs these rules under **Validation → Validate model**; its behavior is described in [docs/PAPYRUS_PLUGIN.md](docs/PAPYRUS_PLUGIN.md) and specified in [docs/PAPYRUS_VALIDATION_PLUGIN.md](docs/PAPYRUS_VALIDATION_PLUGIN.md). The feature and the command-line validator share one engine (`org.example.ontouml.validation.core`) and report the same rule findings. The rest of this section describes the command-line validator.

The validator loads the saved model, resolves cross-references, and requires the defined OntoUML profile on its root package.

Validation also follows references to other model files that apply the same OntoUML profile or contain its stereotype applications, including references through intermediate models. Both OCL and EVL check those files, so findings may name elements in a referenced model. Profile definitions, UML metamodels, and libraries without OntoUML applications stay outside this scope. Defaults are filled across all selected model files before natures are inherited. Validation never saves any of them. `mvn test` covers cross-file inheritance, incompatible natures, referenced-model findings, transitive and cyclic references, and unchanged input files.

It first runs UML2's own well-formedness checks, the ones Papyrus runs under **Validation → Validate model**, on every model element and stereotype application. Each error becomes a `UML wellFormedness` finding. These catch broken UML that the OntoUML rules take for granted, such as an association without ends. Warnings are left to Papyrus.

It then runs the OntoUML rules, which use the specification's rule names and messages. `rules/ontouml.ocl`, in OCL, holds the rules that read only one class's tags. `rules/ontouml.evl`, in the Epsilon Validation Language, holds the rules that need several elements: generalizations, generalization sets, associations and their ends. [docs/CONFORMANCE.md](docs/CONFORMANCE.md) lists every rule.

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
| Papyrus feature | Built by `plugin/build.sh` against the plug-ins of the installed Papyrus Desktop 7.1.0 (build 7.1.0.202511140857), with Epsilon **2.9.0.202610022019** OSGi bundles and Apache Commons Collections **3.2.2**, pinned by SHA-256 in `plugin/thirdparty.txt`. |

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

To run the Papyrus acceptance tests (AT-01 to AT-26 of the plug-in specification) in a fresh copy of Papyrus Desktop 7.1.0 with the features installed from their update site, run `plugin/test.sh`. Papyrus opens a window while they run; see [For developers](docs/PAPYRUS_PLUGIN.md#for-developers).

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

To regenerate the conformance report, see [docs/CONFORMANCE.md](docs/CONFORMANCE.md#regenerate-the-conformance-report).

Commit the declarative inputs, released profile, semantic models, and any diagram companions together when changing them. The `target/` directory is ignored.

### Status in Papyrus

The OntoUML profile has been applied in Papyrus 7.1.0 and used to stereotype classes and associations. With the OntoUML validation feature 1.0, Papyrus's own **Validate model** runs the OntoUML rules; `plugin/test.sh` checks this in Papyrus Desktop 7.1.0 against acceptance tests AT-01 to AT-15 of [docs/PAPYRUS_VALIDATION_PLUGIN.md](docs/PAPYRUS_VALIDATION_PLUGIN.md), and the optional class coloring feature 1.1 against AT-16 to AT-26. The previous Research profile was also checked by hand in Papyrus 7.1.0: applying the profile, saving the model, running native validation and reloading the result in the validator. The standalone build, generation and validation are covered by `mvn test` and `./scripts/smoke.sh`.

## Licenses and third-party notices

The project's original code uses the [MIT License](LICENSE). See [third-party notices](THIRD_PARTY_NOTICES.md)
for the dependency licenses, upstream attributions, source locations, redistribution
requirements, and the pending license of the source OntoUML profile.

The source OntoUML Profile XMI is being submitted to the Object Management Group
(OMG). Its authors intend to make it broadly usable without restrictions; the
final license and attribution terms will be recorded when available. This
expected future license is separate from this repository's MIT license.
