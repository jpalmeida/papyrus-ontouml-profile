#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
maven=(mvn -B -q "$@")
demo=target/smoke

# Every rule in rules/ fails at least once in invalid.uml, and so does UML's own well-formedness
# check (three problems with the association that has no ends). The count covers every finding,
# including the rules that fail more than once, because several rules of the specification overlap
# (see the comments in Examples.java).
rules=($(sed -nE 's/^[[:space:]]*(constraint|inv)[[:space:]]+([A-Za-z]+).*/\2/p' rules/ontouml.evl rules/ontouml.ocl | sort -u) wellFormedness)
expected=105

"${maven[@]}" compile exec:java "-Dexec.args=generate profile/ontouml.properties $demo"

for directory in "$demo" examples; do
    "${maven[@]}" exec:java "-Dexec.args=validate $directory/valid.uml rules"
    report="$demo/$(basename "$directory")-invalid.log"
    if "${maven[@]}" exec:java "-Dexec.args=validate $directory/invalid.uml rules" >"$report" 2>&1; then
        echo "Expected $directory/invalid.uml to fail validation" >&2
        exit 1
    fi
    for rule in "${rules[@]}"; do
        if ! grep -Eq "^(OCL|EVL|UML) $rule " "$report"; then
            echo "Missing finding for $rule in $directory/invalid.uml" >&2
            cat "$report" >&2
            exit 1
        fi
    done
    if [[ "$(grep -Ec '^(OCL|EVL|UML) ' "$report")" != "$expected" ]]; then
        echo "Expected $expected findings in $directory/invalid.uml" >&2
        cat "$report" >&2
        exit 1
    fi
done
echo "Generated and distributed XMI samples passed the smoke test."
