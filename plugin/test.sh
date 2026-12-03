#!/usr/bin/env bash
# Builds the feature, installs it into a fresh copy of Papyrus Desktop 7.1.0 with the p2 director,
# as a user would install it from the update site (AT-15), and runs the acceptance tests
# (AT-01 to AT-15) in that Papyrus. The report is target/plugin/test/acceptance.txt.
#
#   plugin/test.sh [-only AT-03,AT-16] [PAPYRUS_APP]
#
# AT-01..AT-15 run with the validation feature alone; AT-16..AT-26 then run with the coloring
# feature added.
#
# Papyrus opens a window while the tests run. /Applications/Papyrus.app is never changed.
set -euo pipefail
repo="$(cd "$(dirname "$0")/.." && pwd)"
only=()
if [[ "${1:-}" == "-only" ]]; then
    only=(-only "$2")
    shift 2
fi
papyrus="${1:-/Applications/Papyrus.app}"
work="$repo/target/plugin"
test="$work/test"

"$repo/plugin/build.sh" "$papyrus"
rm -rf "$test"
mkdir -p "$test/repo/plugins" "$test/bundle/classes"

# The CLI's findings on the distributed invalid model: AT-02 compares Papyrus with them.
(cd "$repo" && mvn -q -B exec:java "-Dexec.args=validate examples/invalid.uml rules" > "$test/cli-invalid.txt" 2>&1 || true)

# The test bundle, compiled against Papyrus and the feature's bundles.
version="$(ls "$work/repo/plugins" | sed -n 's/^org\.example\.ontouml\.validation\.core_\(.*\)\.jar$/\1/p')"
source="$repo/plugin/tests/org.example.ontouml.validation.papyrus.tests"
classpath="$(find "$papyrus/Contents/Eclipse/plugins" "$work/repo/plugins" -maxdepth 1 -name '*.jar' | tr '\n' ':')"
javac --release 21 -nowarn -encoding UTF-8 -cp "$classpath" -d "$test/bundle/classes" $(find "$source/src" -name '*.java')
cp "$source/plugin.xml" "$test/bundle/classes/"
sed "s/1\.0\.0\.qualifier/$version/" "$source/META-INF/MANIFEST.MF" > "$test/bundle/MANIFEST.MF"
jar --create --file "$test/repo/plugins/org.example.ontouml.validation.papyrus.tests_$version.jar" \
    --manifest "$test/bundle/MANIFEST.MF" -C "$test/bundle/classes" .

tool="$work/papyrus/Papyrus.app/Contents/MacOS/papyrus-desktop"
p2() {
    "$tool" -nosplash -consoleLog -data "$work/papyrus/workspace" "$@" >> "$test/p2.log" 2>&1 \
        || { cat "$test/p2.log" >&2; exit 1; }
}
p2 -application org.eclipse.equinox.p2.publisher.FeaturesAndBundlesPublisher \
    -metadataRepository "file:$test/site" -artifactRepository "file:$test/site" -source "$test/repo" -publishArtifacts

# A fresh Papyrus, then the feature from the update site, then (separately) the test bundle.
clone="$test/Papyrus.app"
cp -cR "$papyrus" "$clone" 2>/dev/null || cp -R "$papyrus" "$clone"
xattr -dr com.apple.quarantine "$clone" 2>/dev/null || true
eclipse="$clone/Contents/Eclipse"
p2 -application org.eclipse.equinox.p2.director -repository "file:$work/site" \
    -installIU org.example.ontouml.validation.feature.group \
    -destination "$eclipse" -profile org.eclipse.papyrus
p2 -application org.eclipse.equinox.p2.director -repository "file:$test/site" \
    -installIU org.example.ontouml.validation.papyrus.tests \
    -destination "$eclipse" -profile org.eclipse.papyrus

report="$test/acceptance.txt"
: > "$report"
run_suite() { # suite name; appends to the report
    local part="$test/acceptance-$1.txt"
    "$clone/Contents/MacOS/papyrus-desktop" -nosplash -consoleLog -clean -data "$test/workspace-$1" \
        -application org.example.ontouml.validation.papyrus.tests.app \
        -repo "$repo" -report "$part" -suite "$1" ${only[@]+"${only[@]}"} > "$test/papyrus-$1.log" 2>&1 || true
    if [[ ! -s "$part" ]]; then
        echo "FAIL $1: the acceptance tests did not run; see $test/papyrus-$1.log" | tee -a "$report" >&2
        tail -40 "$test/papyrus-$1.log" >&2
        return
    fi
    cat "$part" >> "$report"
}

# 1.0: validation alone. 1.1: the optional coloring feature added to it.
run_suite validation
p2 -application org.eclipse.equinox.p2.director -repository "file:$work/site" \
    -installIU org.example.ontouml.coloring.feature.group -destination "$eclipse" -profile org.eclipse.papyrus
run_suite coloring
grep -E "^(PASS|FAIL)" "$report" | cut -c1-200

# Removal, as Installation Details > Uninstall does: no bundle of either feature stays configured.
p2 -application org.eclipse.equinox.p2.director \
    -uninstallIU org.example.ontouml.coloring.feature.group,org.example.ontouml.validation.feature.group \
    -destination "$eclipse" -profile org.eclipse.papyrus
bundles="$eclipse/configuration/org.eclipse.equinox.simpleconfigurator/bundles.info"
if grep -E "^(org\.example\.ontouml\.(validation|coloring)\.(core|papyrus)|org\.eclipse\.epsilon|org\.apache\.commons\.collections)," "$bundles"; then
    echo "FAIL uninstall: bundles remain configured" | tee -a "$report" >&2
else
    echo "PASS uninstall: the features' bundles are no longer configured" | tee -a "$report"
fi
if grep -q "^FAIL" "$report"; then
    echo "Acceptance tests failed: $report" >&2
    exit 1
fi
echo "All acceptance tests passed: $report"
