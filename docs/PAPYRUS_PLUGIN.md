# OntoUML validation in Papyrus

The OntoUML validation feature adds the OntoUML rules to Papyrus's own
**Validation → Validate model** and **Validate subtree**. Findings appear as
ordinary validation markers in **Problems** and **Model Validation**, on
**Model Explorer** items and on diagram shapes. You no longer need a terminal
to check a model. The command-line validator is still available for headless
use and CI.

This guide covers release **1.0**, which is validation only. Optional class
coloring is planned for 1.1 and is not part of this feature. The design is in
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
3. Under **OntoUML for Papyrus**, check **OntoUML validation for Papyrus** and
   finish the wizard. The feature is not signed, so Papyrus asks for trust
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

## Remove the feature

Choose **Help → About Papyrus → Installation Details**. In **Installed
Software**, select **OntoUML validation for Papyrus** and click
**Uninstall…**, then restart Papyrus. Markers from earlier validations stay in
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
| `plugin/tests/org.example.ontouml.validation.papyrus.tests` | The acceptance tests, which run in Papyrus. |

`plugin/build.sh` builds the feature without Tycho. It compiles both bundles
against the plug-ins of the pinned Papyrus 7.1.0 installation and generates
the adapter's `plugin.xml` from the rule inventory (`Main plugin-xml`). It then
publishes the p2 site with Papyrus's own publisher, which runs in a copy of
Papyrus under `target/`. The bundle qualifier is the time of the last commit.

`plugin/test.sh` runs the acceptance tests. It builds the site, makes a fresh
copy of Papyrus and installs the feature into it with the p2 director, as an
update-site install would. It then installs the test bundle and runs the tests
in a Papyrus window, finally uninstalls the feature and checks that no bundle
is left configured. The tests open the models in the real editor and run the
commands behind **Validate model** and **Validate subtree**. They then read
the workspace markers, Papyrus's marker and decoration services, and the
diagram's decoration layer. They cover AT-01 to AT-15 of the specification,
marker visibility, and controlled sub-models. The report is
`target/plugin/test/acceptance.txt`. To run only some tests, pass their IDs:

```bash
plugin/test.sh -only AT-03,AT-04
```

`/Applications/Papyrus.app` itself is never changed.
