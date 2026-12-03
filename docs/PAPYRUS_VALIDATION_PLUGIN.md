# Specification: OntoUML validation and coloring plug-in for Papyrus

Status: **1.0 (validation) and 1.1 (coloring) implemented**. AT-01–AT-15 pass
in Papyrus Desktop 7.1.0 with the validation feature alone, and AT-16–AT-26 pass
with the coloring feature added (`plugin/test.sh`). The spike results are
recorded in appendix A. User documentation: [PAPYRUS_PLUGIN.md](PAPYRUS_PLUGIN.md).
Baseline: Papyrus Desktop 7.1.0 and the profile and rules distributed in this
repository. Date: 2026-12-02.

Release plan: **1.0 is validation only.** Optional class coloring is specified
here as **1.1**, in a fragment that can be omitted without affecting validation.
Support shall not be declared for 1.0 until AT-01–AT-15 pass. AT-16–AT-26 gate
1.1, not 1.0.

## 1. Purpose and scope

The plug-in shall run the repository's OntoUML constraints when a modeler invokes
Papyrus's existing **Validation → Validate model** action. Findings shall appear
as normal validation markers in the **Problems** view and Papyrus's **Model
Validation** view, with navigation to the affected UML elements and the existing
model and diagram decorations where those elements are represented.

The plug-in and command-line validator shall share the same OCL and EVL rule
sources and the same read-only resolver for effective tags. Installing the
plug-in shall not require modelers to install Maven, run shell commands, or save
a model before checking it.

The 1.0 release shall support manual model and subtree validation. Installing
the plug-in shall not change how ordinary UML models validate.

Coloring, when shipped in 1.1, shall update as the model is edited,
independently of manual validation, and shall always use effective `restrictedTo`
values.

For rule coverage and deliberate departures from the OntoUML specification, see
[CONFORMANCE.md](CONFORMANCE.md) and [conformance.html](conformance.html). This
plug-in specification defines integration behavior; it does not redefine those
rules.

### 1.1 Non-goals

The following remain out of scope for 1.0 and 1.1 unless a later revision says
otherwise:

- Live validation after every edit, save prevention, automatic repairs, and
  quick fixes.
- New modeling palettes, and bundling or silently replacing a model's profile.
- Changes to the OntoUML specification's rules; this work follows
  [CONFORMANCE.md](CONFORMANCE.md).
- Migrating Classic Ecore OCL to OCL Pivot.
- Requiring Maven for modelers (the CLI remains the headless and CI path).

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
6. *(1.1)* The modeler can enable **OntoUML coloring** for a Papyrus model and
   use **Apply colors to existing diagrams** to reconcile its existing class
   shapes. While enabled, the scheme controls OntoUML class fills and updates
   them without running validation. Coloring is disabled by default; the setting
   is stored in the model's notation file so it applies consistently to its
   diagrams (section 6.3). Enabling it, and later edits that change effective
   natures, dirty the notation; Save then writes fills (section 6.3).

OntoUML constraints shall appear under an **OntoUML** category in the framework's
constraint-selection controls. They shall be enabled by default. Disabling a
constraint suppresses its findings; it shall not change effective tag values or
the meaning of another constraint. Existing rule violations are errors unless
the severity overlay (section 4.1) explicitly assigns another severity. The 1.0
overlay assigns error to every rule.

The diagnostic `code` shall be the rule ID. The visible message shall start with
that ID, then a colon and the rule message, because Model Validation often hides
the code. Other participants needed to explain the failure shall be named in
that message (section 4). Papyrus markers have one target; there is no separate
related-elements UI in 1.0.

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
a finding once, against the base element. Spike A (section 10) shall confirm
both points in the target Papyrus.

The adapter shall preserve native UML checks and other providers. It shall not
replace the global UML validator or create a separate Validate command. Papyrus
shall retain responsibility for normal diagnostic-to-marker conversion.

Each rule shall have its own framework descriptor so that it can be selected
individually. Descriptors shall be generated from the rule inventory
(section 4.1), not edited by hand.

