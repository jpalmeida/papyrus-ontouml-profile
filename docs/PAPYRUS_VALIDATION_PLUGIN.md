# Specification: OntoUML validation and coloring plug-in for Papyrus

Status: proposed; this document specifies future work. It does not describe an
implemented plug-in. Baseline: Papyrus Desktop 7.1.0 and the profile and rules
distributed in this repository. Date: 2026-12-02.

## 1. Purpose and scope

The plug-in shall run the repository's OntoUML constraints when a modeler invokes
Papyrus's existing **Validation → Validate model** action. Findings shall appear
as normal validation markers in the **Problems** view and Papyrus's **Model
Validation** view, with navigation to the affected UML elements and the existing
model and diagram decorations where those elements are represented.

The plug-in and command-line validator shall share the same OCL and EVL rule
sources and effective tag semantics. Installing the plug-in shall not require
modelers to install Maven, run shell commands, or save a model before checking it.

The first release shall support manual model and subtree validation. Live
validation after every edit, save prevention, automatic repairs, quick fixes,
new modeling palettes, and changes to the specification's rules are outside its
scope. Installing the plug-in shall not change how ordinary UML models validate.

The first release shall also provide an optional, non-normative OntoUML class
coloring scheme. Coloring shall update as the model is edited, independently of
manual validation, and shall always use effective `restrictedTo` values.

For rule coverage and deliberate departures from the OntoUML specification, see
[CONFORMANCE.md](CONFORMANCE.md) and [conformance.html](conformance.html). This
plug-in specification defines integration behavior; it does not redefine those
rules or reproduce their inventory.

## 2. User-visible behavior

1. The modeler installs the OntoUML validation feature into a supported Papyrus
   installation, applies the compatible OntoUML profile, and edits a model.
2. **Validate model** runs the existing UML checks and the enabled OntoUML checks
   against the current editor state, including unsaved changes made in that
   editor (section 5.5).
3. Each OntoUML violation produces a problem with its rule name, message, severity,
   affected element, and model file. A finding such as
   `restrictionCompatibleSpecialization` identifies the relevant generalization.
   Problems are reported for elements of the model or subtree being validated.
   Referenced models are read to evaluate those elements; their own violations
   are reported when they are validated (section 5.2).
4. Activating a problem navigates to its semantic element; an available diagram
   representation can be revealed using Papyrus's existing navigation behavior.
   A diagram is not required to report or navigate to a semantic problem.
5. After correcting a model and validating again, obsolete OntoUML markers in the
   completed validation scope disappear. Unrelated validation markers remain.
6. The modeler can enable **OntoUML coloring** for a Papyrus model and use
   **Apply colors to existing diagrams** to reconcile its existing class shapes.
   While enabled, the scheme controls OntoUML class fills and updates them without
   running validation. Coloring is disabled by default; the setting is stored in
   the model's notation file so it applies consistently to its diagrams (section 6.3).

OntoUML constraints shall appear under an **OntoUML** category in the framework's
constraint-selection controls. They shall be enabled by default. Disabling a
constraint suppresses its findings; it shall not change effective tag values or
the meaning of another constraint. Existing rule violations are errors unless
the rule inventory (section 4.1) explicitly assigns another severity.

Validation shall not change model contents, save files, make a clean editor
dirty, add undo entries, or clear an existing dirty state.

## 3. Integration with Papyrus

### 3.1 Existing validation pipeline

Inspection of the sources bundled with the installed Papyrus 7.1.0 confirms this
integration path:

```text
Existing Validate action
  → Papyrus UML diagnostician
  → native UML validation and EMF Validation constraint providers
  → diagnostics associated with original UML elements
  → Papyrus marker creation and validation views
```

The installed implementation includes `AbstractValidateCommand`,
`EValidatorAdapter`, and a UML-specific diagnostician that also visits stereotype
applications and maps their diagnostic targets to their base UML elements.
These classes explain the integration path; their internal implementations
shall not become dependencies of the new plug-in.

The same sources (`AbstractCommandHandler`, `AbstractValidateCommand`,
`ValidationTool`, `ValidationRegistry`) establish the following behavior of the
existing action. The rest of this specification relies on it, and the release
tests shall confirm it against the pinned build:

- **Non-dirtying.** The handler executes the validate command directly, not
  through the editing domain's command stack, and the command is declared
  `INonDirtying`. Validation itself adds no undo entry and leaves the dirty
  state unchanged.
- **Read transaction.** Diagnosis runs in a forked progress context that shares
  the editor's transaction (`createPrivilegedRunnableWithProgress`), so the
  model cannot change while the diagnostician runs, and the UI thread is not
  blocked.
