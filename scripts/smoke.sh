#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
maven=(mvn -B -q "$@")
demo=target/smoke

# Every rule of the specification, plus the added restrictedToNotEmpty and
# ultimateSortalRestrictedToItsNature, fails in invalid.uml: once each, except
# sortalMustSpecializeUltimateSortal (Orphan and Hybrid) and restrictedToNotEmpty (Unspecified and
# Orphan, which has no ultimate sortal to inherit natures from).
rules=(
    classesMustHaveExactlyOneStereotype orderCompatibleSpecialization
    sortalMustSpecializeUltimateSortal restrictionCompatibleSpecialization
    nonTypeClassesHaveOrderOneAndPowertypeFalse rigidSortalCantSpecializeAntiRigid
    ultimateSortalCantSpecializeAnotherSortal exclusiveTypeNatureImpliesHighOrderOrOrderless
    mixedTypeNatureImpliesOrderless mixedTypeNatureImpliesIsPowertypeFalse
    typeOrderedAndRestrictedToType antiRigidNonSortalCannotSpecializeAbstractOrEvent
    antiRigidSortalCannotSpecializeAbstractOrEvent cantSpecializeMoreThanOneUltimateSortal
    restrictedToNotEmpty ultimateSortalRestrictedToItsNature
)
expected=18

"${maven[@]}" compile exec:java "-Dexec.args=generate profile/ontouml.properties $demo"

for directory in "$demo" examples; do
    "${maven[@]}" exec:java "-Dexec.args=validate $directory/valid.uml rules"
    report="$demo/$(basename "$directory")-invalid.log"
    if "${maven[@]}" exec:java "-Dexec.args=validate $directory/invalid.uml rules" >"$report" 2>&1; then
        echo "Expected $directory/invalid.uml to fail validation" >&2
        exit 1
    fi
    for rule in "${rules[@]}"; do
        if ! grep -Eq "^(OCL|EVL) $rule " "$report"; then
            echo "Missing finding for $rule in $directory/invalid.uml" >&2
            cat "$report" >&2
            exit 1
        fi
    done
    if [[ "$(grep -Ec '^(OCL|EVL) ' "$report")" != "$expected" ]]; then
        echo "Expected $expected findings in $directory/invalid.uml" >&2
        cat "$report" >&2
        exit 1
    fi
done
echo "Generated and distributed XMI samples passed the smoke test."