The EMF Validation descriptors exist so modelers can turn rules off. They are
not the evaluation loop. Papyrus must not run OCL or EVL once per callback.
A session evaluates each enabled rule at most once; each Java constraint only
publishes that session's findings for its rule ID.

### 3.3 Validation session

A validation session shall capture one consistent model state, resolve effective
values once, and evaluate each enabled rule at most once for each applicable
element. Per-element framework callbacks shall look up that session's findings
by rule ID and element rather than rerun the engine.

The session shall read which OntoUML constraints are enabled when it starts.
That set is a filter the **shared engine** applies. Classic Complete OCL will
not skip one invariant because the framework disabled it; the engine must omit
disabled OCL invariants itself. Disabled EVL constraints shall be removed from
the module before it executes, because an EVL module otherwise runs every
constraint it contains. A change to the selection during a run takes effect at
the next validation.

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

EVL is not incrementally cancellable. In 1.0, cancellation is checked **between
phases** (session start, OCL, EVL, publish), not after every constraint. If the
modeler cancels, the plug-in publishes nothing; Papyrus leaves markers unchanged
(section 3.1). How a constraint callback finds the session of its validation
remains an open decision (appendix A). Hooks alone do not contribute
diagnostics. Any additional diagnostician integration must use supported APIs
and retain the existing UML and marker pipeline.

## 4. Shared engine and findings

The existing `Validation.run(Resource, Path)` combines default processing, native
UML checks, OCL/EVL execution, and string formatting. Implementation shall extract
a shared engine with structured results and separate host adapters. That
extraction does not require Papyrus (section 10).

| Component | Responsibility |
| --- | --- |
| Shared engine | Profile compatibility, model scope, the effective-nature resolver, rule evaluation, structured OntoUML findings |
| CLI adapter | Load saved resources, invoke standalone UML checks, format findings, preserve exit behavior |
| Papyrus adapter | Capture editor state, manage sessions, apply constraint enablement, convert findings to native diagnostics |
| Color calculator *(1.1)* | Map effective natures and ultimate-sortal status to an optional RGB fill, without Eclipse UI dependencies |
| Papyrus coloring adapter *(1.1)* | Observe relevant edits and synchronize class-shape fills in the model's diagrams |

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
| Location | Resource URI and element URI/fragment where available |
| Engine | OCL or EVL, for CLI compatibility and troubleshooting |

There is no separate related-elements field in 1.0. Other participants belong in
the message text, for example naming both classifiers of a failing
generalization. Formatted labels shall not serve as element identities. Two
unnamed associations or two classes with the same name must remain
distinguishable.

The CLI's current command syntax, text format, and exit-status contract shall
remain compatible. The CLI continues to report findings in referenced models as
well as in the model it is given; the plug-in publishes only findings in the
validated model (section 5.2). When all rules are enabled, the plug-in's findings
for a saved model shall therefore equal the CLI's OntoUML findings whose primary
target is in that model, compared by rule ID and target irrespective of ordering.

The same failure set is reported by both hosts. Missing or unresolved resources
already cause `Validation.run` to throw; the CLI keeps that exception and a
nonzero exit. The Papyrus adapter maps those failures to one execution-failure
diagnostic (section 7), not to a rule finding.

### 4.1 Rule inventory

The engine, the plug-in's constraint descriptors, and the parity tests shall
take rule identities from one machine-readable inventory kept with the rule
files, for example `rules/ontouml.rules.json`. No such inventory exists yet.

IDs, engine, source file, context, and message shall be **generated from the
rule files**. Messages stay in `-- message` comments in `rules/ontouml.ocl` and
in EVL `message` blocks. A small hand-written overlay, next to that generated
file, adds only:

| Overlay field | Meaning |
| --- | --- |
| Target metaclass | The UML metaclass its framework descriptor targets (section 3.2) |
| Severity | Error unless the overlay states otherwise; 1.0 assigns error to every rule |
| Description | Optional descriptor text; defaults to the rule message |

The build shall fail on a rule missing from the generated inventory, a
duplicated ID, a message that cannot be extracted, or an overlay entry whose ID
is not a generated rule. Constraint descriptors shall be generated from the
merged inventory, not edited by hand. The rule names in the current files are
already unique across both engines and can serve as rule IDs unchanged.