- **Markers.** After diagnosis, Papyrus deletes the problem markers that refer to
  elements contained in the selected element, then creates markers for the new
  diagnostics against the validation resource of the selected element. It does
  not clear markers that belong to other files.
- **Cancellation.** When the modeler cancels, the diagnosis returns no result;
  Papyrus then leaves all existing markers unchanged and shows no message.
- **Failures.** An exception that escapes to the command is written to the error
  log and is not otherwise shown.
- **Hooks.** Validation hooks receive only the selected element: no progress
  monitor and no outcome. The *before* hook runs on the diagnosis thread before
  the diagnostician. The *after* hook runs only after markers have been created,
  so it does not run when validation is cancelled or fails.

### 3.2 Constraint contribution

The adapter shall contribute batch constraints through
`org.eclipse.emf.validation.constraintProviders`, with stable identifiers,
descriptions, messages, target types, and an OntoUML category. Java constraint
adapters shall call the shared engine, which evaluates the existing OCL and EVL
sources. Registering a Java adapter does not imply translating the rule into Java.

Applicability shall be checked against a supported profile identity and the
owning model, not merely a package or stereotype named `OntoUML`. The provider
shall cover both UML-element rules and stereotype-application rules, including
rules that detect a missing stereotype.

Constraint target types shall be UML metaclasses. A model's OntoUML profile
definition is a dynamic package loaded with that model's copy of the profile; it
is not registered globally, so a statically declared target cannot name its
stereotypes. Rules whose context is a UML metaclass (Class, Generalization,
GeneralizationSet) shall target it directly. Rules whose context is a stereotype
shall target the stereotype's base metaclass: Class for the `OntoUMLClass`
hierarchy, Association for the `OntoUMLAssociation` hierarchy, and Property for
the `OntoUMLProperty` hierarchy. Papyrus's diagnostician also visits stereotype
applications; the constraints shall not match those objects, so each rule reports
a finding once, against the base element. The integration spike shall confirm
both points in the target Papyrus.

The adapter shall preserve native UML checks and other providers. It shall not
replace the global UML validator or create a separate Validate command. Papyrus
shall retain responsibility for normal diagnostic-to-marker conversion.

Each rule shall have its own framework descriptor so that it can be selected
individually. Descriptors shall be generated from, or checked against, the rule
inventory (section 4.1) to prevent the plug-in's rules drifting from the CLI.

### 3.3 Validation session

A validation session shall capture one consistent model state, calculate
effective values once, and evaluate each enabled rule at most once for each
applicable element. Per-element framework callbacks shall reuse that session's
results rather than rerun the entire EVL module.

The session shall read which OntoUML constraints are enabled when it starts.
Disabled OCL invariants shall not be evaluated, and disabled EVL constraints
shall be removed from the module before it executes, because an EVL module
otherwise runs every constraint it contains. A change to the selection during a
run takes effect at the next validation.

Session state shall be scoped to one validation invocation and editing domain.
There shall be at most one session per editing domain, and nothing shall hold a
session in a way that keeps its editing domain or resources alive. Parsed rule
caches, if introduced, shall not retain model instances or share mutable
OCL/Epsilon evaluation contexts between concurrent runs.

Papyrus exposes `org.eclipse.papyrus.infra.services.validation.validationHooks`
with before/after callbacks. The *before* hook may start a session: it runs on
the diagnosis thread, inside the editor's read transaction. Hooks run for every
validation, so the OntoUML hook shall return immediately for a model without a
supported OntoUML profile. The *after* hook shall not be the only cleanup,
because it does not run when validation is cancelled or fails (section 3.1). A
session shall be released, at the latest, when the *after* hook runs, when the
next validation in the same editing domain starts, or when the editing domain is
disposed, whichever comes first.

An implementation spike shall establish how constraint callbacks find the
session of the validation they belong to, and whether a supported signal allows
a session to be released as soon as a run is cancelled. Hooks alone do not
contribute diagnostics. Any additional diagnostician integration must use
supported APIs and retain the existing UML and marker pipeline.

## 4. Shared engine and findings

The existing `Validation.run(Resource, Path)` combines default processing, native
UML checks, OCL/EVL execution, and string formatting. Implementation shall extract
a shared engine with structured results and separate host adapters.

| Component | Responsibility |
| --- | --- |
| Shared engine | Profile compatibility, model scope, effective values, rule evaluation, structured OntoUML findings |
| CLI adapter | Load saved resources, invoke standalone UML checks, format findings, preserve exit behavior |
| Papyrus adapter | Capture editor state, manage sessions, apply constraint enablement, convert findings to native diagnostics |
| Color calculator | Map effective natures and ultimate-sortal status to an optional RGB fill, without Eclipse UI dependencies |
| Papyrus coloring adapter | Observe relevant edits and synchronize class-shape fills in the model's diagrams |

