#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
maven=(mvn -B -q "$@")
demo=target/smoke

"${maven[@]}" compile exec:java "-Dexec.args=generate profile/research.properties $demo"

for directory in "$demo" examples; do
    "${maven[@]}" exec:java "-Dexec.args=validate $directory/valid.uml rules"
    report="$demo/$(basename "$directory")-invalid.log"
    if "${maven[@]}" exec:java "-Dexec.args=validate $directory/invalid.uml rules" >"$report" 2>&1; then
        echo "Expected $directory/invalid.uml to fail validation" >&2
        exit 1
    fi
    for rule in PositivePriority RegistryIdRequired VerifiedTrace ExhaustiveDisjointPartition; do
        if ! grep -Eq "^(OCL|EVL) $rule " "$report"; then
            cat "$report" >&2
            exit 1
        fi
    done
    if [[ "$(grep -Ec '^(OCL|EVL) ' "$report")" != 4 ]]; then
        cat "$report" >&2
        exit 1
    fi
done
echo "Generated and distributed XMI samples passed the smoke test."