## 5. Model state, scope, and effective tags

### 5.1 Read-only evaluation

The required design is **resolver-aware evaluation**. Both hosts evaluate the
model they were given, read-only. Every rule obtains effective natures from the
shared resolver (section 5.4) instead of from stored tags that the engine filled
in. The plug-in shall never write derived tags into the editor's model. The CLI
shall stop mutating its loaded copy (`Validation.applyTagDefaults` and
`applyTagInheritance` become the resolver, or call it). Files remain unsaved.

EVL already reads natures through `natures()`. OCL invariants that read
`restrictedTo` shall use an equivalent operation supplied by the engine, for
example `effectiveRestrictedTo`, so that both languages see the same values.
That is a change to how the rules are bound, not a change to the OntoUML
specification's rules. Until OCL reads the resolver, CLI and plug-in cannot
share identical sources.

Nothing shall modify, unload, remove adapters from, or dispose of editor-owned
resources. No temporary save-and-reload of the editor's model is permitted.
Epsilon model disposal shall affect only engine-owned wrappers.

Papyrus runs diagnosis inside the editor's read transaction (section 3.1), so the
model cannot change while it is evaluated. If evaluation happens outside that
transaction and the source model changes before publication, the plug-in shall
discard the results.

A private snapshot that materializes filled tags is **not** the 1.0 design. It
is a fallback only if Classic OCL cannot see the resolver without rewriting
every invariant (appendix A). If that fallback is taken, original-to-copy
mappings become mandatory, the CLI must use the same snapshot mechanism, and
the mapping tests of an earlier draft apply. Do not run OCL on a filled snapshot
and EVL on the live resolver at once.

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
element. Spike A shall confirm that Papyrus creates and clears their markers.
If it does not, 1.0 shall treat that combination as unsupported and say so in
the documentation, rather than publish findings whose markers would not be
cleared.

Missing resources, unresolved references needed for evaluation, and incompatible
profile definitions shall produce an explicit validation execution failure,
identifying the affected resource. They shall not become a successful validation
or a misleading OntoUML rule violation.

Multiple physical profile copies with the same namespace shall not be assumed
interchangeable. **1.0 reports that combination as unsupported.** It shall not
silently skip a referenced model, mix incompatible dynamic types, or normalize
copies unless a later revision proves they are the same dynamic types.

### 5.3 Defaults and inheritance

The current profile stores `restrictedTo` as `[0..*]`. This is intentional:
an empty stored value requests the defaults or inheritance described in
[CONFORMANCE.md](CONFORMANCE.md). The effective value must still be nonempty.
The earlier `[1..*]` storage discrepancy is already resolved in the repository
and is not an open design decision for this plug-in.

The resolver shall preserve explicit values, apply ultimate-sortals' defaults
across the evaluation scope, and then apply inherited values from the unique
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

The resolver is the **only** definition of effective `restrictedTo`: explicit
values, annotated stereotype defaults, and inheritance from the unique ultimate
sortal ancestor. Validation, the CLI, and coloring (1.1) shall call it. None
shall read the stored tag alone, write derived values into a semantic model, or
keep a second implementation of these semantics.

The resolver shall support unsaved edits in the editing domain it serves (section
5.5) and cross-resource ancestors, handle cycles without unbounded recursion, and
distinguish an effective empty set from an execution failure such as an
unresolved required resource. Constraint enablement shall not affect resolution
or coloring. Coloring shall not invoke the validation pipeline, evaluate OCL/EVL
rules, or create validation markers.

1.0 makes no claim about large-model performance. Subtree validation still
resolves natures on the evaluation closure. If the snapshot fallback is ever
used, it may roughly double memory; that is a reason not to take it.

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

## 6. Optional OntoUML class coloring (1.1)

This section is the 1.1 coloring fragment. 1.0 shall not implement it, and
omitting it shall not affect validation.