Native UML validation shall remain part of the CLI's overall validation, but
the Papyrus adapter shall not call that standalone UML phase again. It must also
avoid recursive invocation of its own registered constraints.

Each structured finding shall provide:

| Field | Required meaning |
| --- | --- |
| Rule ID | Stable identity matching the shared rule inventory |
| Severity | Error, warning, or information |
| Message | Human-readable rule message, preserving current meaning |
| Primary target | Original semantic element that owns the problem |
| Related elements | Other participants needed to explain the failure |
| Location | Resource URI and element URI/fragment where available |
| Engine | OCL or EVL, for CLI compatibility and troubleshooting |

Formatted labels shall not serve as element identities. Two unnamed associations
or two classes with the same name must remain distinguishable. Findings produced
against a snapshot shall be mapped back to original elements before publication.

The CLI's current command syntax, text format, and exit-status contract shall
remain compatible. The CLI continues to report findings in referenced models as
well as in the model it is given; the plug-in publishes only findings in the
validated model (section 5.2). When all rules are enabled, the plug-in's findings
for a saved model shall therefore equal the CLI's OntoUML findings whose primary
target is in that model, compared by rule ID and target irrespective of ordering.

### 4.1 Rule inventory

The engine, the plug-in's constraint descriptors, and the parity tests shall
take rule identities from one machine-readable rule inventory kept with the rule
files. No such inventory exists yet: messages are kept as `-- message` comments
in `rules/ontouml.ocl`, which the validator extracts with a regular expression,
and inline in `rules/ontouml.evl`, and neither file records severity or target
types. For each rule, the inventory shall record:

| Field | Meaning |
| --- | --- |
| Rule ID | The invariant or constraint name, unique across both rule files |
| Engine and source | OCL or EVL, and the rule file |
| Context | The stereotype or UML metaclass the rule is written for |
| Target metaclass | The UML metaclass its framework descriptor targets (section 3.2) |
| Severity | Error unless the inventory states otherwise |
| Message and description | The user-facing message and the descriptor's description |

A build check shall fail when the inventory and the rule files disagree: a rule
missing from either, a duplicated ID, or a message that differs. The rule names
in the current files are already unique across both engines and can serve as
rule IDs unchanged.

## 5. Model state, scope, and effective tags

### 5.1 Read-only evaluation

The rules expect defaults and inherited natures to be present in the model they
read; the CLI writes them into its loaded copy, which it never saves
(`Validation.applyTagDefaults` and `applyTagInheritance`). The plug-in shall
never write them into the editor's model. The baseline design therefore
evaluates a snapshot of the selected semantic model resources, captured under
the editor's transactional read access. It shall
maintain original-to-copy and copy-to-original mappings for every copied element,
including stereotype applications, association ends, and generalizations.

The snapshot shall preserve the semantic cross-reference graph and compatible
dynamic profile definitions. References to immutable metamodels and libraries may
be shared only where the engine cannot modify or dispose of them. The snapshot
shall use a private resource set and preserve source location information without
replacing resources in Papyrus's resource set.

Default filling, inheritance, and Epsilon model disposal shall affect only
engine-owned state. They shall never modify, unload, remove adapters from, or
dispose of editor-owned resources. No temporary save-and-reload of the editor's
model is permitted.

Papyrus runs diagnosis inside the editor's read transaction (section 3.1), so the
model cannot change while a snapshot taken there is evaluated. If a snapshot is
taken or evaluated outside that transaction and the source model changes before
publication, the plug-in shall discard the results. It shall not publish
snapshot findings as current results for a different editor state.

The spike may choose an alternative to the snapshot: evaluate the editor's model
in place, read-only, with every rule obtaining effective natures from the shared
resolver (section 5.4) instead of stored tags. The EVL rules already read natures
through their `natures()` operation; the OCL invariants read `restrictedTo`
directly and would need an equivalent operation supplied by the engine. If this
alternative is chosen, the CLI shall use the same mechanism, so that both hosts
evaluate identical rules. The mapping requirements of this section then no longer
apply; the requirement that nothing writes to editor-owned resources still does.

### 5.2 Resource and selection scope

The engine reads more than the plug-in publishes. The *evaluation scope* is the
root model and the transitive closure of referenced model resources supported by
the shared engine: resources applying the same compatible OntoUML profile
definition or containing its stereotype applications. Cycles shall not cause
repeated evaluation. The evaluation scope is the same for **Validate model** and
**Validate subtree**.

