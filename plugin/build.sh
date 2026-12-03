#!/usr/bin/env bash
# Builds the OntoUML validation feature for Papyrus and publishes it as a p2 update site.
#
#   plugin/build.sh [PAPYRUS_APP]
#
# The target platform is a Papyrus Desktop 7.1.0 RCP (build 7.1.0.202511140857), by default
# /Applications/Papyrus.app. It is never changed: the bundles compile against its plug-ins, and the
# p2 publisher runs in a private APFS clone of it under target/plugin. The third-party bundles that
# Papyrus lacks are downloaded once and checked against plugin/thirdparty.txt.
#
# Output: target/plugin/site, a p2 repository with the features org.example.ontouml.validation (1.0)
# and the optional org.example.ontouml.coloring (1.1), and
# the same repository zipped as target/plugin/ontouml-validation-site.zip.
# Needs macOS, a JDK 21 or newer, Maven 3.9 and curl (the CLI build's prerequisites).
set -euo pipefail
repo="$(cd "$(dirname "$0")/.." && pwd)"
plugin="$repo/plugin"
papyrus="${1:-/Applications/Papyrus.app}"
eclipse="$papyrus/Contents/Eclipse"
work="$repo/target/plugin"
pin=7.1.0.202511140857

if [[ ! -f "$eclipse/plugins/org.eclipse.papyrus.infra.services.validation_$pin.jar" ]]; then
    echo "Expected Papyrus Desktop 7.1.0 (build $pin) at $papyrus" >&2
    exit 1
fi

# The qualifier is the time of the last commit, so a rebuild of the same commit is identical.
qualifier="v$(TZ=UTC git -C "$repo" log -1 --format=%cd --date=format-local:%Y%m%d%H%M 2>/dev/null || echo 000000000000)"
version="1.0.0.$qualifier"
rm -rf "$work/build" "$work/site" "$work/repo"
mkdir -p "$work/build" "$work/thirdparty" "$work/repo/plugins" "$work/repo/features"

# 1. The rule inventory check and the generated constraint descriptors, from the CLI build.
(cd "$repo" && mvn -q -B compile exec:java "-Dexec.args=inventory-check rules" \
    && mvn -q -B exec:java "-Dexec.args=plugin-xml rules plugin/bundles/org.example.ontouml.validation.papyrus/plugin.xml.in $work/build/papyrus/plugin.xml")