Papyrus CSS sees stored tags, not the resolver, so a stylesheet cannot compute
inherited natures. 1.1 therefore writes GMF fills. That is a product decision:
**while coloring is enabled, edits that change effective natures dirty
`.notation` even when only `.uml` semantics changed, and Save writes those
fills.** Document that for modelers. Do not present coloring as a view-only
overlay unless a later spike finds a non-persistent mechanism that CSS cannot
mask.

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

Gray is a successful paint in three cases: an empty effective `restrictedTo`,
natures that map to more than one RGB, and more than one OntoUML class
stereotype. Documentation shall say so. Do not add a fourth gray for failures;
failures leave the fill unchanged.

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
shall be fixed during spike B (appendix A).

Writes shall be limited to changed fills and the appearance settings necessary
to render them as solid colors. **While coloring is enabled, the scheme's solid
fill wins over CSS and gradients on OntoUML class shapes.** Labels,
compartments, borders, fonts, and unrelated styling shall remain unchanged.
Notifications caused by coloring shall not cause repaint loops. Listeners and
dependency caches shall be scoped to the editing domain and released when it
closes. A descendant index from generalizations to affected class shapes shall
be invalidated with those listeners, not rebuilt from the whole model on every
notification.

Coloring marks changed notation dirty and persists through normal Save; it
shall not save automatically or change stored semantic tags. Read-only
notation shall not be modified, and skipped diagrams shall be identified to the
modeler. Validation itself shall remain read-only even when coloring is enabled.

Disabling coloring shall stop automatic updates and retain existing fills.
Removing the last OntoUML class stereotype shall likewise leave the current fill
unchanged. Restoring previous manual fills is outside 1.1's scope.
While enabled, subsequent reconciliation shall replace manual fill overrides on
OntoUML class shapes with the computed scheme color.

## 7. Diagnostics, markers, and execution failures

The primary diagnostic data object shall be the original UML element. A
stereotype application's finding shall normally target its base class,
association, or property. Generalization findings shall target the
generalization; its general and specific classifiers shall be named in the
message if they help explain the failure.

Diagnostic sources/codes shall retain stable rule identities. Repeated
validation shall not accumulate duplicates. Successful revalidation shall clear
obsolete OntoUML findings only within the completed publication scope, while
preserving UML diagnostics and findings from other providers.

Because findings are published only for the publication scope (section 5.2),
every finding refers to an element of the validated model, and Papyrus's marker
pipeline creates and clears its marker. The plug-in shall not create or delete
markers itself.

An execution failure shall publish no OntoUML rule findings from that run. The
failures are an unsupported or incompatible profile, multiple physical profile
copies with the same namespace, a missing resource or unresolved reference
needed for evaluation, a syntax error in a shipped rule, and an engine
exception. These are the same failures the CLI already surfaces as exceptions.
Instead of rule findings, the plug-in shall report exactly one execution-failure
diagnostic on the validated element, with a code distinct from every rule ID.
Its message shall identify the failing operation, rule, or resource without
presenting a stack trace as a model error; technical details go to the Eclipse
error log. Papyrus replaces the markers of the validated tree after every
completed diagnosis, so previous OntoUML markers are then replaced by that
diagnostic, and the run is never presented as a clean result.

Constraint adapters shall not let engine exceptions escape. The validation
framework may disable a constraint that throws, and Papyrus would only log the
failure (section 3.1).

Cancellation is handled by Papyrus: it leaves every existing marker unchanged and
shows no message, and the plug-in cannot publish anything for a cancelled run.
The documentation shall state that, after cancellation, markers reflect the last
completed validation. Cancellation is checked between phases (section 3.3). If
spike A finds a supported cancellation signal, the plug-in should also report
the cancellation in the status line.

Validation shall offer progress between phases. Result publication shall follow
Papyrus's editing-domain and workspace access rules. Expensive evaluation shall
not unnecessarily block the UI thread. Sessions shall release their private
resources and references to editor objects no later than section 3.3 requires.

## 8. Packaging and compatibility

The implementation shall provide these logical deliverables. The 1.0 bundle
IDs are `org.example.ontouml.validation.core` (validation core),
`org.example.ontouml.validation.papyrus` (Papyrus adapter), and the feature
`org.example.ontouml.validation`. 1.1 adds the bundle
`org.example.ontouml.coloring.papyrus` (the calculator, package
`org.example.ontouml.coloring`, and the Papyrus coloring service) in the
separate feature `org.example.ontouml.coloring`, which requires the validation
feature. The build is `plugin/build.sh` (section 10):

