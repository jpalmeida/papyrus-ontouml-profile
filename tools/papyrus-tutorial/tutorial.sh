#!/usr/bin/env bash
# Takes the screenshots of docs/TUTORIAL.md: builds the OntoUML features, installs them into a copy
# of Papyrus Desktop 7.1.0 with the p2 director, as a modeler would from the update site, and runs a
# small application in that Papyrus that carries out each step of the tutorial through Papyrus's own
# wizard, diagram tools, Properties view and validation command, saving a picture of the window.
#
#   tools/papyrus-tutorial/tutorial.sh [PAPYRUS_APP]
#
# With REUSE=1, the Papyrus copy of the previous run is kept and only the application is rebuilt.
#
# Writes docs/tutorial/*.png. Papyrus opens a window while it runs; /Applications/Papyrus.app is
# never changed. Needs what plugin/build.sh needs.
set -euo pipefail
repo="$(cd "$(dirname "$0")/../.." && pwd)"
tool="$repo/tools/papyrus-tutorial"
papyrus="/Applications/Papyrus.app"
if [[ $# -gt 0 && "$1" == *.app ]]; then papyrus="$1"; shift; fi
work="$repo/target/papyrus-tutorial"
clone="$work/Papyrus.app"
eclipse="$clone/Contents/Eclipse"

if [[ "${REUSE:-}" != 1 || ! -d "$clone" ]]; then
mkdir -p "$repo/target"
"$repo/plugin/build.sh" "$papyrus" > "$work.build.log" 2>&1 || { tail -20 "$work.build.log" >&2; exit 1; }
rm -rf "$work" && mkdir -p "$work"
cp -cR "$papyrus" "$clone" 2>/dev/null || cp -R "$papyrus" "$clone"
xattr -dr com.apple.quarantine "$clone" 2>/dev/null || true
"$clone/Contents/MacOS/papyrus-desktop" -nosplash -consoleLog -data "$work/p2-workspace" \
    -application org.eclipse.equinox.p2.director -repository "file:$repo/target/plugin/site" \
    -installIU org.example.ontouml.validation.feature.group,org.example.ontouml.coloring.feature.group \
    -destination "$eclipse" -profile org.eclipse.papyrus > "$work/p2.log" 2>&1 \
    || { cat "$work/p2.log" >&2; exit 1; }
fi

rm -rf "$work/bin" "$work/workspace" && mkdir -p "$work/bin"
classpath=$(find "$eclipse/plugins" -name '*.jar' | tr '\n' ':')
javac --release 21 -nowarn -encoding UTF-8 -cp "$classpath" -d "$work/bin" "$tool"/src/org/example/ontouml/tutorial/*.java
jar --create --file "$eclipse/plugins/org.example.ontouml.tutorial_1.0.0.jar" --manifest "$tool/META-INF/MANIFEST.MF" \
    -C "$tool" plugin.xml -C "$work/bin" .
bundles="$eclipse/configuration/org.eclipse.equinox.simpleconfigurator/bundles.info"
grep -q org.example.ontouml.tutorial "$bundles" \
    || echo 'org.example.ontouml.tutorial,1.0.0,plugins/org.example.ontouml.tutorial_1.0.0.jar,4,false' >> "$bundles"

mkdir -p "$repo/docs/tutorial"
"$clone/Contents/MacOS/papyrus-desktop" -clean -nosplash -consoleLog -data "$work/workspace" \
    -application org.example.ontouml.tutorial.app "$repo" "$repo/docs/tutorial" "$@" > "$work/tutorial.log" 2>&1 || true
grep -E "^(SHOT|STEP|FAILED|NOTE)" "$work/tutorial.log" || true
if grep -q "^FAILED" "$work/tutorial.log"; then
    echo "See $work/tutorial.log" >&2
    exit 1
fi
