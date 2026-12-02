# Research UML profile

A starter modeling environment for UML class diagrams. Papyrus Desktop edits the diagrams and stereotype values. Eclipse UML2 and EMF save the semantic model as UML XMI. A standalone Maven command runs the Eclipse OCL and Epsilon EVL rules against the same file. The project can be edited in VS Code or Codex and is licensed under Apache 2.0. Eclipse dependencies retain their own licenses.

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

The valid example exits zero. The invalid example exits nonzero and reports four named findings. The smoke script checks both the distributed XMI and an independently generated set of files. For a model path containing spaces, quote the argument inside `exec.args`, for example `'-Dexec.args=validate "my study/model.uml" rules'`.

## Model in Papyrus

1. Download and start the standalone [Papyrus Desktop 7.1.0 package](https://download.eclipse.org/modeling/mdt/papyrus/papyrus-desktop/rcp/2025-06/7.1.0/).
2. Use **File → Open Projects from File System** and select the `examples` folder. Open **valid** in Project Explorer to view the supplied **Study Class Diagram**. The project includes the defined `Research.profile.uml` and two sample models. Work on a copy if you want to preserve the fixtures.
3. For a raw UML file, select it in Project Explorer and choose **New → Papyrus Model**. In **Init Papyrus Diagram**, use the UML architecture context and keep the suggested filename. Open the resulting Papyrus model. For a new diagram, use the model root's **New Diagram** menu and choose **Class Diagram**.
4. To apply the profile to a new model, select its UML root in Model Explorer. In **Properties → Profile**, use **Apply profile from workspace** and choose `Research.profile.uml`. Select a model element and use the same tab to apply an applicable stereotype and edit its tagged values. [Papyrus profile guide](https://eclipse.dev/papyrus/resources/PapyrusUserGuideSeries_AboutUMLProfile_v1.0.0_d20120606.pdf#page=25)
5. Select `StudyArms` in the valid model to inspect its member generalizations and the UML **Is Disjoint** and **Is Covering** properties. Save the model and pass its `.uml` file to the Maven validator.

For Papyrus's native checks, right-click the model root and use **Validation → Validate model**, then review the **Model Validation** view. Run the project’s custom OCL and EVL rules with Maven. Keep the model and its profile together with their relative paths intact. Keep Papyrus diagram companion files when sharing the editable layout. The XMI uses Eclipse UML2's UML namespace and dynamic stereotype applications. Import of the semantic model in another UML tool depends on its support for that representation.

## Develop the profile and constraints

| Stereotype | UML base or parent | Tagged values |
| --- | --- | --- |
| `Subject` | Extends Class | `registryId: String`, `priority: Integer` |
| `ReviewedSubject` | Specializes Subject | `evidenceLevel: EvidenceLevel` (Preliminary or Reviewed), plus inherited values |
| `TraceLink` | Extends Association | `verified: Boolean` |
| `Partition` | Extends GeneralizationSet | `rationale: String` |

`profile/research.properties` defines the stereotypes, inheritance, enumerations, and optional single-valued tags. The Java generator loads the UML metamodel and primitive types, builds the profile, calls `Profile.define()`, and writes the profile and its matching examples to the output directory:

```bash
mvn -q compile exec:java "-Dexec.args=generate profile/research.properties target/demo"
```

To build just the profile, including after changing the domain vocabulary:

```bash
mvn -q compile exec:java "-Dexec.args=build-profile profile/research.properties target/Research.profile.uml"
```

The sample generator expects the vocabulary in the table. If you change that vocabulary, update `Examples.java` and the rule contexts as needed. Generated UML2 definitions carry fragment IDs that models reference. Treat the distributed profile file as a versioned artifact and preserve it for existing models. For a breaking change, assign a new profile URI and migrate existing models deliberately.

- `rules/subject-priority.ocl` is an invariant body evaluated in the dynamic Ecore `Subject` context, including `ReviewedSubject`. The runner binds the context and diagnostic name.
- `rules/research.evl` contains the registry ID, verified trace, and partition checks. The partition check requires disjointness, completeness (`isCovering`), and at least two member generalizations. It enforces the declared modeling policy. It has no population of instances against which to prove completeness.
- The validator loads the saved model, resolves cross-references, and requires a defined Research profile on its root package. The sample constraints apply to elements with the corresponding stereotype. [Epsilon Validation Language reference](https://eclipse.dev/epsilon/doc/evl/)

Commit the declarative inputs, released profile, semantic models, and any diagram companions together when changing them. The `target/` directory is ignored.

## Verified workflow

On Linux with the standalone Papyrus 7.1.0 archive, the Research profile was applied to a fresh model using the **Profile applications** control. Papyrus saved a relative reference to the profile. The shipped diagram was created in Papyrus from the valid fixture. The editor displayed the applied stereotypes, and the `StudyArms` properties showed both generalization-set flags checked. Papyrus native validation produced an empty findings view. The standalone validator reloaded the Papyrus-saved XMI.