- A reusable validation-core OSGi bundle containing the shared engine, the
  resolver, the OCL/EVL resources, and the rule inventory, with no Eclipse UI
  dependency.
- The rule inventory's generation and overlay check (section 4.1), run by both
  the CLI build and the plug-in build.
- A Papyrus adapter bundle containing generated constraint descriptors, session
  integration, profile applicability checks, and diagnostic conversion.
- *(1.1)* A coloring adapter, with a UI-independent color calculator and access
  to the shared resolver, as a fragment or feature that can be omitted without
  affecting validation.
- An installable Eclipse feature and p2 update site with the required runtime
  dependencies and licensing notices. 1.0 is the validation feature; 1.1 adds
  coloring.
- A pinned target platform and reproducible plug-in build, using PDE/Tycho or an
  equivalent Eclipse bundle build alongside the existing CLI build.

The initial supported target shall be the Papyrus Desktop 7.1.0 RCP with its
Java 21 runtime. Papyrus installed into some other Eclipse IDE is unsupported
until tested. UML2 and OCL bundles shall resolve against that target; the
distribution shall not install conflicting private copies of Papyrus's UML2 or
EMF packages. The existing Classic Ecore OCL rules shall retain their binding.

Papyrus Desktop 7.1.0 includes no Epsilon bundles. The feature shall provide the
Epsilon bundles the engine needs, namely a **pinned** EVL engine and EMF driver
with their dependencies, together with their EPL-2.0 notices. A second Epsilon
installation that the modeler adds separately is **unsupported** in 1.0.

Rules shall be loaded from bundle resources, not a repository-relative filesystem
path. The engine shall accept resource streams or URIs so the CLI can continue
using its rules directory. The feature shall identify its rule-set version and
supported profile versions.

A profile name alone is insufficient. Compatibility requires all of: the
profile name `OntoUML`, a definition (Ecore package) present, and the `defaults`
and `inherits` annotations already recorded on the stereotypes as described in
[CONFORMANCE.md](CONFORMANCE.md). The workspace-copy profile workflow remains
supported. The validation feature shall not silently reapply or replace a
model's profile.

## 9. Verification and release acceptance

Unit tests shall cover structured findings, resolver-aware evaluation, effective
values, evaluation and publication scope, rule enablement, and compatibility
failures. Snapshot-to-original mapping tests are required only if the OCL
fallback of section 5.1 is taken. The rule inventory check shall run in every
build. Existing CLI regressions and the smoke test shall remain passing after
the CLI uses the resolver. Plug-in integration tests shall run in the pinned
Papyrus target and exercise the real Validate action and marker pipeline, not
only direct engine invocation. They shall also confirm the Papyrus behavior that
section 3.1 relies on.

Coloring unit tests *(1.1)* shall cover every palette entry in both tones,
effective defaults and inheritance, empty sets, same-color and different-color
nature combinations, stereotype conformance, and unsupported or ambiguous
stereotypes. Papyrus integration tests shall check actual rendered fills and
saved notation, including that CSS/gradients lose on OntoUML class shapes,
rather than only calculator results.

AT-01–AT-15 are required for 1.0. AT-16–AT-26 are required for 1.1.