Profile definitions, Ecore definitions, UML metamodels, libraries without OntoUML
applications, and unrelated models merely loaded in the editing domain shall
not become OntoUML validation targets. Cross-file parents and association types
shall still be available for evaluating the selected model's rules.

The *publication scope* is the semantic containment tree of the element the
modeler validated: the root model for **Validate model**, the selected element
for **Validate subtree**. A finding is published only when its primary target
belongs to the publication scope; a stereotype application belongs to it when
its base UML element does. Referenced models are read to evaluate the validated
elements, for example to supply a cross-file parent's natures or an association
end's type, but their own violations are not published. They appear when the
modeler validates those models. This matches Papyrus's marker handling (section
3.1), which clears and creates markers only for the validated element's
containment tree, so no published finding can leave a marker that a later
validation would not clear.

Controlled sub-models, which store parts of the validated model in separate
files, belong to the publication scope when they are contained in the validated
element. The spike shall confirm that Papyrus creates and clears their markers.

Missing resources, unresolved references needed for evaluation, and incompatible
profile definitions shall produce an explicit validation execution failure,
identifying the affected resource. They shall not become a successful validation
or a misleading OntoUML rule violation.

Multiple physical profile copies with the same namespace shall not be assumed
interchangeable. The first release shall either establish their compatibility
and normalize them in the snapshot, or report the combination as unsupported.
It shall not silently skip a referenced model or mix incompatible dynamic types.

### 5.3 Defaults and inheritance

The current profile stores `restrictedTo` as `[0..*]`. This is intentional:
an empty stored value requests the defaults or inheritance described in
[CONFORMANCE.md](CONFORMANCE.md). The effective value must still be nonempty.
The earlier `[1..*]` storage discrepancy is already resolved in the repository
and is not an open design decision for this plug-in.

The engine shall preserve explicit values, fill ultimate-sortals' defaults
across all selected resources, and then fill inherited values from the unique
ultimate sortal ancestor. It shall read the annotations already recorded in the
profile rather than introduce a second table of default natures.

`restrictedToNotEmpty` shall report an effective value that remains empty. It
shall remain enabled by default and selectable like other constraints. Default
values calculated during validation shall not appear as stored values in the
Properties view and shall not be persisted automatically.

Older profiles retaining mandatory stored values shall not be silently altered
or have their native UML diagnostics suppressed. The compatibility check shall
explain any required profile update; migration is a separate operation.

### 5.4 Shared effective-nature resolver

Validation and coloring shall share a read-only resolver for effective
`restrictedTo`, including explicit values, annotated stereotype defaults, and
inheritance from the unique ultimate sortal ancestor. Coloring shall never use
the stored tag alone or maintain a second implementation of these semantics.
The validation engine may materialize the resolver's results in its private
snapshot for rule evaluation; neither consumer shall write derived values into
the editor's semantic model.

The resolver shall support unsaved edits in the editing domain it serves (section
5.5) and cross-resource ancestors, handle cycles without unbounded recursion, and
distinguish an effective empty set from an execution failure such as an
unresolved required resource. Constraint enablement shall not affect resolution
or coloring. Coloring shall not invoke the validation pipeline, evaluate OCL/EVL
rules, or create validation markers.

### 5.5 Unsaved edits and editing domains

Each Papyrus editor has its own model set and editing domain, with its own loaded
copy of every resource it reads. In this specification, *unsaved edits* are
changes in the editing domain of the editor that validates or colors the model:
changes to the edited model, to its controlled sub-models, and to referenced
resources loaded and modified in that same editor. Validation and coloring read
those resources as they stand in that editing domain.

Changes made in another editor are not visible until they are saved and this
editor reloads the affected resource through Papyrus's normal handling of
changed files. The plug-in shall not synchronize editing domains or read another
editor's unsaved state.

## 6. Optional OntoUML class coloring

### 6.1 Applicability and palette

The scheme shall apply only to UML Classes decorated with a class stereotype
from the supported OntoUML profile's `OntoUMLClass` hierarchy. Other classes and
all other diagram elements shall retain their current fills. Profile identity
and compatibility checks shall be shared with validation.

Ultimate-sortal status shall be determined by stereotype conformance to
`UltimateSortal`, including transitive inheritance, rather than by a separate
list of concrete stereotype names. Ultimate sortals shall use main tones; all
other OntoUML classes shall use light tones. The palette shall be defined once
as immutable RGB data:

