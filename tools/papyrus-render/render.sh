#!/usr/bin/env bash
# Draws the specification's example figures with Papyrus itself and writes them to docs/examples/<id>.png.
#
#   tools/papyrus-render/render.sh [PAPYRUS_APP] [FIGURE_ID...]
#
# PAPYRUS_APP defaults to /Applications/Papyrus.app. It is never changed: the renderer is installed into a
# copy under target/papyrus-render. With figure ids, only those figures are drawn. Needs macOS, Maven,
# a JDK 21 javac and Google Chrome (for SVG to PNG).
set -euo pipefail
repo="$(cd "$(dirname "$0")/../.." && pwd)"
tool="$repo/tools/papyrus-render"
papyrus="/Applications/Papyrus.app"
if [[ $# -gt 0 && "$1" == *.app ]]; then papyrus="$1"; shift; fi
work="$repo/target/papyrus-render"
clone="$work/Papyrus.app"
eclipse="$clone/Contents/Eclipse"

# 1. A private copy of Papyrus (an APFS clone where possible, so it takes no space).
if [[ ! -d "$clone" ]]; then
    mkdir -p "$work"
    cp -cR "$papyrus" "$clone" 2>/dev/null || cp -R "$papyrus" "$clone"
    xattr -dr com.apple.quarantine "$clone" 2>/dev/null || true
fi

# 2. Compile the renderer against Papyrus's plug-ins and install it as a bundle of the copy.
classpath=$(find "$eclipse/plugins" -name '*.jar' ! -name 'org.example.ontouml.render*' | tr '\n' ':')
rm -rf "$work/bin" && mkdir -p "$work/bin"
# Classes are filled by the OntoUML coloring scheme (1.1), with the coloring feature's own calculator and painter.
core="$repo/src/main/java/org/example/ontouml/validation/core"
javac --release 21 -nowarn -cp "$classpath" -d "$work/bin" "$tool"/src/org/example/ontouml/render/*.java \
    "$repo"/src/main/java/org/example/ontouml/coloring/ClassColors.java \
    "$core"/NatureResolver.java "$core"/OntoUmlProfiles.java "$core"/ExecutionFailure.java \
    "$repo"/plugin/bundles/org.example.ontouml.coloring.papyrus/src/org/example/ontouml/coloring/papyrus/Painter.java
jar --create --file "$eclipse/plugins/org.example.ontouml.render_1.0.0.jar" --manifest "$tool/META-INF/MANIFEST.MF" \
    -C "$tool" plugin.xml -C "$work/bin" .
bundles="$eclipse/configuration/org.eclipse.equinox.simpleconfigurator/bundles.info"
grep -q org.example.ontouml.render "$bundles" \
    || echo 'org.example.ontouml.render,1.0.0,plugins/org.example.ontouml.render_1.0.0.jar,4,false' >> "$bundles"

# 3. The example models, one per figure, from examples/spec/figures.txt.
(cd "$repo" && mvn -q compile exec:java \
    "-Dexec.args=spec-figures examples/spec/figures.txt examples/OntoUML.profile.uml examples/spec")

# 4. Draw each figure in Papyrus and export it as SVG; the diagrams are saved beside the models.
#    -clean makes the OSGi framework read the renderer's manifest again.
rm -rf "$work/svg"
"$clone/Contents/MacOS/papyrus-desktop" -clean -nosplash -consoleLog -data "$work/workspace" \
    -application org.example.ontouml.render.app \
    "$repo/examples/spec/figures.txt" "$repo/examples/spec" "$work/svg" "$@" > "$work/render.log" 2>&1 \
    || { grep -E "^FAILED" "$work/render.log" >&2; echo "See $work/render.log" >&2; exit 1; }
grep -c "^Rendered" "$work/render.log" | sed 's/$/ figures drawn/'

# 5. PNGs at twice the size, cropped to the drawing.
"$tool/rasterize.sh" "$repo/docs/examples" "$work"/svg/*.svg