| ID | Section | Scenario | Required result |
| --- | --- | --- | --- |
| AT-01 | 5.3, profile | Validate the distributed valid model | No OntoUML errors. An empty stored `restrictedTo` must not produce a native UML multiplicity error; that is already guaranteed by the profile's `[0..*]`, not by the plug-in. |
| AT-02 | 4 | Validate the distributed invalid model | Same OntoUML rule/target findings as the CLI for targets in the model, with all rules enabled; native UML findings are not duplicated by the adapter |
| AT-03 | 5.5 | Introduce a violation without saving | Validate reports the unsaved violation; on-disk files remain unchanged |
| AT-04 | 3.1, 7 | Correct that violation without saving and revalidate | Its marker disappears; no duplicate or stale marker remains |
| AT-05 | 2, 7 | Activate class, association, property, and generalization problems | Navigation identifies the correct original element, including unnamed elements; the visible message starts with the rule ID |
| AT-06 | 3.2 | Validate a model with no OntoUML profile | Native UML validation behaves normally; no OntoUML setup error or finding is added |
| AT-07 | 3.3 | Disable one OntoUML constraint | Only its findings are suppressed and the rule is not evaluated; other constraints and effective values remain unchanged |
| AT-08 | 5.4, 5.5 | Use an external ultimate sortal with an empty or explicit nature | Inheritance and compatibility checks agree with the CLI, including unsaved edits to the referenced model in the same editor; edits in another editor are seen only after they are saved and reloaded |
| AT-09 | 5.2 | Use transitive and cyclic model references, with violations in a referenced model | Findings in the validated model are produced once; violations in referenced models produce no markers; unrelated loaded models and metamodels are excluded |
| AT-10 | 5.2 | Validate a subtree with external dependencies | Dependencies are read, but markers outside the subtree remain untouched |
| AT-11 | 3.3, 7 | Cancel validation; separately, trigger a rule-engine failure | Cancellation between phases leaves all previous markers unchanged; the failure publishes one execution-failure diagnostic and no rule findings; neither is presented as success; private state is released by the next validation or editor close at the latest |
| AT-12 | 3.3 | Repeat validation with two editors open | Results and caches do not leak between editing domains; no editor-owned resource is unloaded |
| AT-13 | 5.2, 8 | Validate an incompatible profile, two profile copies, or unresolved dependency | Explicit execution failure with resource/profile identification; no silent omission |
| AT-14 | 2, 3.1 | Validate clean and dirty editors | Contents, dirty flags, undo/redo history, and stored bytes retain their pre-validation state |
| AT-15 | 8 | Install the validation feature into a clean Papyrus Desktop 7.1.0 RCP | Existing Validate action works without Maven, a repository checkout, or manual dependency copying |
| AT-16 | 6.1 | *(1.1)* Enable coloring on a model with existing diagrams | All its OntoUML class shapes receive the specified solid fills; ordinary classes and other elements keep their fills; notation is dirty |
| AT-17 | 5.4, 6.2 | *(1.1)* Leave a kind's stored nature empty and add a role beneath it | Kind is main pink and role is light pink; neither stored tag is filled by coloring |
| AT-18 | 6.3 | *(1.1)* Change an ancestor's nature/stereotype or add, remove, or retarget generalizations | All affected descendants are recolored from current effective natures, including unsaved edits to referenced resources in the same editor and cyclic paths; notation is dirty |
| AT-19 | 6.3 | *(1.1)* Draw several shapes of a class, close a diagram tab, and reopen the model | Representations agree; new shapes and loaded notation are reconciled; saved colors survive reopening, and reopening a model with up-to-date fills leaves it clean |
| AT-20 | 6.2 | *(1.1)* Use empty effective natures, mixed same-color natures, mixed different-color natures, and two class stereotypes | Gray, the common tone, gray, and gray respectively; ABSTRACT is white; documentation distinguishes these grays from a resolution failure |
| AT-21 | 6.3 | *(1.1)* Undo and redo an edit that changes effective natures | Semantic changes and their fill updates undo/redo together without extra undo entries or repaint loops |
| AT-22 | 6.3 | *(1.1)* Disable coloring, remove the last class stereotype, or validate with coloring enabled | Disabling/removal retains fills; validation does not repaint, dirty notation, or add undo entries |
| AT-23 | 6.3 | *(1.1)* Apply colors with unloaded, read-only, and unrelated diagram resources present | Owned diagrams are reconciled, read-only skips are reported, and unrelated diagrams remain unchanged |
| AT-24 | 5.4, 6.2 | *(1.1)* Disable a validation constraint or encounter a nature-resolution failure | Constraint selection does not change colors; resolution failure retains affected fills and reports a coloring failure, not gray |
| AT-25 | 6.3 | *(1.1)* Change a referenced ancestor's nature in its own editor and save it, then open a colored model that inherits from it | Out-of-date fills are reconciled once without an undo entry; the notation is marked dirty and the status line reports the update |
| AT-26 | 6.3 | *(1.1)* Enable coloring, save, close, and reopen the model, including a copy in another workspace | Coloring is still enabled; the semantic `.uml` file is unchanged by enabling it; undoing the enablement restores the previous fills |