| Effective ontological nature | Main RGB (hex) | Light RGB (hex) |
| --- | --- | --- |
| FUNCTIONAL_COMPLEX | (255, 153, 163) `#FF99A3` | (255, 218, 221) `#FFDADD` |
| COLLECTIVE | (255, 153, 163) `#FF99A3` | (255, 218, 221) `#FFDADD` |
| QUANTITY | (255, 153, 163) `#FF99A3` | (255, 218, 221) `#FFDADD` |
| INTRINSIC_MODE | (112, 215, 255) `#70D7FF` | (192, 237, 255) `#C0EDFF` |
| QUALITY | (112, 215, 255) `#70D7FF` | (192, 237, 255) `#C0EDFF` |
| EXTRINSIC_MODE | (112, 215, 255) `#70D7FF` | (192, 237, 255) `#C0EDFF` |
| RELATOR | (153, 255, 153) `#99FF99` | (211, 255, 211) `#D3FFD3` |
| EVENT | (255, 255, 128) `#FFFF80` | (255, 255, 204) `#FFFFCC` |
| SITUATION | (255, 191, 128) `#FFBF80` | (255, 229, 204) `#FFE5CC` |
| TYPE | (166, 166, 255) `#A6A6FF` | (218, 218, 255) `#DADAFF` |
| ABSTRACT | (255, 255, 255) `#FFFFFF` | (255, 255, 255) `#FFFFFF` |

Gray is (224, 224, 224), `#E0E0E0`.

### 6.2 Fill calculation

The color calculator shall return either an RGB value or no paint instruction:

1. If the class has no supported OntoUML class stereotype, return no paint
   instruction and leave its fill unchanged.
2. Resolve its effective `restrictedTo` using section 5.4. If that set is empty,
   return gray.
3. Map every effective nature to its main tone for an ultimate sortal, or to its
   light tone otherwise, and collect the distinct resulting RGB values.
4. If exactly one distinct color remains, return that color; otherwise return gray.

Multiple natures do not necessarily imply gray. A category restricted to
FUNCTIONAL_COMPLEX and COLLECTIVE shall be light pink; a mixin restricted to
FUNCTIONAL_COMPLEX and RELATOR shall be gray. A kind with an empty stored tag
shall be main pink through its default, and a role inheriting FUNCTIONAL_COMPLEX
from that kind shall be light pink. ABSTRACT shall be white in either tone.

An invalid model with multiple OntoUML class stereotypes shall be colored gray
without arbitrarily selecting a stereotype; validation remains responsible for
reporting the violation. A resolution or compatibility failure shall leave the
affected fills unchanged and report the coloring failure through normal Papyrus
status/error reporting, rather than present gray as a successfully resolved result.

### 6.3 Updates, diagram scope, and persistence

While coloring is enabled, the adapter shall recompute affected fills after:

- Application, removal, or replacement of an OntoUML class stereotype.
- Changes to a class stereotype application's `restrictedTo`.
- Creation, removal, or retargeting of a generalization, including changes to
  ancestor paths that supply inherited natures.
- Relevant stereotype or nature changes on ancestors, including ancestors in
  referenced resources edited in the same editing domain (section 5.5),
  propagating to affected descendants.
- Reloading of a referenced resource whose classes supply inherited natures.
- Addition of a class shape, reassignment of its semantic element, or loading of
  diagram notation, including reopening an existing model.

Enabling coloring shall reconcile existing diagrams. All class shapes of an
affected class in the enabled model's loaded notation resources shall receive
the same computed fill, including shapes in closed diagram tabs. Diagrams not
yet loaded shall be reconciled when their notation is loaded. The explicit
**Apply colors to existing diagrams** command shall load and reconcile the
enabled model's diagram notation, without scanning unrelated workspace models.
References to external ancestors shall be read for resolution without enabling
coloring or changing diagrams in those ancestors' owning models.

The initial implementation shall update GMF notation fill styles through the
transactional editing domain. For edits, a pre-commit listener shall return a
trigger command so the fill changes participate in the initiating transaction
and its undo/redo. It shall not directly mutate notation in a read-only callback.
Undo/redo of an edit shall restore consistent semantic and notation state without
producing additional independent undo entries.

Enabling coloring and **Apply colors to existing diagrams** are modeler actions:
each shall execute as one undoable command whose undo restores the previous
fills and setting. Reconciliation when notation is loaded, including when a model
is opened, shall write through the editing domain without creating an entry the
modeler can undo, because undoing it would leave fills inconsistent with the
scheme. Opening a model whose saved fills already match the scheme shall write
nothing and leave the editor clean. When loading finds out-of-date fills, for
example because a referenced ancestor changed after the model was saved, the
reconciliation marks the notation dirty and the status line reports that colors
were updated.

