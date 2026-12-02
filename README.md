# OntoUML profile for Papyrus

The OntoUML stereotypes, with their validation rules, as a UML profile for Papyrus. The profile follows the MagicDraw 2026x export "2026-11-03 - OntoUML Profile.xml". Papyrus Desktop edits the diagrams and stereotype values. Eclipse UML2 and EMF save the semantic model as UML XMI. A standalone Maven command runs the Eclipse OCL and Epsilon EVL rules against the same file. The project can be edited in VS Code or Codex and is licensed under Apache 2.0. Eclipse dependencies retain their own licenses.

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
./scripts/smoke.sh
mvn -q compile exec:java "-Dexec.args=validate examples/valid.uml rules"
mvn -q compile exec:java "-Dexec.args=validate examples/invalid.uml rules"
```

`.mvn/jvm.config` silences the `sun.misc.Unsafe` warnings that Maven 3.9 prints on JDK 24 and later. It sets `--sun-misc-unsafe-memory-access=allow`. It also sets `-XX:+IgnoreUnrecognizedVMOptions`, so that JDKs older than 23, which do not know that option, still start.

The valid example exits zero. The invalid example exits nonzero and reports 16 named findings: every rule fails at least once, and each class in it is named for what it breaks. The smoke script checks both the distributed XMI and an independently generated set of files. For a model path containing spaces, quote the argument inside `exec.args`, for example `'-Dexec.args=validate "my models/model.uml" rules'`.

## Model in Papyrus

1. Download and start the standalone [Papyrus Desktop 7.1.0 package](https://download.eclipse.org/modeling/mdt/papyrus/papyrus-desktop/rcp/2025-06/7.1.0/).
2. Use **File → Open Projects from File System** and select the `examples` folder. The project holds the defined `OntoUML.profile.uml` and two sample models, `valid.uml` (a small university model) and `invalid.uml`. Work on a copy if you want to keep the fixtures unchanged.
3. To view a sample in a diagram, select its `.uml` file in Project Explorer and choose **New → Papyrus Model**. In **Init Papyrus Diagram**, use the UML architecture context and keep the suggested filename. Open the resulting Papyrus model and add a **Class Diagram** from the model root's **New Diagram** menu.
4. To apply the profile to a new model, select its UML root in Model Explorer. In **Properties → Profile**, use **Apply profile from workspace** and choose `OntoUML.profile.uml`. Select a class or association and apply one of the stereotypes offered in the same tab. Abstract stereotypes such as `Sortal` are not offered. [Papyrus profile guide](https://eclipse.dev/papyrus/resources/PapyrusUserGuideSeries_AboutUMLProfile_v1.0.0_d20120606.pdf#page=25)
5. Set the tags of each class stereotype. `restrictedTo` starts empty and must hold at least one ontological nature, for example `FUNCTIONAL_COMPLEX` for a «kind» of person. Save the model and pass its `.uml` file to the Maven validator.

For Papyrus's native checks, right-click the model root and use **Validation → Validate model**, then review the **Model Validation** view. Run the OntoUML rules with Maven. Keep the model and its profile together with their relative paths intact. Keep Papyrus diagram companion files when sharing the editable layout. The XMI uses Eclipse UML2's UML namespace and dynamic stereotype applications. Import of the semantic model in another UML tool depends on its support for that representation.

## The profile

`profile/ontouml.properties` declares the profile: name and URI, the `OntologicalNature` enumeration, and the stereotypes with their parents, extensions and tags. Abstract stereotypes, shown in italics below, cannot be applied. They exist to organize the hierarchy and to give the rules their contexts. Only the three roots extend a UML metaclass; every other stereotype inherits its root's extension.

**Class stereotypes** extend Class through *OntoUMLClass*, which carries the tags:

| Tag | Type | Default |
| --- | --- | --- |
| `restrictedTo` | `OntologicalNature [1..*]`: FUNCTIONAL_COMPLEX, COLLECTIVE, QUANTITY, RELATOR, INTRINSIC_MODE, EXTRINSIC_MODE, QUALITY, EVENT, SITUATION, TYPE, ABSTRACT | none |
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

The validator loads the saved model, resolves cross-references, and requires the defined OntoUML profile on its root package. It runs two rule files, using the rule names and messages of the export:

- `rules/ontouml.ocl` is a Complete OCL document over the profile's Ecore definition. It holds the rules that read only one class's tags: `nonTypeClassesHaveOrderOneAndPowertypeFalse`, `exclusiveTypeNatureImpliesHighOrderOrOrderless`, `mixedTypeNatureImpliesOrderless`, `mixedTypeNatureImpliesIsPowertypeFalse` and `typeOrderedAndRestrictedToType`. A `-- message <rule>: <text>` comment gives each rule's message. In Ecore, `order` is an integer, so `*` is written `-1`.
- `rules/ontouml.evl` holds the rules that need several elements: `classesMustHaveExactlyOneStereotype`, `orderCompatibleSpecialization`, `restrictionCompatibleSpecialization`, `sortalMustSpecializeUltimateSortal`, `cantSpecializeMoreThanOneUltimateSortal`, `rigidSortalCantSpecializeAntiRigid`, `ultimateSortalCantSpecializeAnotherSortal`, `antiRigidSortalCannotSpecializeAbstractOrEvent` and `antiRigidNonSortalCannotSpecializeAbstractOrEvent`. The model is registered as `OntoUML`, and the rules reach UML generalizations through each stereotype application's `base_Class`. [Epsilon Validation Language reference](https://eclipse.dev/epsilon/doc/evl/)

Where the rules depart from the export:

- `sortalMustSpecializeUltimateSortal` looks for the ultimate sortal among all ancestors. The export's OCL looks only at parents and grandparents, so it rejects a «role» three levels below its «kind».
- `exclusiveTypeNatureImpliesHighOrderOrOrderless` ignores classes whose `restrictedTo` is empty. In the export, an empty `restrictedTo` satisfies "all natures are TYPE", so a freshly applied «kind» would fail it.
- `restrictedToNotEmpty` is added. It enforces the `[1..*]` multiplicity of `restrictedTo`, which Papyrus does not enforce when a stereotype is applied.
- `cantSpecializeMoreThanOneUltimateSortal` has no message in the export, so it has one written here.

Commit the declarative inputs, released profile, semantic models, and any diagram companions together when changing them. The `target/` directory is ignored.

## Status in Papyrus

The previous Research profile was checked by hand in Papyrus 7.1.0. That check covered applying the profile, saving the model, running native validation and reloading the result in the validator. The OntoUML profile has not yet been opened in Papyrus. Its files are produced with the same UML2 version and APIs, but abstract stereotypes and multi-valued enumeration tags are new here. The standalone build, generation and validation are covered by `./scripts/smoke.sh`.