Marker visibility shall be checked in both Problems and Model Validation, and
decorations shall be checked in Model Explorer and a diagram. Tests shall also
cover markers on controlled sub-models within the validated tree.

The 1.0 release shall document installation into Papyrus Desktop 7.1.0,
supported profile versions, constraint selection, that the visible message
starts with the rule ID, the distinction between implicit and stored tags, that
derived tags are never written, model/subtree scope, that referenced models are
validated separately, that unsaved edits in other editors are not seen, what
markers show after a cancelled validation, that a second Epsilon install is
unsupported, and removal of the feature. Rule parity tests shall use the current
rule inventory and fixtures rather than freeze an outdated expected finding
count.

When the 1.0 feature exists, [README.md](../README.md) shall present **Validate
model** in Papyrus as the normal path for modelers and keep `mvn exec:java` as
the headless and CI path.

1.1 documentation shall also explain coloring enablement, the palette, effective
natures, that enabling and later nature edits dirty `.notation` and Save writes
fills, that CSS loses on OntoUML class shapes, the three meanings of gray,
diagram scope, manual fill overrides, and retained fills after disabling the
scheme or removing a stereotype.

## 10. Implementation sequence

Do not wait on a Papyrus target to extract the engine. Coloring is 1.1.

1. **Inventory and engine, without Papyrus.** Generate the rule inventory and
   overlay check (section 4.1). Extract structured engine results. Replace
   `applyTagDefaults` / `applyTagInheritance` with the resolver and bind OCL to
   effective natures (section 5.1). Keep the CLI's command syntax, text format,
   and exit status. Existing CLI tests and the smoke test must pass.
2. **Spike A — Papyrus validation, one constraint.** Contribute one batch
   constraint: the existing Validate action must create and remove a navigable
   marker for an unsaved edit. Confirm the behavior listed in section 3.1, that
   a constraint targeting a UML metaclass is not invoked a second time for
   stereotype applications (section 3.2), how constraint callbacks find their
   session, session release points (section 3.3), and markers on controlled
   sub-models (section 5.2). Record remaining items in appendix A.
3. **Full rules in Papyrus.** Connect the shared OCL/EVL rules, enablement
   filter, evaluation and publication scope, and execution failures. Verify
   native UML coexistence. Complete AT-01–AT-15, the p2 validation feature, and
   a clean RCP install. Update the README. Declare 1.0 support only then.
4. **Spike B and 1.1 coloring.** Fix the notation representation of the coloring
   setting. Add the color calculator. Prove transactional recoloring, that CSS
   loses on OntoUML class shapes, descendant updates, dirty-on-edit, and
   diagram reconciliation in the pinned Papyrus target. Complete AT-16–AT-26
   before declaring 1.1 support.

If Classic OCL cannot see the resolver, stop and record the snapshot fallback
in appendix A before continuing step 3. Do not mix snapshot OCL with live EVL.

## 11. Technical references