The enablement setting shall be stored in the root model's notation resource
(the `.notation` file beside its `.uml` file). It thus travels with the model's
diagrams when the model is shared, and it applies to all notation resources of
that model, including those of controlled sub-models. It shall not be stored in
the semantic model, in workspace or Eclipse preferences, or in Papyrus's editor
layout files. Changing it marks the notation dirty and persists through normal
Save. The exact representation, such as an annotation or a Papyrus named style,
shall be fixed during the spike.

Writes shall be limited to changed fills and the appearance settings necessary
to render them as solid colors. Integration shall ensure that CSS overrides and
gradients do not mask the palette; labels, compartments, borders, fonts, and
unrelated styling shall remain unchanged. Notifications caused by coloring
shall not cause repaint loops. Listeners and dependency caches shall be scoped
to the editing domain and released when it closes.

Coloring may mark changed notation dirty and shall persist through normal Save;
it shall not save automatically or change stored semantic tags. Read-only
notation shall not be modified, and skipped diagrams shall be identified to the
modeler. Validation itself shall remain read-only even when coloring is enabled.

Disabling coloring shall stop automatic updates and retain existing fills.
Removing the last OntoUML class stereotype shall likewise leave the current fill
unchanged. Restoring previous manual fills is outside the first release's scope.
While enabled, subsequent reconciliation shall replace manual fill overrides on
OntoUML class shapes with the computed scheme color.

## 7. Diagnostics, markers, and execution failures

The primary diagnostic data object shall be the original UML element. A
stereotype application's finding shall normally target its base class,
association, or property. Generalization findings shall target the
generalization, with its general and specific classifiers available as related
elements.

Diagnostic sources/codes shall retain stable rule identities. Repeated
validation shall not accumulate duplicates. Successful revalidation shall clear
obsolete OntoUML findings only within the completed publication scope, while
preserving UML diagnostics and findings from other providers.

Because findings are published only for the publication scope (section 5.2),
every finding refers to an element of the validated model, and Papyrus's marker
pipeline creates and clears its marker. The plug-in shall not create or delete
markers itself.

An execution failure shall publish no OntoUML rule findings from that run. The
failures are an unsupported or incompatible profile, a missing resource or
unresolved reference needed for evaluation, a syntax error in a shipped rule, and
an engine exception. Instead of rule findings, the plug-in shall report exactly
one execution-failure diagnostic on the validated element, with a code distinct
from every rule ID. Its message shall identify the failing operation, rule, or
resource without presenting a stack trace as a model error; technical details go
to the Eclipse error log. Papyrus replaces the markers of the validated tree
after every completed diagnosis, so previous OntoUML markers are then replaced by
that diagnostic, and the run is never presented as a clean result.

Constraint adapters shall not let engine exceptions escape. The validation
framework may disable a constraint that throws, and Papyrus would only log the
failure (section 3.1).

Cancellation is handled by Papyrus: it leaves every existing marker unchanged and
shows no message, and the plug-in cannot publish anything for a cancelled run.
The documentation shall state that, after cancellation, markers reflect the last
completed validation. If the spike finds a supported cancellation signal, the
plug-in should also report the cancellation in the status line.

Validation shall offer progress and cancellation. Snapshot creation and result
publication shall follow Papyrus's editing-domain and workspace access rules.
Expensive evaluation shall not unnecessarily block the UI thread. Sessions shall
release their private resources and references to editor objects no later than
section 3.3 requires.

## 8. Packaging and compatibility

The implementation shall provide these logical deliverables; exact bundle IDs
will be assigned during implementation:

- A reusable validation-core OSGi bundle containing the shared engine, the
  OCL/EVL resources, and the rule inventory, with no Eclipse UI dependency.
- The rule inventory's consistency check (section 4.1), run by both the CLI
  build and the plug-in build.
- A Papyrus adapter bundle containing constraint descriptors, session integration,
  profile applicability checks, and diagnostic conversion.
- A coloring adapter, with a UI-independent color calculator and access to the
  shared effective-nature resolver, packaged so coloring can be disabled without
  affecting validation.
- An installable Eclipse feature and p2 update site with the required runtime
  dependencies and licensing notices.
- A pinned target platform and reproducible plug-in build, using PDE/Tycho or an
  equivalent Eclipse bundle build alongside the existing CLI build.

The initial supported target shall be Papyrus Desktop 7.1.0 with its Java 21
runtime. UML2 and OCL bundles shall resolve against that target; the distribution
shall not install conflicting private copies of Papyrus's UML2 or EMF packages.
The existing Classic Ecore OCL rules shall retain their binding: this work does
not imply migrating them to OCL Pivot.

