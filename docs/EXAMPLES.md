# The specification's examples, drawn in Papyrus

Each diagram below redraws an example figure of the OntoUML specification (2026-12-02), chapters 10 to 13, with the profile in Papyrus 7.1. Papyrus itself drew and exported every diagram: no image was edited by hand. They show what the specification's examples look like when you model them with this profile.

The models are in [examples/spec](../examples/spec). Each figure has a `.uml` model with its diagram in the `.notation` and `.di` files beside it, so you can open it in Papyrus. Under each diagram is the result of validating its model. Most models pass. Some figures fail because they show only part of a model, such as roles without the kind they specialize, and the two figures that illustrate violations fail as intended.

Where a figure omits something the rules require, such as the natures a non-sortal is restricted to, the model adds it as the figure's examples imply. The diagrams show a class's tag values only where the specification's figure does. Papyrus places association labels its own way, so their positions differ from the specification's figures.

Classes are filled by the OntoUML class color scheme of the optional coloring feature: each class gets the color of its effective nature, in the main tone for an ultimate sortal and the light tone otherwise, and gray when its natures do not give one color. See [Color classes by nature](PAPYRUS_PLUGIN.md#color-classes-by-nature). Coloring is enabled in each example's `.notation` file, so with the coloring feature installed the colors stay up to date as you edit an example. Without the feature, the diagrams keep these fills.

To redraw the diagrams, see [Regenerate the diagrams](#regenerate-the-diagrams).

## Endurants (chapter 10)

### «kind»

![«kind»](examples/kind.png)

Passes validation. Model: [kind.uml](../examples/spec/kind.uml).

### «collective»

![«collective»](examples/collective.png)

Passes validation. Model: [collective.uml](../examples/spec/collective.uml).

### «quantity»

![«quantity»](examples/quantity.png)

Passes validation. Model: [quantity.uml](../examples/spec/quantity.uml).

### «relator»

![«relator»](examples/relator.png)

Fails validation: the figure leaves out the kind that Employer and Employee specialize, so they specialize no ultimate sortal and have no nature. Model: [relator.uml](../examples/spec/relator.uml).

### «intrinsicMode»

![«intrinsicMode»](examples/intrinsicMode.png)

Passes validation. Model: [intrinsicMode.uml](../examples/spec/intrinsicMode.uml).

### «extrinsicMode»

![«extrinsicMode»](examples/extrinsicMode.png)

Passes validation. Model: [extrinsicMode.uml](../examples/spec/extrinsicMode.uml).

### «quality»

![«quality»](examples/quality.png)

Fails validation: «category» Physical Object is drawn as a concrete class with no sortal under it. Model: [quality.uml](../examples/spec/quality.uml).

### «subkind»

![«subkind»](examples/subkind.png)

Passes validation. Model: [subkind.uml](../examples/spec/subkind.uml).

### «role»

![«role»](examples/role.png)

Passes validation. Model: [role.uml](../examples/spec/role.uml).

### «phase»

![«phase»](examples/phase.png)

Passes validation. Model: [phase.uml](../examples/spec/phase.uml).

### «category»

![«category»](examples/category.png)

Passes validation. Model: [category.uml](../examples/spec/category.uml).

### «roleMixin»

![«roleMixin»](examples/roleMixin.png)

Passes validation. Model: [roleMixin.uml](../examples/spec/roleMixin.uml).

### «phaseMixin»

![«phaseMixin»](examples/phaseMixin.png)

Fails validation: the figure shows no sortal under the phase mixins and their categories. Model: [phaseMixin.uml](../examples/spec/phaseMixin.uml).

### «mixin»

![«mixin»](examples/mixin.png)

Passes validation. Model: [mixin.uml](../examples/spec/mixin.uml).

### «material»

![«material»](examples/material.png)

Fails validation: «category» Property is drawn as a concrete class with no sortal under it. Model: [material.uml](../examples/spec/material.uml).

### «characterization»

![«characterization»](examples/characterization.png)

Passes validation. Model: [characterization.uml](../examples/spec/characterization.uml).

### «mediation»

![«mediation»](examples/mediation.png)

Passes validation. Model: [mediation.uml](../examples/spec/mediation.uml).

### «externalDependence»

![«externalDependence»](examples/externalDependence.png)

Passes validation. Model: [externalDependence.uml](../examples/spec/externalDependence.uml).

### «comparative»

![«comparative»](examples/comparative.png)

Passes validation. Model: [comparative.uml](../examples/spec/comparative.uml).

### «componenthood»

![«componenthood»](examples/componenthood.png)

Passes validation. Model: [componenthood.uml](../examples/spec/componenthood.uml).

### «membership»

![«membership»](examples/membership.png)

Passes validation. Model: [membership.uml](../examples/spec/membership.uml).

### «subCollection»

![«subCollection»](examples/subCollection.png)

Passes validation. Model: [subCollection.uml](../examples/spec/subCollection.uml).

### «subQuantity»

![«subQuantity»](examples/subQuantity.png)

Passes validation. Model: [subQuantity.uml](../examples/spec/subQuantity.uml).

### «constitution»

![«constitution»](examples/constitution.png)

Passes validation. Model: [constitution.uml](../examples/spec/constitution.uml).

## Events (chapter 11)

### «event»

![«event»](examples/event.png)

Passes validation. Model: [event.uml](../examples/spec/event.uml).

### «historicalRole»

![«historicalRole»](examples/historicalRole.png)

Passes validation. Model: [historicalRole.uml](../examples/spec/historicalRole.uml).

### «historicalRoleMixin»

![«historicalRoleMixin»](examples/historicalRoleMixin.png)

Fails validation, and shows an inconsistency in the specification: its OCL for `historicalRoleMustParticipateInEvent` requires each «historicalRole» to have its own «participation», while the figure connects only the mixin. The validator follows the OCL. Model: [historicalRoleMixin.uml](../examples/spec/historicalRoleMixin.uml).

### «historicalDependence»

![«historicalDependence»](examples/historicalDependence.png)

Passes validation. Model: [historicalDependence.uml](../examples/spec/historicalDependence.uml).

### «participation»

![«participation»](examples/participation.png)

Passes validation. Model: [participation.uml](../examples/spec/participation.uml).

### «creation»

![«creation»](examples/creation.png)

Passes validation. Model: [creation.uml](../examples/spec/creation.uml).

### «termination»

![«termination»](examples/termination.png)

Fails validation: the «phase» Repealed Piece of Legislation is not in a partition of phases. Model: [termination.uml](../examples/spec/termination.uml).

### «manifestation»

![«manifestation»](examples/manifestation.png)

Passes validation. Model: [manifestation.uml](../examples/spec/manifestation.uml).

### «change»

![«change»](examples/change.png)

Fails validation: the «phase» Senior Employee specializes a «role», which the specification's allowed-supertype lists forbid, and it is not in a partition of phases. Model: [change.uml](../examples/spec/change.uml).

### «structural»

![«structural»](examples/structural.png)

Passes validation. Model: [structural.uml](../examples/spec/structural.uml).

### «temporal»

![«temporal»](examples/temporal.png)

Passes validation. Model: [temporal.uml](../examples/spec/temporal.uml).

### «participational»

![«participational»](examples/participational.png)

Passes validation. Model: [participational.uml](../examples/spec/participational.uml).

## Situations (chapter 12)

### «situation»

![«situation»](examples/situation.png)

Passes validation. Model: [situation.uml](../examples/spec/situation.uml).

### «triggering»

![«triggering»](examples/triggering.png)

Passes validation. Model: [triggering.uml](../examples/spec/triggering.uml).

### «bringingAbout»

![«bringingAbout»](examples/bringingAbout.png)

Passes validation. Model: [bringingAbout.uml](../examples/spec/bringingAbout.uml).

### «presence»

![«presence»](examples/presence.png)

Passes validation. Model: [presence.uml](../examples/spec/presence.uml).

## Higher-order types (chapter 13)

### «instantiation»

![«instantiation»](examples/instantiation.png)

Fails validation: «category» Hazardous Situation is drawn as a concrete class with no sortal under it. Model: [instantiation.uml](../examples/spec/instantiation.uml).

### Generalization sets with a powertype

![Generalization sets with a powertype](examples/powertype.png)

Passes validation. Model: [powertype.uml](../examples/spec/powertype.uml).

## Rule violations

### Violation: a rigid sortal specializing an anti-rigid one

![Violation: a rigid sortal specializing an anti-rigid one](examples/rigidSortalCantSpecializeAntiRigid.png)

Fails validation, as intended. Model: [rigidSortalCantSpecializeAntiRigid.uml](../examples/spec/rigidSortalCantSpecializeAntiRigid.uml).

### Violation: an ultimate sortal specializing another sortal

![Violation: an ultimate sortal specializing another sortal](examples/ultimateSortalCantSpecializeAnotherSortal.png)

Fails validation, as intended. The figure uses «mode», which the profile does not have; this model uses «intrinsicMode». Model: [ultimateSortalCantSpecializeAnotherSortal.uml](../examples/spec/ultimateSortalCantSpecializeAnotherSortal.uml).

## Regenerate the diagrams

[tools/papyrus-render](../tools/papyrus-render) holds a small Eclipse application that runs inside Papyrus. For each figure it opens the model, creates a class diagram with Papyrus's own diagram code, places the classes where [figures.txt](../examples/spec/figures.txt) says, fills them with the coloring feature's own calculator, and exports the diagram with Papyrus's image export. On macOS, with Papyrus in /Applications, run:

```sh
tools/papyrus-render/render.sh
```

The script leaves your Papyrus installation unchanged: it installs the renderer into a copy under `target/papyrus-render`. It regenerates the models from figures.txt, draws them, and writes the images to `docs/examples`, using Google Chrome to turn the SVG exports into PNG. Give figure ids to draw only those figures, and a path to another Papyrus.app as the first argument to use it instead.