- [EMF Validation: static constraint providers](https://help.eclipse.org/latest/topic/org.eclipse.emf.validation.doc/references/overview/staticProviders.html)
  documents constraint IDs, categories, target types, severity, and batch/live modes.
- [Epsilon: EVL–EMF validation integration](https://eclipse.dev/epsilon/doc/articles/evl-emf-integration/)
  describes `EvlValidator`, composition with existing validators, and the
  `org.eclipse.epsilon.evl.emf.validation` extension. Spike A may inspect it.
  It is not a replacement for the session, enablement filter, or mixed OCL/EVL
  engine, and must not register the complete rule set automatically.
- [Papyrus: editing domains and commands](https://wiki.eclipse.org/Papyrus/Papyrus_Developer_Guide/Editing_Domains_and_Commands)
  explains the transactional editing infrastructure.
- [EMF Transaction: resource-set listeners](https://download.eclipse.org/modeling/emf/transaction/javadoc/workspace/1.3.0/org/eclipse/emf/transaction/ResourceSetListener.html)
  documents pre-commit trigger commands and read-only listener callbacks.
- Papyrus 7.1.0 source bundles inspected locally:
  `org.eclipse.papyrus.infra.services.validation.source` and
  `org.eclipse.papyrus.uml.service.validation.source`, build
  `7.1.0.202511140857`. Extension availability and lifecycle assumptions shall be
  verified against the pinned build used for the feature's release tests.

## Appendix A. Open decisions

These are the items this specification deferred. A1–A5 are closed by the 1.0
implementation and A6 by 1.1, with the results recorded below.
Closed choices are written as requirements in the sections cited.

| ID | Decision | Default in this spec | When |
| --- | --- | --- | --- |
| A1 | How a constraint callback finds the session of its validation | Before-hook starts the session; callbacks look it up by editing domain | **Closed (Spike A)**: as the default. The hook receives the selected element on the diagnosis thread inside the editor's transaction; callbacks find the session by the element's editing domain. If a validation ran without hooks, the first callback starts a session for the element's model. A post-commit listener marks a session stale on any model change. |
| A2 | Whether a supported signal can release that session as soon as the run is cancelled | Release by after-hook, next validation, or domain dispose; cancel checked between phases | **Closed (Spike A)**: no. Papyrus 7.1.0 gives hooks and constraints no cancel signal, and after a cancel it skips the after-hook. The session is released by the next validation or when the editing domain is disposed (AT-11). Papyrus discards a cancelled diagnosis, so markers stay unchanged. |
| A3 | Whether a UML-metaclass constraint is also invoked for stereotype applications | Must not be; each rule reports once against the base element | **Closed (Spike A)**: it is not. Every marker targets the base element, never a stereotype application (AT-05), and each finding appears once (AT-02 parity with the CLI). |
| A4 | Whether Papyrus creates and clears markers for controlled sub-models in the validated tree | If not, 1.0 documents the combination as unsupported | **Closed (Spike A)**: supported. Elements in a sub-model controlled with Papyrus's Control command are validated with the model. Their markers are created on the validated model's file, cleared like the others, and match the CLI before and after reopening (test A4). |
| A5 | Whether Classic OCL can call the resolver (`effectiveRestrictedTo` or equivalent) without rewriting every invariant | Required design is the resolver. Snapshot of filled tags is fallback only, then both hosts use it; do not mix | **Closed (step 1)**: yes. A custom Classic OCL environment adds the helper operation `effectiveRestrictedTo()` to OntoUMLClass, and its evaluation calls the resolver. The invariants replace `restrictedTo` with that call and are otherwise unchanged. No snapshot is used. |
| A6 | Representation of the coloring enablement flag in the root `.notation` file | Annotation or Papyrus named style; not the semantic model | **Closed (Spike B)**: a root `EAnnotation` with source `org.example.ontouml/coloring` (detail `scheme`) among the contents of the root model's `.notation` resource. It is added and removed by undoable commands, saved with the notation, and survives closing, reopening and copying the files to another folder (AT-26); the `.uml` file is unchanged. Further results: fills are written as solid notation fills with no gradient and zero transparency, and a fill that equals the notation default (white) carries Papyrus's CSS force-value annotation, so a stylesheet does not override it (AT-16, AT-20). Load-time reconciliation writes through an unprotected transaction and reports the change through a saveable part registered with Papyrus's save-and-dirty service, so the editor is dirty without an undo entry (AT-25). The edit trigger is inactive until the editor has opened, because other Papyrus services run commands during startup that Papyrus then drops from the undo history. |

Not open: resolver-aware evaluation (section 5.1); generated inventory plus
severity overlay (section 4.1); coloring deferred to 1.1; multiple profile
copies unsupported in 1.0; a second Epsilon install unsupported in 1.0; CSS
loses on OntoUML class shapes while coloring is on; gray means a successful
paint, never a resolution failure.