Papyrus Desktop 7.1.0 includes no Epsilon bundles. The feature shall provide the
Epsilon bundles the engine needs, namely the EVL engine and its EMF driver with
their dependencies, together with their EPL-2.0 notices. It shall coexist with
an Epsilon installation that the modeler adds separately.

Rules shall be loaded from bundle resources, not a repository-relative filesystem
path. The engine shall accept resource streams or URIs so the CLI can continue
using its rules directory. The feature shall identify its rule-set version and
supported profile versions. A profile name alone is insufficient to establish
compatibility; namespace URI and the required structure/annotations must match.

The existing workspace-copy profile workflow shall remain supported. Bundling
and registering an installable profile may be added later; the validation feature
shall not silently reapply or replace a model's profile.

## 9. Verification and release acceptance

Unit tests shall cover structured findings, snapshot-to-original mapping (or
resolver-aware evaluation, if chosen), effective values, evaluation and
publication scope, rule enablement, and compatibility failures. The rule
inventory check shall run in every build. Existing CLI regressions and the smoke
test shall remain passing. Plug-in integration tests shall run in the pinned
Papyrus target and exercise the real Validate action and marker pipeline, not
only direct engine invocation. They shall also confirm the Papyrus behavior that
section 3.1 relies on.

Coloring unit tests shall cover every palette entry in both tones, effective
defaults and inheritance, empty sets, same-color and different-color nature
combinations, stereotype conformance, and unsupported or ambiguous stereotypes.
Papyrus integration tests shall check actual rendered fills and saved notation,
including CSS/gradient interaction, rather than only calculator results.

| ID | Scenario | Required result |
| --- | --- | --- |
| AT-01 | Validate the distributed valid model | No OntoUML errors and no new native multiplicity error for an implicit nature |
| AT-02 | Validate the distributed invalid model | Same OntoUML rule/target findings as the CLI for targets in the model, with all rules enabled; native UML findings are not duplicated by the adapter |
| AT-03 | Introduce a violation without saving | Validate reports the unsaved violation; on-disk files remain unchanged |
| AT-04 | Correct that violation without saving and revalidate | Its marker disappears; no duplicate or stale marker remains |
| AT-05 | Activate class, association, property, and generalization problems | Navigation identifies the correct original element, including unnamed elements |
| AT-06 | Validate a model with no OntoUML profile | Native UML validation behaves normally; no OntoUML setup error or finding is added |
| AT-07 | Disable one OntoUML constraint | Only its findings are suppressed and the rule is not evaluated; other constraints and effective values remain unchanged |
| AT-08 | Use an external ultimate sortal with an empty or explicit nature | Inheritance and compatibility checks agree with the CLI, including unsaved edits to the referenced model in the same editor; edits in another editor are seen only after they are saved and reloaded |
| AT-09 | Use transitive and cyclic model references, with violations in a referenced model | Findings in the validated model are produced once; violations in referenced models produce no markers; unrelated loaded models and metamodels are excluded |
| AT-10 | Validate a subtree with external dependencies | Dependencies are read, but markers outside the subtree remain untouched |
| AT-11 | Cancel validation; separately, trigger a rule-engine failure | Cancellation leaves all previous markers unchanged; the failure publishes one execution-failure diagnostic and no rule findings; neither is presented as success; private state is released by the next validation or editor close at the latest |
| AT-12 | Repeat validation with two editors open | Results and caches do not leak between editing domains; no editor-owned resource is unloaded |
| AT-13 | Validate an incompatible profile or unresolved dependency | Explicit execution failure with resource/profile identification; no silent omission |
| AT-14 | Validate clean and dirty editors | Contents, dirty flags, undo/redo history, and stored bytes retain their pre-validation state |
| AT-15 | Install the feature into a clean supported Papyrus | Existing Validate action works without Maven, a repository checkout, or manual dependency copying |
| AT-16 | Enable coloring on a model with existing diagrams | All its OntoUML class shapes receive the specified solid fills; ordinary classes and other elements keep their fills |
| AT-17 | Leave a kind's stored nature empty and add a role beneath it | Kind is main pink and role is light pink; neither stored tag is filled by coloring |
| AT-18 | Change an ancestor's nature/stereotype or add, remove, or retarget generalizations | All affected descendants are recolored from current effective natures, including unsaved edits to referenced resources in the same editor and cyclic paths |
| AT-19 | Draw several shapes of a class, close a diagram tab, and reopen the model | Representations agree; new shapes and loaded notation are reconciled; saved colors survive reopening, and reopening a model with up-to-date fills leaves it clean |
| AT-20 | Use empty effective natures, mixed same-color natures, and mixed different-color natures | Gray, the common tone, and gray respectively; ABSTRACT is white |
| AT-21 | Undo and redo an edit that changes effective natures | Semantic changes and their fill updates undo/redo together without extra undo entries or repaint loops |
| AT-22 | Disable coloring, remove the last class stereotype, or validate with coloring enabled | Disabling/removal retains fills; validation does not repaint, dirty notation, or add undo entries |
| AT-23 | Apply colors with unloaded, read-only, and unrelated diagram resources present | Owned diagrams are reconciled, read-only skips are reported, and unrelated diagrams remain unchanged |
| AT-24 | Disable a validation constraint or encounter a nature-resolution failure | Constraint selection does not change colors; resolution failure retains affected fills and reports a coloring failure |
| AT-25 | Change a referenced ancestor's nature in its own editor and save it, then open a colored model that inherits from it | Out-of-date fills are reconciled once without an undo entry; the notation is marked dirty and the status line reports the update |
| AT-26 | Enable coloring, save, close, and reopen the model, including a copy in another workspace | Coloring is still enabled; the semantic `.uml` file is unchanged by enabling it; undoing the enablement restores the previous fills |

