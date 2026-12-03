# OntoUML validation in Papyrus

The OntoUML validation feature adds the OntoUML rules to Papyrus's own
**Validation → Validate model** and **Validate subtree**. Findings appear as
ordinary validation markers in **Problems** and **Model Validation**, on
**Model Explorer** items and on diagram shapes. You no longer need a terminal
to check a model. For a step-by-step example with screenshots, see the
[tutorial](TUTORIAL.md). The command-line validator is still available for headless
use and CI.

This guide covers release **1.0**, validation, and release **1.1**, which adds
optional class coloring as a separate feature (see
[Color classes by nature](#color-classes-by-nature)). The design is in
[PAPYRUS_VALIDATION_PLUGIN.md](PAPYRUS_VALIDATION_PLUGIN.md).

## Supported versions

| Item | Supported |
| --- | --- |
| Papyrus | Papyrus Desktop **7.1.0** RCP (build 7.1.0.202511140857), with its own Java 21 runtime. Papyrus installed into another Eclipse IDE is untested and unsupported. |
| Profile | The OntoUML profile of this repository, URI `https://example.org/uml/profiles/ontouml/1`. |
| Rule set | OntoUML rule set 1.0.0: the 83 rules of `rules/ontouml.ocl` and `rules/ontouml.evl`, listed in [CONFORMANCE.md](CONFORMANCE.md#the-rules). |
| Epsilon | Epsilon 2.9.0 is included in the feature. A separately installed Epsilon is unsupported. |

## Install

1. Build the update site from this repository's folder. You need the
   prerequisites of [Before you start](../README.md#before-you-start) and
   Papyrus Desktop 7.1.0 in `/Applications/Papyrus.app`. If Papyrus is somewhere
   else, pass its path as an argument:

   ```bash
   ./scripts/bootstrap.sh     # once
   plugin/build.sh            # or: plugin/build.sh /path/to/Papyrus.app
   ```

   This writes the site to `target/plugin/site` and a zipped copy to
   `target/plugin/ontouml-validation-site.zip`.
2. In Papyrus, choose **Help → Install New Software…**, then **Add… →
   Archive…** and select `ontouml-validation-site.zip`. You can also choose
   **Local…** and select the `target/plugin/site` folder.
3. Under **OntoUML for Papyrus**, check **OntoUML validation for Papyrus**. To
   color classes by nature too, also check **OntoUML class coloring for
   Papyrus**. Then finish the wizard. The feature is not signed, so Papyrus asks for trust
   before it installs; accept to continue. Restart Papyrus when asked.

The feature brings everything it needs. It does not need Maven, this
repository, or files copied by hand.

## Validate a model

Select the root model, or any element, in **Model Explorer** or in a diagram.
Right-click it and choose one of these:

- **Validation → Validate model** checks the whole model that contains the
  selection.
- **Validation → Validate subtree** checks only the selected element and the
  elements it contains.

Papyrus runs its own UML checks and the OntoUML rules together. The rules run
only on models whose root package applies a profile named `OntoUML`. Models
without that profile are validated by Papyrus exactly as before.

Each OntoUML message starts with the rule's ID, which is the specification's
rule name, for example:

```text
sortalMustSpecializeUltimateSortal: Every class decorated with a subordinate sortal stereotype must specialize a unique class decorated with an ultimate sortal stereotype.
```

Some elements have no name of their own, such as generalizations and unnamed
associations or ends. For these the message ends with the participants in
brackets, for example `[University::Student -> University::Person]`. To jump to the
element, double-click the marker in **Problems** or **Model Validation**. All
OntoUML rules are errors.

Validation reads the model as it is in the editor, unsaved edits included.
It never saves, never changes the model, and never adds an undo step.

## Choose which rules run

All OntoUML rules are under the **OntoUML** constraint category. You can turn
rules off in either place:

- **Validation → Select constraints and Validate model** (or **…subtree**)
  lets you choose the rules for one run.
- **Papyrus → Settings… → Model Validation → Constraints** on macOS, or
  **Window → Preferences…** elsewhere, keeps the choice.

A rule that is turned off is not evaluated at all, and the other rules give the
same results as before. The **OntoUML validation failures** category cannot be
turned off, because it reports validations that could not run (see below).

## What the rules see

- **Stored and implicit tags.** An empty `restrictedTo` on a class is not an
  error. An ultimate sortal without natures has its stereotype's default, for
  example a «kind» is a functional complex. A subkind, role, phase or historical
  role without natures takes them from the one ultimate sortal it specializes.
  The rules use these effective values. They are computed for each validation
  and never written into the model, so the `.uml` file keeps only what you
  stored.
- **Validate model and Validate subtree.** Both read everything the rules
  need, including ancestors in other model files. Validate model reports
  findings for the whole model, including controlled sub-models (their markers
  are shown on the main model's file). Validate subtree reports findings only
  for the selected element and its contents, and leaves the other markers
  alone.
- **Referenced models.** Models that your model references, directly or
  through others, are read, but they are validated separately: their own
  violations are not reported when you validate your model. Open such a model
  and validate it to see its findings.
- **Other editors.** Validation uses the copy of a model in the current
  editor. If you have unsaved edits to a referenced model in another editor,
  they are not seen until you save them and reopen or reload this model.
  Papyrus may ask whether to enable writing before you edit a referenced model
  in the current editor; those edits are seen.

## When validation does not complete

- **Cancelled.** If you press **Cancel** in the progress dialog, nothing is
  published. The markers from the previous validation stay as they were,
  including ones the cancelled run would have removed. Validate again to bring
  them up to date.
- **Could not run.** Some models cannot be checked: the profile named OntoUML
  is not a supported version, two physical copies of the profile are used, a
  referenced model cannot be loaded, or the rule engine fails. In these cases
  no OntoUML rule is reported. Instead, one error marker on the validated
  element starts with `ontoumlExecutionFailure: OntoUML validation could not
  run, so no OntoUML rule was checked`, followed by the cause and the profile
  or file concerned. The full details are in the **Error Log** view. This
  marker is never a pass. Fix the cause and validate again.

## Color classes by nature

With the **OntoUML class coloring for Papyrus** feature installed, Papyrus can
fill OntoUML classes in diagrams by their ontological nature. Coloring is off
until you turn it on for a model.

### Turn coloring on or off

Right-click in **Model Explorer** or on a diagram of the model and open the
**OntoUML** menu:

- **Enable OntoUML Class Coloring** fills every OntoUML class shape in the
  model's loaded diagrams and keeps the fills up to date from then on.
- **Disable OntoUML Class Coloring** stops the updates. The fills stay as they
  are; there is no command that restores earlier fills.
- **Apply Colors to Existing Diagrams** loads all of the model's diagrams,
  including those of controlled sub-models, and brings every fill up to date.

The menu is available only for models whose root applies the OntoUML profile.
Enabling, disabling and applying are each one step that **Edit → Undo**
reverses, fills included. The setting is stored in the model's `.notation`
file, so it travels with the model's diagrams when you share them. It is never
stored in the `.uml` file or in preferences.

### The palette

The fill depends on the class's effective natures, that is, its stored
`restrictedTo`, or the default of its stereotype or the natures inherited from
its ultimate sortal when nothing is stored (see
[What the rules see](#what-the-rules-see)). Ultimate sortals («kind»,
«collective», «quantity», «relator», «intrinsicMode», «extrinsicMode»,
«quality», «event», «situation», «abstract» and «type») get the main tone. Every other OntoUML
class, such as a «subkind», «role», «phase», «category» or «mixin», gets the
light tone.

| Natures | Main tone | Light tone |
| --- | --- | --- |
| Functional complex, collective, quantity | `#FF99A3` | `#FFDADD` |
| Intrinsic mode, quality, extrinsic mode | `#70D7FF` | `#C0EDFF` |
| Relator | `#99FF99` | `#D3FFD3` |
| Event | `#FFFF80` | `#FFFFCC` |
| Situation | `#FFBF80` | `#FFE5CC` |
| Type | `#A6A6FF` | `#DADAFF` |
| Abstract | `#FFFFFF` | `#FFFFFF` |

A class whose natures all have one color gets that color, so a «category»
restricted to functional complexes and collectives is light pink. Gray
(`#E0E0E0`) means coloring worked, and the class is one of these:

- it has no effective natures, for example a «category» with nothing stored;
- its natures have different colors, for example functional complex and
  relator;
- it has more than one OntoUML class stereotype.

Gray never means that something went wrong. When the natures cannot be worked
out, for example because an ancestor is in a model file that cannot be loaded,
the fill is left as it was, and the status line and the **Error Log** report
the failure. Classes without an OntoUML stereotype keep their fill.

### What changes, and when

- **Your diagrams change, so Save writes them.** Enabling coloring, and any later
  edit that changes a class's natures, changes fills in the `.notation` file.
  The editor becomes dirty even if you only changed a stereotype or a
  generalization, and **Save** writes the new fills. Coloring never saves by
  itself and never changes the `.uml` file.
- **Edits recolor at once.** Changing a stereotype, `restrictedTo` or a
  generalization recolors the class and every class that inherits from it, in
  every diagram of the model, including diagrams in closed tabs. **Undo** and
  **Redo** reverse the edit and its fills together. Edits to a referenced model
  made in the same editor are seen as well.
- **Opening a model.** If a referenced model changed since you last saved, so
  that some fills are out of date, Papyrus updates them when the model opens.
  The status line says so, the editor is dirty, and there is nothing to undo.
  Save to keep them. A model whose fills are up to date opens clean.
- **Scope.** Only the model's own diagrams change, including those of
  controlled sub-models. Diagrams of referenced models and of unrelated models
  are never changed. Read-only `.notation` files are skipped and listed on the
  status line and in the **Error Log**.
- **Stylesheets and manual fills.** While coloring is on, the scheme's solid
  fill wins over CSS stylesheets and gradients on OntoUML class shapes, and a
  fill you set by hand on such a shape is replaced at the next update. Labels,
  borders, fonts, compartments and other shapes are not touched.
- **Removing a stereotype or disabling coloring** leaves the class's current
  fill as it is.
- **Validation** is unaffected: it never changes fills, even with coloring on.

## Remove the features

Choose **Help → About Papyrus → Installation Details**. In **Installed
Software**, select **OntoUML validation for Papyrus** (and **OntoUML class
coloring for Papyrus**, if installed) and click **Uninstall…**, then restart
Papyrus. You can uninstall coloring alone and keep validation. Fills that
coloring wrote stay in the `.notation` files. Markers from earlier validations stay in
the workspace until you delete them with **Validation → Remove markers from
model** or validate again. The models themselves are unchanged, because the
feature never writes to them.

## For developers

| Path | Contents |
| --- | --- |
| `src/main/java/org/example/ontouml/validation/core` | The shared engine, used by the CLI and by Papyrus: scope, effective-nature resolver, OCL and EVL evaluation, structured findings, rule inventory. |
| `plugin/bundles/org.example.ontouml.validation.core` | The manifest that packages the core and `rules/` as an OSGi bundle. |
| `plugin/bundles/org.example.ontouml.validation.papyrus` | The Papyrus adapter. It provides a validation hook that evaluates once per run, one generated EMF Validation constraint per rule that publishes the run's findings, and the execution-failure constraint. |
| `plugin/features/org.example.ontouml.validation` | The feature, including Epsilon 2.9.0 and Commons Collections 3.2.2, which are pinned in `plugin/thirdparty.txt`. |
| `src/main/java/org/example/ontouml/coloring` | The 1.1 color calculator: palette and fill of a class from its effective natures, with no user interface. Unit-tested by `ClassColorsTest`. |
| `plugin/bundles/org.example.ontouml.coloring.papyrus` | The 1.1 coloring adapter: the calculator plus a Papyrus service, one per editor, with the edit trigger, load-time reconciliation, the setting and the **OntoUML** menu commands. |
| `plugin/features/org.example.ontouml.coloring` | The optional coloring feature. It requires the validation feature. |
| `plugin/tests/org.example.ontouml.validation.papyrus.tests` | The acceptance tests, which run in Papyrus. |
| `tools/papyrus-tutorial` | Takes the screenshots of [TUTORIAL.md](TUTORIAL.md) in Papyrus with both features installed. |
| `scripts/site` | Builds the project site from the README and `docs` with pandoc: `python3 scripts/site/build_site.py`, then open `target/site/index.html`. It fails on any broken link inside the site. `.github/workflows/pages.yml` builds it on pull requests and publishes it from `main`. |

`plugin/build.sh` builds both features without Tycho. It compiles the bundles
against the plug-ins of the pinned Papyrus 7.1.0 installation and generates
the adapter's `plugin.xml` from the rule inventory (`Main plugin-xml`). It then
publishes the p2 site with Papyrus's own publisher, which runs in a copy of
Papyrus under `target/`. The bundle qualifier is the time of the last commit.

`plugin/test.sh` runs the acceptance tests. It builds the site, makes a fresh
copy of Papyrus and installs the validation feature into it with the p2
director, as an update-site install would. It then installs the test bundle and
runs AT-01 to AT-15 in a Papyrus window. It then adds the coloring feature,
runs AT-16 to AT-26, and finally uninstalls both features and checks that no
bundle is left configured. The tests open the models in the real editor and run the
commands behind **Validate model** and **Validate subtree**. They then read
the workspace markers, Papyrus's marker and decoration services, and the
diagram's decoration layer. They cover AT-01 to AT-26 of the specification,
marker visibility, and controlled sub-models. The coloring tests use the
**OntoUML** menu commands and check notation fills, rendered figures, the undo
history and the editor's dirty state. The report is
`target/plugin/test/acceptance.txt`. To run only some tests, pass their IDs:

```bash
plugin/test.sh -only AT-03,AT-16
```

`/Applications/Papyrus.app` itself is never changed.
