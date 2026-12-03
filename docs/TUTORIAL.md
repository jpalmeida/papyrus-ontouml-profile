# Tutorial: an employment model in OntoUML

This tutorial builds a small OntoUML model in Papyrus, step by step, with the
OntoUML validation feature installed. You will model people employed by
organizations, validate the model, then make a typical modeling mistake and
see how validation reports it.

The model ends up like this:

- `Person` and `Organization` are kinds.
- `Employee` is a role of `Person`, and `Employer` is a role of `Organization`.
- `Employment` is a relator that mediates one employee and one employer.

Before you start, install Papyrus Desktop 7.1.0 and the OntoUML validation
feature, as described in [Install](PAPYRUS_PLUGIN.md#install). The last step
also uses the optional coloring feature. Every screenshot below was taken in
Papyrus while it carried out the step; see
[How the screenshots are made](#how-the-screenshots-are-made).

## 1. Create a project with a class diagram

Choose **File → New → Papyrus Project**. The wizard has three pages.

1. Keep the **UML** architecture context selected, and click **Next**.

   ![The architecture context page, with UML selected](tutorial/01-wizard-architecture.png)

2. Name the project `employment`, and click **Next**.

   ![The project page, with the name employment](tutorial/02-wizard-project.png)

3. Keep `employment` as the root model element name. Under **Select a
   Representation Kind**, tick **Class Diagram**. Choose **Class Diagram**,
   not **New Class Diagram**: OntoUML validation decorates the shapes of
   Papyrus's classic diagrams, and class coloring paints them. Click
   **Finish**.

   ![The initialization page, with Class Diagram ticked](tutorial/03-wizard-diagram.png)

Papyrus creates the project and opens an empty class diagram. **Model
Explorer**, on the left, shows the model's contents. The **palette**, on the
right of the diagram, holds the elements you can draw. The **Properties**
view, below the diagram, shows the selected element.

## 2. Copy the OntoUML profile into the project

Copy `examples/OntoUML.profile.uml` from this repository into the project:
drag it from Finder or Explorer onto the `employment` project in **Project
Explorer**, and choose to copy it. Keeping the profile inside the project lets
you move or share the project as one folder.

![Project Explorer with OntoUML.profile.uml inside the employment project](tutorial/04-papyrus-with-profile.png)

## 3. Apply the profile to the model

1. In **Model Explorer**, select the root model, `employment`.
2. In **Properties**, open the **Profile** tab.
3. Next to **Profile applications**, click the button whose tooltip is
   **Apply profile from workspace**, and select `OntoUML.profile.uml` in the
   `employment` project. If Papyrus asks which profiles to apply, select
   `OntoUML`.

`OntoUML` now appears in the list of profile applications.

![The Profile tab of the model, listing OntoUML](tutorial/05-profile-applied.png)

## 4. Draw Person as a «kind»

1. In the palette, under **Nodes**, pick **Class**, and click in the diagram.
   Type `Person` as the name.
2. With `Person` selected, open **Properties → Profile**. Next to **Applied
   stereotypes**, click the green **+**, and choose `kind`.

The class now shows «kind».

![Person with «kind» applied, and the Profile tab listing kind](tutorial/06-person-kind.png)

You do not need to set `restrictedTo`. A «kind» left with an empty
`restrictedTo` is a functional complex, and the validator works that out
itself without writing it into your model.

## 5. Draw Organization, Employee, Employment and Employer

In the same way, draw four more classes and apply a stereotype to each:

| Class | Stereotype |
| --- | --- |
| `Organization` | `kind` |
| `Employee` | `role` |
| `Employment` | `relator` |
| `Employer` | `role` |

![The five classes, with Employment selected](tutorial/07-classes.png)

## 6. Add the generalizations

A role needs the kind it is a role of. In the palette, under **Edges**, pick
**Generalization**. Drag from `Employee` to `Person`, then from `Employer` to
`Organization`. The arrowhead points to the general class.

![Employee specializes Person, and Employer specializes Organization](tutorial/08-generalizations.png)

## 7. Add the mediations

An employment connects an employee and an employer. Each employment has
exactly one employee and one employer, and each of them has one or more
employments.

1. In the palette, under **Edges**, open the **Association (Directed)** stack
   with its small arrow and pick **Association**. Drag from `Employment` to
   `Employee`.
2. With the association selected, open **Properties → Profile** and apply
   `mediation`.
3. Set the multiplicities. In **Model Explorer**, expand the association.
   Select its end `employee` and, in **Properties → UML**, set **Multiplicity**
   to `1`. Select its end `employment` and set it to `1..*`.
4. Do the same from `Employment` to `Employer`: `1` at `employer`, `1..*` at
   `employment`.

![The two mediations, with the first selected and mediation listed in the Profile tab](tutorial/09-mediations.png)

## 8. Validate the model

Save with **File → Save**. Then right-click the root model, `employment`, in
**Model Explorer**, and choose **Validation → Validate model**. Papyrus runs
its own UML checks and the OntoUML rules together.

There is nothing to report: the **Problems** view shows 0 items, and the
diagram has no error marks.

![The model after validation, with 0 items in Problems](tutorial/10-validation-passed.png)

## 9. Make a mistake: a subkind of a role

Suppose you want to say that some employees work part time. Draw a class
`PartTimeEmployee`, apply `subkind`, and add a generalization from
`PartTimeEmployee` to `Employee`.

![PartTimeEmployee as a «subkind» of the role Employee](tutorial/11-mistake.png)

This is a mistake. A «subkind» is rigid: something that is a part-time
employee would be one for as long as it exists. A role is anti-rigid: a
person can stop being an employee and still be the same person. A rigid class
cannot specialize an anti-rigid one, because then something could stop being
an employee while still being a part-time employee.

## 10. Validate again

Choose **Validation → Validate model** again. This time Papyrus reports three
errors:

- a red mark on `PartTimeEmployee`;
- two red marks on its generalization;
- a red mark on the model in **Model Explorer**;
- three errors in **Problems**, which also appear in **Model Validation**.

![The diagram with error marks, and three errors in Problems](tutorial/12-validation-errors.png)

![The three errors in Problems](tutorial/12-validation-errors-problems.png)

Each message starts with the name of the rule it breaks:

- `rigidSortalCantSpecializeAntiRigid: A class decorated with a RigidSortal
  stereotype cannot specialize a class decorated with an AntiRigidSortal or
  AntiRigidNonSortal stereotype.` This is reported on `PartTimeEmployee`.
- `allowedSupertypes: A «subkind» class can specialize classes decorated with
  any of: «kind», «collective», «quantity», «relator», «intrinsicMode»,
  «extrinsicMode», «quality», «abstract», «event», «situation», «type»,
  «subkind», «category», «mixin»; not «role».
  [employment::PartTimeEmployee -> employment::Employee]`
- `allowedSubtypes: A «role» class can be specialized by classes decorated with
  any of: «role», «historicalRole»; not «subkind».
  [employment::PartTimeEmployee -> employment::Employee]`

The last two are reported on the generalization, which has no name of its own.
The text in brackets therefore names the two classes it connects. To go to the
element of a message, double-click the message in **Problems** or **Model
Validation**. [CONFORMANCE.md](CONFORMANCE.md#the-rules) lists every rule.

## 11. Fix the mistake

A part-time employee is a role too: a person can work part time and later full
time. Select `PartTimeEmployee`. In **Properties → Profile**, remove `subkind`
with the red **×**, and apply `role` instead.

![PartTimeEmployee as a «role»](tutorial/13-fixed.png)

Validate the model again. The error marks disappear, and **Problems** is
empty.

![The model after validation, with 0 items in Problems](tutorial/14-validation-fixed.png)

## 12. Optional: color the classes by nature

With the **OntoUML class coloring** feature installed, right-click the diagram
and choose **OntoUML → Enable OntoUML Class Coloring**. Each class is filled
by its ontological nature:

- the two kinds are pink, because a kind is a functional complex;
- the roles are a lighter pink, because they inherit that nature from their
  kinds;
- the relator `Employment` is green.

From now on, the colors follow your edits. See
[Color classes by nature](PAPYRUS_PLUGIN.md#color-classes-by-nature).

![The model with OntoUML class coloring enabled](tutorial/15-colored.png)

Save the model to keep the colors.

## How the screenshots are made

`tools/papyrus-tutorial/tutorial.sh` takes every screenshot of this tutorial
in a real Papyrus window:
1. It builds the features.
2. It installs them into a copy of Papyrus Desktop 7.1.0 from the update site.
3. It runs a small application in that Papyrus, which carries out each step
   and saves a picture of the window afterwards.

The application acts through Papyrus itself:
- it fills in and finishes the **New Papyrus Project** wizard;
- it draws with the requests the palette's **Class**, **Generalization** and
  **Association** tools send to the diagram;
- it shows the **Profile** tab of the Properties view;
- it runs the command behind **Validation → Validate model**;
- it runs **Enable OntoUML Class Coloring** from the **OntoUML** menu.

Names, stereotypes, the profile application and multiplicities are set
directly on the model, as the Properties view does. The context menus are not
shown, because macOS does not let an application capture its own pop-up
menus.

To take the screenshots again, run this on macOS with Papyrus in
`/Applications`, with what [plugin/build.sh](PAPYRUS_PLUGIN.md#for-developers)
needs:

```sh
tools/papyrus-tutorial/tutorial.sh
```

The script writes the pictures to `docs/tutorial`. It fails if validation does
not find exactly the number of OntoUML errors this tutorial shows: none, then
three, then none. Your Papyrus
installation is not changed.
