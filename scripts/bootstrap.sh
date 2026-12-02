#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
base=https://download.eclipse.org/releases/2025-06/202506111000/plugins
cache=target/eclipse-bundles
mkdir -p "$cache"

while read -r name version; do
    jar="$cache/${name}_${version}.jar"
    if [[ ! -f "$jar" ]]; then
        curl --fail --location --silent --show-error --retry 2 \
            "$base/${name}_${version}.jar" -o "$jar.part"
        mv "$jar.part" "$jar"
    fi
    mvn -B -q "$@" org.apache.maven.plugins:maven-install-plugin:3.1.4:install-file \
        "-Dfile=$jar" -DgroupId=local.eclipse.simrel "-DartifactId=$name" \
        "-Dversion=$version" -Dpackaging=jar -DgeneratePom=true
done < scripts/eclipse-bundles.txt