Marker visibility shall be checked in both Problems and Model Validation, and
decorations shall be checked in Model Explorer and a diagram. Tests shall also
cover markers on controlled sub-models within the validated tree.

The release shall document installation, supported profile versions, constraint
selection, the distinction between implicit and stored tags, model/subtree scope,
that referenced models are validated separately, that unsaved edits in other
editors are not seen, what markers show after a cancelled validation, and
removal of the feature. Rule parity tests shall use the current rule
inventory and fixtures rather than freeze an outdated expected finding count.
Documentation shall also explain coloring enablement, the palette, effective
natures, diagram scope, notation saving, manual fill overrides, and retained
fills after disabling the scheme or removing a stereotype.

## 10. Implementation sequence

1. Prove the integration with one contributed batch constraint: the existing
   Validate action must create and remove a navigable marker for an unsaved edit.
   In the target Papyrus, confirm the behavior listed in section 3.1, that a
   constraint targeting a UML metaclass is not invoked a second time for
   stereotype applications (section 3.2), how constraint callbacks find their
   session, and the session release points of section 3.3. Choose between the
   snapshot and resolver-aware evaluation (section 5.1), and fix the
   representation of the coloring setting (section 6.3).
2. Create the rule inventory and its build check (section 4.1). Extract
   structured engine results and preserve CLI behavior. Add snapshot and
   original-element mapping tests before connecting the full engine to editors.
3. Connect the shared OCL/EVL rules, effective values, per-rule enablement, and
   referenced-model/subtree behavior. Verify native UML coexistence.
4. Extract the shared read-only nature resolver and add the color calculator.
   Prove transactional recoloring, CSS/gradient precedence, descendant updates,
   and diagram reconciliation in the pinned Papyrus target.
5. Add automated Papyrus integration tests, build the p2 feature, and test a clean
   installation. Complete the acceptance matrix before declaring support.

## 11. Technical references

- [EMF Validation: static constraint providers](https://help.eclipse.org/latest/topic/org.eclipse.emf.validation.doc/references/overview/staticProviders.html)
  documents constraint IDs, categories, target types, severity, and batch/live modes.
- [Epsilon: EVL–EMF validation integration](https://eclipse.dev/epsilon/doc/articles/evl-emf-integration/)
  describes `EvlValidator`, composition with existing validators, and the
  `org.eclipse.epsilon.evl.emf.validation` extension. It is an alternative adapter
  mechanism to evaluate during the spike, not a replacement for the requirements
  above or an assumption that the complete mixed-language engine is registered
  automatically.
- [Papyrus: editing domains and commands](https://wiki.eclipse.org/Papyrus/Papyrus_Developer_Guide/Editing_Domains_and_Commands)
  explains the transactional editing infrastructure.
- [EMF Transaction: resource-set listeners](https://download.eclipse.org/modeling/emf/transaction/javadoc/workspace/1.3.0/org/eclipse/emf/transaction/ResourceSetListener.html)
  documents pre-commit trigger commands and read-only listener callbacks.
- Papyrus 7.1.0 source bundles inspected locally:
  `org.eclipse.papyrus.infra.services.validation.source` and
  `org.eclipse.papyrus.uml.service.validation.source`, build
  `7.1.0.202511140857`. Extension availability and lifecycle assumptions shall be
  verified against the pinned build used for the feature's release tests.