# 2. Third-party bundles, pinned.
thirdparty=()
while read -r name bundle_version license url sha; do
    [[ -z "$name" || "$name" == \#* ]] && continue
    jar="$work/thirdparty/${name}_${bundle_version}.jar"
    if [[ ! -f "$jar" ]]; then
        curl --fail --location --silent --show-error --retry 2 "$url" -o "$jar.part"
        mv "$jar.part" "$jar"
    fi
    if [[ "$(shasum -a 256 "$jar" | cut -d' ' -f1)" != "$sha" ]]; then
        echo "Checksum mismatch for $jar" >&2
        exit 1
    fi
    cp "$jar" "$work/repo/plugins/"
    thirdparty+=("$name $bundle_version")
done < "$plugin/thirdparty.txt"

classpath="$(find "$eclipse/plugins" -maxdepth 1 -name '*.jar' | tr '\n' ':')$(find "$work/thirdparty" -name '*.jar' | tr '\n' ':')"

manifest() { # source manifest, output
    sed "s/1\.0\.0\.qualifier/$version/" "$1" > "$2"
}

# 3. The validation core: the shared engine, resolver and rules, compiled from the CLI's sources.
core="$work/build/core"
mkdir -p "$core/classes/rules" "$core/META-INF"
javac --release 17 -nowarn -encoding UTF-8 -cp "$classpath" -d "$core/classes" \
    "$repo"/src/main/java/org/example/ontouml/validation/core/*.java
cp "$repo"/rules/ontouml.ocl "$repo"/rules/ontouml.evl "$repo"/rules/ontouml.rules.json \
    "$repo"/rules/ontouml.rules.overlay.json "$core/classes/rules/"
cp "$repo/LICENSE" "$core/classes/LICENSE"
manifest "$plugin/bundles/org.example.ontouml.validation.core/META-INF/MANIFEST.MF" "$core/META-INF/MANIFEST.MF"
jar --create --file "$work/repo/plugins/org.example.ontouml.validation.core_$version.jar" \
    --manifest "$core/META-INF/MANIFEST.MF" -C "$core/classes" .

# 4. The Papyrus adapter.
adapter="$work/build/papyrus"
mkdir -p "$adapter/classes" "$adapter/META-INF"
javac --release 21 -nowarn -encoding UTF-8 -cp "$core/classes:$classpath" -d "$adapter/classes" \
    $(find "$plugin/bundles/org.example.ontouml.validation.papyrus/src" -name '*.java')
cp "$adapter/plugin.xml" "$adapter/classes/plugin.xml"
cp "$repo/LICENSE" "$adapter/classes/LICENSE"
manifest "$plugin/bundles/org.example.ontouml.validation.papyrus/META-INF/MANIFEST.MF" "$adapter/META-INF/MANIFEST.MF"
jar --create --file "$work/repo/plugins/org.example.ontouml.validation.papyrus_$version.jar" \
    --manifest "$adapter/META-INF/MANIFEST.MF" -C "$adapter/classes" .

# 5. The optional coloring adapter (1.1): the UI-independent calculator and the Papyrus service.
coloring_version="1.1.0.$qualifier"
coloring="$work/build/coloring"
mkdir -p "$coloring/classes" "$coloring/META-INF"
javac --release 21 -nowarn -encoding UTF-8 -cp "$core/classes:$classpath" -d "$coloring/classes" \
    "$repo"/src/main/java/org/example/ontouml/coloring/*.java \
    $(find "$plugin/bundles/org.example.ontouml.coloring.papyrus/src" -name '*.java')
cp "$plugin/bundles/org.example.ontouml.coloring.papyrus/plugin.xml" "$repo/LICENSE" "$coloring/classes/"
sed "s/1\.1\.0\.qualifier/$coloring_version/" "$plugin/bundles/org.example.ontouml.coloring.papyrus/META-INF/MANIFEST.MF" \
    > "$coloring/META-INF/MANIFEST.MF"
jar --create --file "$work/repo/plugins/org.example.ontouml.coloring.papyrus_$coloring_version.jar" \
    --manifest "$coloring/META-INF/MANIFEST.MF" -C "$coloring/classes" .

# 6. The features, listing the exact bundle versions.
ruleset=$(python3 -c "import json,sys; d=json.load(open(sys.argv[1]))['ruleSet']; print(d['version'])" "$repo/rules/ontouml.rules.json")
profiles=$(python3 -c "import json,sys; print(', '.join(json.load(open(sys.argv[1]))['ruleSet']['profiles']))" "$repo/rules/ontouml.rules.json")
feature() { # id, version, then "bundle version" entries
    local id="$1" feature_version="$2" plugins="" dir="$work/build/feature-$1"
    shift 2
    for entry in "$@"; do
        set -- $entry
        plugins+="   <plugin id=\"$1\" version=\"$2\" unpack=\"false\"/>"$'\n'
    done
    mkdir -p "$dir"
    python3 - "$plugin/features/$id/feature.xml" "$dir/feature.xml" "$feature_version" "$plugins" "$ruleset" "$profiles" <<'PY'
import re, sys
source, target, version, plugins, ruleset, profiles = sys.argv[1:]
text = open(source, encoding="utf-8").read()
text = re.sub(r'version="1\.[01]\.0\.qualifier"', f'version="{version}"', text, count=1).replace("@PLUGINS@\n", plugins)
text = text.replace("@RULESET@", ruleset).replace("@PROFILES@", profiles)
open(target, "w", encoding="utf-8").write(text)
PY
    cp "$repo/LICENSE" "$dir/"
    echo "$dir"
}
dir=$(feature org.example.ontouml.validation "$version" "org.example.ontouml.validation.core $version" \
    "org.example.ontouml.validation.papyrus $version" "${thirdparty[@]}")
cp "$repo/THIRD_PARTY_NOTICES.md" "$repo/third-party/EPL-2.0.txt" "$dir/"
cp "$repo/third-party/commons-collections-3.2.2/META-INF/LICENSE.txt" "$dir/commons-collections-LICENSE.txt"
cp "$repo/third-party/commons-collections-3.2.2/META-INF/NOTICE.txt" "$dir/commons-collections-NOTICE.txt"
(cd "$dir" && jar --create --file "$work/repo/features/org.example.ontouml.validation_$version.jar" .)
dir=$(feature org.example.ontouml.coloring "$coloring_version" "org.example.ontouml.coloring.papyrus $coloring_version")
(cd "$dir" && jar --create --file "$work/repo/features/org.example.ontouml.coloring_$coloring_version.jar" .)

# 7. Publish the p2 repository with Papyrus's own publisher, in a private clone of Papyrus.
clone="$work/papyrus/Papyrus.app"
if [[ ! -d "$clone" ]]; then
    mkdir -p "$work/papyrus"
    cp -cR "$papyrus" "$clone" 2>/dev/null || cp -R "$papyrus" "$clone"
    xattr -dr com.apple.quarantine "$clone" 2>/dev/null || true
fi
launcher="$clone/Contents/MacOS/papyrus-desktop"
site="file:$work/site"
"$launcher" -nosplash -consoleLog -data "$work/papyrus/workspace" \
    -application org.eclipse.equinox.p2.publisher.FeaturesAndBundlesPublisher \
    -metadataRepository "$site" -artifactRepository "$site" -source "$work/repo" \
    -compress -publishArtifacts > "$work/publish.log" 2>&1 \
    || { cat "$work/publish.log" >&2; exit 1; }
"$launcher" -nosplash -consoleLog -data "$work/papyrus/workspace" \
    -application org.eclipse.equinox.p2.publisher.CategoryPublisher \
    -metadataRepository "$site" -categoryDefinition "file:$plugin/site/category.xml" \
    -categoryQualifier -compress >> "$work/publish.log" 2>&1 \
    || { cat "$work/publish.log" >&2; exit 1; }
rm -f "$work/ontouml-validation-site.zip"
(cd "$work/site" && zip -q -r "$work/ontouml-validation-site.zip" .)
echo "Published org.example.ontouml.validation $version and org.example.ontouml.coloring $coloring_version to $work/site"
echo "and to the archive $work/ontouml-validation-site.zip"
