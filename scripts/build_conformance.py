"""Builds docs/conformance.html: traces every stereotype, tag, constraint and allowed-type/end
section of the OntoUML specification (LaTeX sources) to its implementation in this repository.

Usage: build_conformance.py SPEC_DIR REPO_DIR OUT_HTML INVALID_LOG VALID_LOG COMMIT

SPEC_DIR is the specification's LaTeX project. INVALID_LOG and VALID_LOG hold the validator's
output for examples/invalid.uml and examples/valid.uml. See "Regenerate the conformance report"
in README.md.

Fails (exit 1) if any specification item has no traced implementation, if a traced rule does not
exist in the rule files, or if a traced rule never fires on examples/invalid.uml.
"""
import datetime
import html
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

SPEC, REPO, OUT, INVALID_LOG, VALID_LOG = map(Path, sys.argv[1:6])
COMMIT = sys.argv[6]
CHAPTERS = ["10_Endurants.tex", "11_Events.tex", "12_Situations.tex", "13_Multi.tex"]
XMI = "{http://www.omg.org/spec/XMI/20131001}"

problems = []


def fail(message):
    problems.append(message)


# ------------------------------------------------------------------------------------------------
# LaTeX helpers
# ------------------------------------------------------------------------------------------------

def clean(text):
    text = "\n".join(l for l in text.split("\n") if not l.lstrip().startswith("%"))
    text = re.sub(r"(?<!\\)%.*", "", text)
    text = re.sub(r"\\begin\{figure\}.*?\\end\{figure\}", "", text, flags=re.S)
    text = re.sub(r"\\hyperref\[[^\]]*\]\{([^}]*)\}", r"\1", text)
    for _ in range(3):
        text = re.sub(r"\\(?:textbf|texttt|textit|emph)\{([^{}]*)\}", r"\1", text)
    text = re.sub(r"\\(?:autoref|ref|cite)\{[^}]*\}", "", text)
    text = re.sub(r"\\(?:begin|end)\{itemize\}", "", text)
    text = text.replace("\\item", "•").replace("\\_", "_").replace("\\{", "{").replace("\\}", "}")
    text = text.replace("\\-", "").replace("---", "—").replace("--", "–").replace("\\FloatBarrier", "")
    text = re.sub(r"\\phantomsection|\\label\{[^}]*\}", "", text)
    return re.sub(r"\s+", " ", text).strip()


def stereotype_key(title):
    title = title.strip()
    m = re.match(r"«(\w+)»", title)
    if m:
        return m.group(1)
    return {"Rigid Sortal": "RigidSortal", "Generalization Sets": "GeneralizationSet"}.get(title, title)


# ------------------------------------------------------------------------------------------------
# Specification
# ------------------------------------------------------------------------------------------------

spec_constraints = []      # dicts: name, label, kind, file, line, section, prose, ocl
spec_sections = {}         # stereotype -> (file, line, active)
spec_allowed = {}          # (stereotype, "Allowed Supertypes"|...) -> (file, line, text)

for chapter in CHAPTERS:
    lines = (SPEC / chapter).read_text(encoding="utf-8").split("\n")
    subsection = None
    subsub = None
    i = 0
    while i < len(lines):
        raw = lines[i]
        commented = raw.lstrip().startswith("%")
        m = re.match(r"\s*%?\s*\\subsection\{(.*)\}\s*$", raw)
        if m:
            key = stereotype_key(m.group(1))
            if not commented:
                subsection, subsub = key, None
            spec_sections.setdefault(key, (chapter, i + 1, not commented))
            i += 1
            continue
        if not commented and re.match(r"\s*\\section\{", raw):
            subsection, subsub = None, None
        m = re.match(r"\s*\\subsubsection\{(.*)\}\s*$", raw)
        if m and not commented:
            subsub = m.group(1)
            if subsub in ("Allowed Supertypes", "Allowed Subtypes", "Allowed Ends"):
                j = i + 1
                body = []
                while j < len(lines) and not re.match(r"\s*\\(sub)*section\{", lines[j]):
                    body.append(lines[j])
                    j += 1
                spec_allowed[(subsection, subsub)] = (chapter, i + 1, clean("\n".join(body)))
            i += 1
            continue
        if not commented and "\\begin{constraint}" in raw:
            start = i
            block = []
            while "\\end{constraint}" not in lines[i]:
                block.append(lines[i])
                i += 1
            text = "\n".join(block)
            label = re.search(r"\\label\{([^}]*)\}", text).group(1)
            ocl = re.search(r"\\begin\{lstlisting\}\[language=OCL\]\n(.*?)\\end\{lstlisting\}", text, re.S)
            ocl = ocl.group(1).rstrip() if ocl else ""
            inv = re.search(r"^\s*inv\s+(\w+)", ocl, re.M)
            derive = re.search(r"^\s*derive\s+(\w+)", ocl, re.M)
            name = inv.group(1) if inv else derive.group(1) if derive else label.replace("constraint:", "")
            prose = text.split("\\begin{lstlisting}")[0]
            prose = re.sub(r"\\begin\{constraint\}|\\label\{[^}]*\}", "", prose)
            spec_constraints.append({
                "name": name, "label": label.replace("constraint:", ""),
                "kind": "derivation" if derive else "OCL" if inv else "prose only",
                "file": chapter, "line": start + 1, "section": subsection, "prose": clean(prose), "ocl": ocl})
        i += 1

# Nature literals and named sets, from the restrictedTo section.
endurants = (SPEC / "10_Endurants.tex").read_text(encoding="utf-8")
literal_block = endurants[endurants.index("\\subsubsection{\\texttt{restrictedTo}}"):endurants.index("\\subsubsection{\\texttt{order}}")]
spec_literals = [l.replace("\\_", "_") for l in re.findall(r"\\item \\texttt\{([A-Z\\_]+)\}", literal_block)]


def line_of(chapter, needle):
    for n, line in enumerate((SPEC / chapter).read_text(encoding="utf-8").split("\n"), 1):
        if needle in line and not line.lstrip().startswith("%"):
            return f"{chapter}:{n}"
    return chapter


# ------------------------------------------------------------------------------------------------
# Implementation
# ------------------------------------------------------------------------------------------------

profile_root = ET.parse(REPO / "examples/OntoUML.profile.uml").getroot()
by_id = {e.get(XMI + "id"): e for e in profile_root.iter() if e.get(XMI + "id")}
impl_stereotypes = {}
impl_literals = []
for e in profile_root.iter("packagedElement"):
    kind = e.get(XMI + "type")
    if kind == "uml:Stereotype":
        attrs = {}
        metaclass = None
        for a in e.findall("ownedAttribute"):
            if a.get("name").startswith("base_"):
                metaclass = a.get("name")[5:]
                continue
            low, up, default = a.find("lowerValue"), a.find("upperValue"), a.find("defaultValue")
            type_ref = a.get("type") or a.find("type").get("href")
            attrs[a.get("name")] = {
                "type": type_ref.split("#")[-1].replace("_OntoUML.", ""),
                "lower": low.get("value", "0") if low is not None else "1",
                "upper": up.get("value", "1") if up is not None else "1",
                "default": default.get("value") if default is not None else None}
        annotations = {a.get("source").split("/")[-1]: {d.get("key"): d.get("value") for d in a.findall("details")}
                       for a in e.findall("eAnnotations") if a.get("source", "").startswith("org.example.profile")}
        impl_stereotypes[e.get("name")] = {
            "abstract": e.get("isAbstract") == "true",
            "parents": [by_id[g.get("general")].get("name") for g in e.findall("generalization")],
            "metaclass": metaclass, "attrs": attrs, "annotations": annotations}
    elif kind == "uml:Enumeration" and e.get("name") == "OntologicalNature":
        impl_literals = [l.get("name") for l in e.findall("ownedLiteral")]


def effective_metaclass(name):
    s = impl_stereotypes[name]
    if s["metaclass"]:
        return s["metaclass"]
    return effective_metaclass(s["parents"][0]) if s["parents"] else None


rule_locations = {}
for path in ["rules/ontouml.ocl", "rules/ontouml.evl"]:
    for n, line in enumerate((REPO / path).read_text(encoding="utf-8").split("\n"), 1):
        m = re.match(r"\s*(?:constraint|inv)\s+(\w+)", line) or re.match(r"\s*operation (?:Any )?(\w+)\(", line)
        if m:
            rule_locations.setdefault(m.group(1), (path, n))


def file_line(path, needle):
    for n, line in enumerate((REPO / path).read_text(encoding="utf-8").split("\n"), 1):
        if needle in line:
            return (path, n)
    fail(f"{needle!r} not found in {path}")
    return (path, 0)


findings = {}
for line in INVALID_LOG.read_text(encoding="utf-8").split("\n"):
    m = re.match(r"(OCL|EVL|UML) (\w+) \[([^\]]*)\]", line)
    if m:
        findings.setdefault(m.group(2), []).append(m.group(3))
valid_passed = "Validation passed" in VALID_LOG.read_text(encoding="utf-8")
if not valid_passed:
    fail("examples/valid.uml does not pass validation")


def evl_maps():
    """Evaluates the EOL operations supertypesAllowed and subtypesAllowed by translating them to Python."""
    evl = (REPO / "rules/ontouml.evl").read_text(encoding="utf-8")
    result = {}
    for op in ("supertypesAllowed", "subtypesAllowed"):
        body = evl[evl.index(f"operation {op}() : Map {{"):]
        body = body[:body.index("\n}\n")]
        py = [f"def {op}():"]
        for line in body.split("\n")[1:]:
            line = re.sub(r"\bvar\s+", "", line).replace("Map{}", "M()").replace(".includingAll(", ".union(")
            line = re.sub(r"Set\{", "{", line)
            line = re.sub(r"for \((\w+) in ", r"for \1 in (", line)
            line = re.sub(r"\)\s*\{\s*$", "):", line)
            line = re.sub(r";\s*$", "", line)
            if line.strip() == "}":
                continue
            py.append(line)
        namespace = {"M": type("M", (dict,), {"put": dict.__setitem__})}
        exec("\n".join(py), namespace)
        result[op] = {k: set(v) for k, v in namespace[op]().items()}
    return result["supertypesAllowed"], result["subtypesAllowed"]


IMPL_SUPERTYPES, IMPL_SUBTYPES = evl_maps()

# ------------------------------------------------------------------------------------------------
# Traceability decisions (the only hand-written part)
# ------------------------------------------------------------------------------------------------

AS, ADJ, INT, MECH = "as-specified", "adjusted", "interpreted", "mechanism"
STATUS_TEXT = {AS: "As specified", ADJ: "Adjusted", INT: "Prose interpreted", MECH: "By mechanism",
               "gap": "Not implemented"}
NAV = "Navigation from stereotype application to base element corrected (§1.1)."
EMPTY_FILLED = ("An empty restrictedTo is first filled with the stereotype's nature, so only a nature "
                "set explicitly to something else fails.")

CONSTRAINTS = {
    "classesMustHaveExactlyOneStereotype": (["classesMustHaveExactlyOneStereotype"], ADJ,
        "Counts the applied stereotypes that specialize OntoUMLClass, so «intrinsicMode» and «extrinsicMode» "
        "count and the undefined «mode» is not needed. Requires exactly one, as the name and OCL say; the "
        "prose says “at least one”.", "§1.4, §2.1"),
    "restrictionCompatibleSpecialization": (["restrictionCompatibleSpecialization"], AS, NAV, "§1.1"),
    "nonTypeClassesHaveOrderOneAndPowertypeFalse": (["nonTypeClassesHaveOrderOneAndPowertypeFalse"], AS, "", ""),
    "restrictedToSingleNature": (["restrictedToSingleNature"], INT,
        "Prose only. Checked on subordinate sortals; ultimate sortals are checked by "
        "ultimateSortalUniqueNatureRestriction, so a sortal is reported once. An empty restrictedTo is left "
        "to restrictedToNotEmpty.", "§7"),
    "sortalMustSpecializeUltimateSortal": (["sortalMustSpecializeUltimateSortal"], ADJ,
        "Looks at all ancestors, as the prose says; the OCL looks only two levels up.", "§2.4"),
    "nonSortalMustBeAbstract": (["nonSortalMustBeAbstract"], AS, "", ""),
    "nonSortalCantSpecializeSortal": (["nonSortalCantSpecializeSortal"], AS, "", ""),
    "nonSortalMustHaveSortalSpecialization": (["nonSortalMustHaveSortalSpecialization"], AS,
        "Implements the OCL as written, including its second disjunct.", "§2.5"),
    "rigidSortalCantSpecializeAntiRigid": (["rigidSortalCantSpecializeAntiRigid"], AS, NAV, "§1.1"),
    "ultimateSortalUniqueNatureRestriction": (["ultimateSortalUniqueNatureRestriction"], INT,
        "Prose only. The class's restrictedTo, after defaults, has exactly one value.", "§7"),
    "ultimateSortalCantSpecializeAnotherSortal": (["ultimateSortalCantSpecializeAnotherSortal"], AS, NAV, "§1.1"),
    "isFirstOrder": (["isFirstOrder"], AS,
        "Applies to every FirstOrderUltimateSortal, as the OCL context says (label kindIsFirstOrder).", "§8"),
    "antiRigidSortalCannotSpecializeAbstractOrEvent": (["antiRigidSortalCannotSpecializeAbstractOrEvent"], AS, NAV, "§1.1"),
    "antiRigidNonSortalCannotSpecializeAbstractOrEvent": (["antiRigidNonSortalCannotSpecializeAbstractOrEvent"], ADJ,
        "Checks EVENT as well as ABSTRACT, as the name and prose say; the OCL checks only ABSTRACT.", "§2.2"),
    "kindRestrictedToFunctionalComplex": (["kindRestrictedToFunctionalComplex"], AS, EMPTY_FILLED, "§1.1"),
    "collectiveRestrictedTo": (["collectiveRestrictedTo"], AS, EMPTY_FILLED, "§1.1"),
    "quantityRestrictedTo": (["quantityRestrictedTo"], AS, EMPTY_FILLED, "§1.1"),
    "relatorRestrictedToRelator": (["relatorRestrictedToRelator"], AS, EMPTY_FILLED, "§1.1, §8"),
    "intrinsicModeRestrictedTo": (["intrinsicModeRestrictedTo"], AS, EMPTY_FILLED, "§5.5"),
    "extrinsicModeRestrictedTo": (["extrinsicModeRestrictedTo"], AS, EMPTY_FILLED, "§5.5"),
    "qualityRestrictedToQuality": (["qualityRestrictedToQuality"], AS, EMPTY_FILLED + " (Label modeRestrictedTo.)", "§8"),
    "deriveSubkindRestrictedTo": (["Sortal.inherits", "applyTagInheritance"], MECH,
        "Not a check but a derivation. When a subkind's restrictedTo is empty, the validator copies the natures "
        "of the single ultimate sortal above it (in memory, before any rule runs). Natures set by hand are kept. "
        "The specification takes the union of the parents' natures instead.", "§5.3"),
    "phaseMustBeDefinedInPartition": (["phaseMustBeDefinedInPartition"], ADJ,
        "Implements the prose: a disjoint, complete generalization set of at least two phases. The OCL cannot be "
        "satisfied.", "§1.2"),
    "categoryCantSpecializeAntiRigid": (["categoryCantSpecializeAntiRigid"], AS, "", ""),
    "mixinCantSpecializeAntiRigid": (["mixinCantSpecializeAntiRigid"], AS, "", ""),
    "mixinHasToIncludeEndurantNatures": (["mixinHasToIncludeEndurantNatures"], INT,
        "Prose only. Read as: at least one of the mixin's natures is an endurant nature.", "§7"),
    "constitutionEndsOfSameCategory": (["constitutionEndsOfSameCategory"], INT,
        "Prose only. Both ends within substantials, within aspects {RELATOR, INTRINSIC_MODE, EXTRINSIC_MODE, "
        "QUALITY}, or within {EVENT}.", "§7"),
    "constitutionEndsOfDifferentKinds": (["constitutionEndsOfDifferentKinds"], INT,
        "Prose only. The end classes must not get their identity from the same ultimate sortal; ends with no "
        "unique ultimate sortal are not checked.", "§7"),
    "addOnlyMultiplicity": (["addOnlyMultiplicity"], ADJ,
        "Implements the prose (multivalued, or [0..1]); the OCL (upper > 1) rejects both [0..1] and *.", "§2.3"),
    "addOnlyNotReadOnly": (["addOnlyNotReadOnly"], AS, "", ""),
    "eventRestrictedToEvent": (["eventRestrictedToEvent"], AS, EMPTY_FILLED, "§1.1"),
    "historicalRoleMustParticipateInEvent": (["historicalRoleMustParticipateInEvent"], AS,
        "Participation.allInstances() read as the «participation» stereotype.", "§8"),
    "historicalDependenceEventDependentRequiresEventDependee": (
        ["historicalDependenceEventDependentRequiresEventDependee"], INT,
        "Prose only. The dependee is the end the association is navigable to (the class it was drawn to in "
        "Papyrus); not checked when the association is navigable both ways or neither.", "§3.3"),
    "beginOwnedByConcreteIndividualClass": (["beginOwnedByConcreteIndividualClass"], AS, "", ""),
    "beginIsReadOnly": (["beginIsReadOnly"], AS, "", ""),
    "beginValuedInADatatype": (["beginValuedInADatatype"], AS, "", ""),
    "endOwnedByConcreteIndividualClass": (["endOwnedByConcreteIndividualClass"], AS, "", ""),
    "endValuedInADatatype": (["endValuedInADatatype"], AS, "", ""),
    "deriveAntiRigidSortalRestrictedTo": (["Sortal.inherits", "applyTagInheritance"], MECH,
        "As deriveSubkindRestrictedTo, for roles, phases and historical roles (label "
        "antiRigidSortalCannotSpecializeEvent).", "§5.3, §8"),
    "situationRestrictedToSituation": (["situationRestrictedToSituation"], AS, EMPTY_FILLED, "§1.1"),
    "exclusiveTypeNatureImpliesHighOrderOrOrderless": (["exclusiveTypeNatureImpliesHighOrderOrOrderless"], ADJ,
        "An empty restrictedTo does not count as “only TYPE”; restrictedToNotEmpty reports it instead.", ""),
    "mixedTypeNatureImpliesOrderless": (["mixedTypeNatureImpliesOrderless"], AS,
        "Natures compared as enumeration literals.", "§8"),
    "mixedTypeNatureImpliesIsPowertypeFalse": (["mixedTypeNatureImpliesIsPowertypeFalse"], AS,
        "Natures compared as enumeration literals.", "§8"),
    "orderCompatibleSpecialization": (["orderCompatibleSpecialization"], AS, NAV, "§1.1"),
    "firstOrderRestrictions": (["firstOrderRestrictions"], AS, "", ""),
    "secondOrderOrGreaterRestrictions": (["secondOrderOrGreaterRestrictions"], ADJ,
        "An empty restrictedTo does not count as “only TYPE”; restrictedToNotEmpty reports it instead.", ""),
    "powertypeOrderConstraint": (["powertypeOrderConstraint"], AS, "", ""),
    "typeOrderedAndRestrictedToType": (["typeOrderedAndRestrictedToType"], AS, "", ""),
    "instantiationHigherOrderEndRestrictedToType": (["instantiationHigherOrderEndRestrictedToType", "instantiationEnds"], ADJ,
        "The higher-order type end is identified by natures and orders, then navigability, rather than by "
        "memberEnd order, which Papyrus reverses.", "§1.3, §3.2"),
    "instantiationOrderConstraint": (["instantiationOrderConstraint", "instantiationEnds"], ADJ,
        "Ends identified as for instantiationHigherOrderEndRestrictedToType.", "§1.3, §3.2"),
    "instantiationBaseTypeEndMultiplicity": (["instantiationBaseTypeEndMultiplicity", "instantiationEnds"], ADJ,
        "Ends identified as for instantiationHigherOrderEndRestrictedToType.", "§1.3, §3.2"),
    "instantiationPowertypeEndMultiplicity": (["instantiationPowertypeEndMultiplicity", "instantiationEnds"], ADJ,
        "Ends identified as for instantiationHigherOrderEndRestrictedToType.", "§1.3, §3.2"),
    "generalizationSetPowertypeRestrictedToType": (["generalizationSetPowertypeRestrictedToType"], AS, NAV, "§1.1"),
    "generalizationSetPowertypeHasIsPowertypeFalse": (["generalizationSetPowertypeHasIsPowertypeFalse"], AS, NAV, "§1.1"),
    "generalizationSetPowertypeConnectedByInstantiation": (
        ["generalizationSetPowertypeConnectedByInstantiation", "instantiationEndsBetween"], ADJ,
        "The «instantiation» ends are identified as above, not by memberEnd order.", "§3.2"),
    "completeGeneralizationSetRequiresMandatoryInstantiation": (
        ["completeGeneralizationSetRequiresMandatoryInstantiation", "powertypeEnds"], INT,
        "Prose only. Applies to every «instantiation» from a general class of the set to its powertype.", "§7"),
    "overlappingGeneralizationSetForbidsSingleInstantiation": (
        ["overlappingGeneralizationSetForbidsSingleInstantiation", "powertypeEnds"], INT,
        "Prose only. Applies to every «instantiation» from a general class of the set to its powertype.", "§7"),
}

EITHER = "Ends matched to the two roles in either order, since the specification does not say which UML end plays which role (§3.1)."
ENDS = {
    "material": (AS, "Every end ⊆ endurant natures.", ""),
    "characterization": (ADJ, "One end ⊆ {INTRINSIC_MODE, EXTRINSIC_MODE, QUALITY}, the other ⊆ concrete individual natures.", EITHER),
    "mediation": (ADJ, "One end exactly {RELATOR}, the other ⊆ endurant natures.", EITHER),
    "externalDependence": (ADJ, "One end exactly {EXTRINSIC_MODE}, the other ⊆ concrete individual natures.", EITHER),
    "comparative": (AS, "Every end ⊆ concrete individual natures.", ""),
    "componenthood": (AS, "Both ends exactly {FUNCTIONAL_COMPLEX}.", ""),
    "membership": (ADJ, "Whole (opposite the end with aggregation) exactly {COLLECTIVE}, part ⊆ substantial natures; "
                   "in either order when no whole is marked.", "The whole is identified by UML aggregation (§3.1)."),
    "subCollection": (AS, "Both ends exactly {COLLECTIVE}.", ""),
    "subQuantity": (AS, "Both ends exactly {QUANTITY}.", ""),
    "constitution": (AS, "Both ends ⊆ concrete individual natures.", ""),
    "historicalDependence": (AS, "Each end ⊆ endurant natures, or exactly {EVENT}.", ""),
    "participation": (ADJ, "One end exactly {EVENT}, the other ⊆ endurant natures.",
                      EITHER + " “Object natures” is undefined; the endurant natures are used, as the prose says (§5.1)."),
    "creation": (ADJ, "One end exactly {EVENT}, the other ⊆ endurant natures.", EITHER),
    "termination": (ADJ, "One end exactly {EVENT}, the other ⊆ endurant natures.", EITHER),
    "manifestation": (ADJ, "One end ⊆ {INTRINSIC_MODE, EXTRINSIC_MODE}, the other exactly {EVENT}.", EITHER),
    "change": (ADJ, "One end exactly {EVENT}, the other ⊆ endurant natures.", EITHER),
    "structural": (AS, "Both ends exactly {EVENT}.", ""),
    "temporal": (AS, "Both ends exactly {EVENT}.", ""),
    "participational": (AS, "Both ends exactly {EVENT}.", ""),
    "triggering": (ADJ, "One end exactly {SITUATION}, the other exactly {EVENT}.", EITHER),
    "bringingAbout": (ADJ, "One end exactly {EVENT}, the other exactly {SITUATION}.", EITHER),
    "presence": (ADJ, "One end exactly {SITUATION}; the other any class.", EITHER),
    "instantiation": (ADJ, "Base type end typed by an OntoUML class; the higher-order end is checked by the "
                      "instantiation constraints.",
                      "Ends identified by natures and orders (§3.2). “Order ≥ 2” is not checked separately, since "
                      "instantiationOrderConstraint admits * (§2.6)."),
}

# Stereotypes as drawn in the specification's profile diagrams (img/*.svg): parent, abstract, metaclass.
DIAGRAM = {
    "OntoUMLClass": (None, True, "Class", "Endurant Classes"),
    "Sortal": ("OntoUMLClass", True, None, "Endurant Classes"),
    "NonSortal": ("OntoUMLClass", True, None, "Endurant Classes"),
    "RigidSortal": ("Sortal", True, None, "Endurant Classes"),
    "AntiRigidSortal": ("Sortal", True, None, "Endurant Classes"),
    "UltimateSortal": ("RigidSortal", True, None, "Endurant Classes"),
    "FirstOrderUltimateSortal": ("UltimateSortal", True, None, "Endurant Classes"),
    "AntiRigidNonSortal": ("NonSortal", True, None, "Endurant Classes"),
    **{s: ("FirstOrderUltimateSortal", False, None, "Endurant Classes") for s in
       ["kind", "collective", "quantity", "relator", "intrinsicMode", "extrinsicMode", "quality"]},
    "event": ("FirstOrderUltimateSortal", False, None, "Event Classes"),
    "situation": ("FirstOrderUltimateSortal", False, None, "Situation Classes"),
    "abstract": ("FirstOrderUltimateSortal", False, None, None),
    "type": ("UltimateSortal", False, None, "Multilevel Classes"),
    "subkind": ("RigidSortal", False, None, "Endurant Classes"),
    "role": ("AntiRigidSortal", False, None, "Endurant Classes"),
    "phase": ("AntiRigidSortal", False, None, "Endurant Classes"),
    "historicalRole": ("AntiRigidSortal", False, None, "Event Classes"),
    "category": ("NonSortal", False, None, "Endurant Classes"),
    "mixin": ("NonSortal", False, None, "Endurant Classes"),
    "roleMixin": ("AntiRigidNonSortal", False, None, "Endurant Classes"),
    "phaseMixin": ("AntiRigidNonSortal", False, None, "Endurant Classes"),
    "historicalRoleMixin": ("AntiRigidNonSortal", False, None, "Event Classes"),
    "OntoUMLAssociation": (None, True, "Association", "Endurant Associations"),
    "OntoUMLBinaryAssociation": ("OntoUMLAssociation", True, None, "Endurant Associations"),
    "material": ("OntoUMLAssociation", False, None, "Endurant Associations"),
    "comparative": ("OntoUMLAssociation", False, None, "Endurant Associations"),
    "ExistentialDependence": ("OntoUMLBinaryAssociation", True, None, "Endurant Associations"),
    "Parthood": ("OntoUMLBinaryAssociation", True, None, "Endurant Associations"),
    "constitution": ("OntoUMLBinaryAssociation", False, None, "Endurant Associations"),
    **{s: ("ExistentialDependence", False, None, "Endurant Associations") for s in
       ["characterization", "mediation", "externalDependence"]},
    **{s: ("Parthood", False, None, "Endurant Associations") for s in
       ["componenthood", "membership", "subCollection", "subQuantity"]},
    **{s: ("Parthood", False, None, "Event Associations") for s in ["structural", "temporal", "participational"]},
    **{s: ("OntoUMLBinaryAssociation", False, None, "Event Associations") for s in
       ["creation", "termination", "change", "participation", "manifestation", "historicalDependence"]},
    **{s: ("OntoUMLBinaryAssociation", False, None, "Situation Associations") for s in
       ["bringingAbout", "triggering", "presence"]},
    "instantiation": ("OntoUMLBinaryAssociation", False, None, "Multilevel Associations"),
    "OntoUML Property": (None, True, "Property", "Endurant Properties"),
    "addOnly": ("OntoUML Property", False, None, "Endurant Properties"),
    "begin": ("OntoUML Property", False, None, "Event Properties"),
    "end": ("OntoUML Property", False, None, "Event Properties"),
}
STEREOTYPE_NOTES = {
    "OntoUML Property": (ADJ, "Named OntoUMLProperty: a stereotype name becomes an Ecore class name, which cannot "
                         "contain a space.", "§6.3"),
    "OntoUMLAssociation": (AS, "Defined only in the diagrams.", "§6.3"),
    "OntoUMLBinaryAssociation": (AS, "Defined only in the diagrams.", "§6.3"),
    "abstract": (AS, "Its section is commented out and it is in no diagram, but other sections refer to it; "
                 "implemented under FirstOrderUltimateSortal, as in profile.xml.", "§6.2"),
    "participation": (AS, "Follows the diagram. The prose calls it an existential dependence.", "§5.6"),
    "creation": (AS, "Follows the diagram. The prose calls it a «participation».", "§5.6"),
    "termination": (AS, "Follows the diagram. The prose calls it a «participation».", "§5.6"),
    "change": (AS, "Follows the diagram. The prose calls it a «participation».", "§5.6"),
}

# Table tab:stereotype-properties (10_Endurants.tex), row by row.
SUMMARY_TABLE = [
    ("kind", "Rigid, ultimate sortal", "exactly {FUNCTIONAL_COMPLEX}", "1", "–",
     ["kindRestrictedToFunctionalComplex", "isFirstOrder"], AS, ""),
    ("collective", "Rigid, ultimate sortal", "exactly {COLLECTIVE}", "1", "–",
     ["collectiveRestrictedTo", "isFirstOrder"], AS, ""),
    ("quantity", "Rigid, ultimate sortal", "exactly {QUANTITY}", "1", "–",
     ["quantityRestrictedTo", "isFirstOrder"], AS, ""),
    ("relator", "Rigid, ultimate sortal", "exactly {RELATOR}", "1", "–",
     ["relatorRestrictedToRelator", "isFirstOrder"], AS, ""),
    ("intrinsicMode", "Rigid, ultimate sortal", "non-empty subset of {INTRINSIC_MODE, EXTRINSIC_MODE}", "1", "–",
     ["intrinsicModeRestrictedTo", "isFirstOrder"], ADJ,
     "The constraint intrinsicModeRestrictedTo (exactly {INTRINSIC_MODE}) is implemented; the table contradicts it. (§5.5)"),
    ("extrinsicMode", "Rigid, ultimate sortal", "non-empty subset of {INTRINSIC_MODE, EXTRINSIC_MODE}", "1", "–",
     ["extrinsicModeRestrictedTo", "isFirstOrder"], ADJ,
     "The constraint extrinsicModeRestrictedTo (exactly {EXTRINSIC_MODE}) is implemented; the table contradicts it. (§5.5)"),
    ("quality", "Rigid, ultimate sortal", "exactly {QUALITY}", "1", "–",
     ["qualityRestrictedToQuality", "isFirstOrder"], AS, ""),
    ("subkind", "Rigid, subordinate sortal", "any single OntologicalNature", "any", "–",
     ["restrictedToSingleNature", "sortalMustSpecializeUltimateSortal"], AS, ""),
    ("role", "Anti-rigid, subordinate sortal", "any single OntologicalNature except {EVENT, ABSTRACT}", "any", "–",
     ["restrictedToSingleNature", "antiRigidSortalCannotSpecializeAbstractOrEvent", "restrictionCompatibleSpecialization",
      "allowedSupertypes"], AS,
     "No rule names the exception directly: a role restricted to EVENT or ABSTRACT must specialize a class with "
     "that nature (restrictionCompatibleSpecialization), which antiRigidSortalCannotSpecializeAbstractOrEvent "
     "and allowedSupertypes forbid."),
    ("phase", "Anti-rigid, subordinate sortal", "any single OntologicalNature except {EVENT, ABSTRACT}", "any", "–",
     ["restrictedToSingleNature", "antiRigidSortalCannotSpecializeAbstractOrEvent", "restrictionCompatibleSpecialization",
      "allowedSupertypes"], AS, "As for «role»."),
    ("category", "Rigid, non-sortal", "non-empty subset of OntologicalNature", "any", "true",
     ["restrictedToNotEmpty", "nonSortalMustBeAbstract"], AS, ""),
    ("roleMixin", "Anti-rigid, non-sortal", "non-empty subset of OntologicalNature", "any", "true",
     ["restrictedToNotEmpty", "nonSortalMustBeAbstract"], AS, ""),
    ("phaseMixin", "Anti-rigid, non-sortal", "non-empty subset of OntologicalNature", "any", "true",
     ["restrictedToNotEmpty", "nonSortalMustBeAbstract"], AS, ""),
    ("mixin", "Semi-rigid, non-sortal", "non-empty subset of OntologicalNature", "any", "true",
     ["restrictedToNotEmpty", "nonSortalMustBeAbstract"], AS, ""),
]

ADDED_RULES = [
    ("restrictedToNotEmpty", "Takes over the lower bound of restrictedTo [1..*], which is relaxed to [0..*] so that "
     "it can be filled by defaults and derivation."),
    ("binaryAssociationHasTwoEnds", "The association rules assume two typed ends."),
    ("parthoodHasOneWhole", "The specification distinguishes the whole end from the part end; UML aggregation "
     "marks it, and exactly one end may carry it."),
    ("wellFormedness", "UML2's own well-formedness checks (chapter 9: reused UML elements keep their UML meaning)."),
]

# ------------------------------------------------------------------------------------------------
# Checks
# ------------------------------------------------------------------------------------------------

IMPLEMENTATION_REFS = {
    "Sortal.inherits": file_line("profile/ontouml.properties", "Sortal.inherits="),
    "applyTagInheritance": file_line("src/main/java/org/example/profile/Validation.java", "void applyTagInheritance("),
    "applyTagDefaults": file_line("src/main/java/org/example/profile/Validation.java", "void applyTagDefaults("),
    "wellFormedness": file_line("src/main/java/org/example/profile/Validation.java", "UML wellFormedness"),
}


def location(ref):
    if ref in IMPLEMENTATION_REFS:
        return IMPLEMENTATION_REFS[ref]
    if ref in rule_locations:
        return rule_locations[ref]
    fail(f"implementation {ref} not found")
    return ("?", 0)


spec_names = [c["name"] for c in spec_constraints]
for name in spec_names:
    if name not in CONSTRAINTS:
        fail(f"specification constraint {name} has no traced implementation")
for name in CONSTRAINTS:
    if name not in spec_names:
        fail(f"traced constraint {name} is not in the specification")
for name, (refs, *_rest) in CONSTRAINTS.items():
    for ref in refs:
        location(ref)
    rule = refs[0]
    if rule in rule_locations and rule not in findings:
        fail(f"rule {rule} never fires on examples/invalid.uml")
for stereotype, kind in spec_allowed:
    if kind == "Allowed Ends" and stereotype not in ENDS:
        fail(f"Allowed Ends of {stereotype} not traced")
for stereotype in ENDS:
    if (stereotype, "Allowed Ends") not in spec_allowed:
        fail(f"traced Allowed Ends of {stereotype} not in the specification")
    rule = stereotype + "AllowedEnds"
    location(rule)
    if rule not in findings:
        fail(f"rule {rule} never fires on examples/invalid.uml")
for name in DIAGRAM:
    implemented = "OntoUMLProperty" if name == "OntoUML Property" else name
    if implemented not in impl_stereotypes:
        fail(f"stereotype {name} not implemented")
spec_named = {k for k, (_, _, active) in spec_sections.items() if active and k not in ("GeneralizationSet",)}
withdrawn = sorted(k for k, (_, _, active) in spec_sections.items() if not active and k not in DIAGRAM)
for name in spec_named:
    if name not in DIAGRAM:
        fail(f"stereotype section {name} not traced")
if spec_literals != impl_literals:
    fail(f"OntologicalNature literals differ: {spec_literals} vs {impl_literals}")
for rule, _ in ADDED_RULES:
    if rule not in findings:
        fail(f"added rule {rule} never fires on examples/invalid.uml")

if problems:
    print("\n".join(problems), file=sys.stderr)
    sys.exit(1)

# ------------------------------------------------------------------------------------------------
# HTML
# ------------------------------------------------------------------------------------------------

e = html.escape
counts = {}


def count(section, status):
    counts.setdefault(section, {}).setdefault(status, 0)
    counts[section][status] += 1


def pill(status):
    return f'<span class="pill {status}">{STATUS_TEXT[status]}</span>'


def impl_link(ref):
    path, line = location(ref)
    return f'<a href="../{e(path)}"><code>{e(ref)}</code></a><span class="loc">{e(path)}:{line}</span>'


def evidence(rule):
    hits = findings.get(rule, [])
    if not hits:
        return '<span class="muted">—</span>'
    sample = ", ".join(sorted(set(hits))[:2])
    more = f" (+{len(set(hits)) - 2})" if len(set(hits)) > 2 else ""
    return f'<span class="ev">{len(hits)}×</span> <span class="loc">{e(sample)}{e(more)}</span>'


def issue(ref):
    return f'<span class="issue">{e(ref)}</span>' if ref else ""


def spec_loc(chapter, line):
    return f'<span class="loc">{e(chapter)}:{line}</span>'


rows_constraints = []
for c in spec_constraints:
    refs, status, note, issues = CONSTRAINTS[c["name"]]
    count("constraints", status)
    ocl = f'<details><summary>OCL</summary><pre>{e(c["ocl"])}</pre></details>' if c["ocl"] else ""
    label = f'<div class="loc">label {e(c["label"])}</div>' if c["label"] != c["name"] else ""
    rows_constraints.append(f"""<tr data-status="{status}">
<td><code class="name">{e(c["name"])}</code>{label}{spec_loc(c["file"], c["line"])}<div class="loc">{e(c["section"] or "")} · {e(c["kind"])}</div></td>
<td class="prose">{e(c["prose"])}{ocl}</td>
<td>{"<br>".join(impl_link(r) for r in refs)}</td>
<td>{pill(status)}</td>
<td class="note">{e(note)} {issue(issues)}</td>
<td>{evidence(refs[0]) if refs[0] in rule_locations else '<span class="loc">applied before validation; exercised by valid.uml</span>'}</td>
</tr>""")

rows_stereotypes = []
for name, (parent, abstract, metaclass, figure) in DIAGRAM.items():
    implemented = "OntoUMLProperty" if name == "OntoUML Property" else name
    impl = impl_stereotypes[implemented]
    impl_parent = impl["parents"][0] if impl["parents"] else None
    expected_parent = "OntoUMLProperty" if parent == "OntoUML Property" else parent
    same = impl_parent == expected_parent and impl["abstract"] == abstract and (
        metaclass is None or impl["metaclass"] == metaclass)
    status, note, issues = STEREOTYPE_NOTES.get(name, (AS, "", ""))
    if not same:
        status, note = "gap", f"Implemented parent {impl_parent}, abstract {impl['abstract']}"
        fail(f"stereotype {name} differs from the diagram")
    count("stereotypes", status)
    section = spec_sections.get(name) or spec_sections.get({"OntoUMLClass": "OntoUMLClass"}.get(name, ""), None)
    where = (spec_loc(section[0], section[1]) + ("" if section[2] else ' <span class="warn">commented out</span>')
             if section else '<span class="loc">no section</span>')
    fig = f'<div class="loc">Figure “{e(figure)}”</div>' if figure else '<div class="loc warn">in no figure</div>'
    rows_stereotypes.append(f"""<tr data-status="{status}">
<td><code class="name">«{e(name)}»</code>{where}{fig}</td>
<td>{e(parent or "—")}</td><td>{"yes" if abstract else "no"}</td>
<td>{e(effective_metaclass(implemented))}</td>
<td><code>{e(implemented)}</code> <span class="loc">examples/OntoUML.profile.uml</span><div class="loc">parent {e(impl_parent or "—")}{" · abstract" if impl["abstract"] else ""}</div></td>
<td>{pill(status)}</td><td class="note">{e(note)} {issue(issues)}</td></tr>""")

tags = impl_stereotypes["OntoUMLClass"]["attrs"]
TAG_SPEC = [("restrictedTo", "OntologicalNature", "1", "*", None),
            ("order", "UnlimitedNatural", "1", "1", "1"),
            ("isPowertype", "Boolean", "1", "1", "false")]
for name in withdrawn:
    chapter, line, _ = spec_sections[name]
    rows_stereotypes.append(f"""<tr><td><code class="name">«{e(name)}»</code>{spec_loc(chapter, line)} <span class="loc warn">section commented out</span></td>
<td colspan="4" class="muted">Not a stereotype of the profile: in no diagram, and its section is withdrawn. Its references elsewhere are read as «intrinsicMode» and «extrinsicMode».</td>
<td><span class="muted">not required</span></td><td class="note">{issue("§6.1")}</td></tr>""")

rows_tags = []
for name, typ, low, up, default in TAG_SPEC:
    t = tags[name]
    same = (t["type"], t["lower"], t["upper"], t["default"]) == (typ, low, up, default)
    status = AS if same else ADJ
    note = "" if same else ("Lower bound relaxed to 0 so that an empty value can be filled by the stereotype's default "
                            "nature or derived from the ultimate sortal; restrictedToNotEmpty enforces the lower bound "
                            "after that step. Papyrus would otherwise report every class left empty. (§5.3)")
    count("tags", status)
    rows_tags.append(f"""<tr data-status="{status}"><td><code class="name">{name}</code>{spec_loc("10_Endurants.tex", line_of("10_Endurants.tex", "subsubsection{\\texttt{" + name + "}").split(":")[1])}</td>
<td>{typ} [{low}..{up}]{" = " + default if default else ""}</td>
<td>{e(t["type"])} [{t["lower"]}..{t["upper"]}]{" = " + e(t["default"]) if t["default"] else ""}</td>
<td>{pill(status)}</td><td class="note">{e(note)}</td></tr>""")
for literal in spec_literals:
    count("tags", AS)
rows_tags.append(f"""<tr data-status="{AS}"><td><code class="name">OntologicalNature</code>{spec_loc("10_Endurants.tex", line_of("10_Endurants.tex", "item \\texttt{FUNCTIONAL").split(":")[1])}</td>
<td>{len(spec_literals)} literals: {e(", ".join(spec_literals))}</td><td>same {len(impl_literals)} literals, same order</td><td>{pill(AS)}</td><td></td></tr>""")
defaults = {s: v["annotations"].get("tag-defaults", {}).get("restrictedTo") for s, v in impl_stereotypes.items()
            if v["annotations"].get("tag-defaults")}
for set_name, op, needle in [("substantial nature set", "substantialNatures", "par:substantial-nature"),
                             ("endurant nature set", "endurantNatures", "par:endurant-nature"),
                             ("concrete individual nature set", "concreteIndividualNatures", "par:concrete-individual-nature")]:
    count("tags", AS)
    rows_tags.append(f"""<tr data-status="{AS}"><td>{set_name}{spec_loc(*line_of("10_Endurants.tex", needle).split(":"))}</td>
<td colspan="2">{impl_link(op)}</td><td>{pill(AS)}</td><td class="note">{"TYPE is included, as defined (§5.2)." if op != "substantialNatures" else ""} {issue("§5.2") if op != "substantialNatures" else ""}</td></tr>""")

rows_summary = []
for st, rigidity, restricted, order, abstract, rules, status, note in SUMMARY_TABLE:
    count("table", status)
    rows_summary.append(f"""<tr data-status="{status}"><td><code class="name">«{st}»</code></td><td>{e(rigidity)}</td>
<td>{e(restricted)}</td><td>{e(order)}</td><td>{e(abstract)}</td>
<td>{"<br>".join(impl_link(r) for r in rules)}<div class="loc">default nature: {e(defaults.get(st) or "—")}</div></td>
<td>{pill(status)}</td><td class="note">{e(note)}</td></tr>""")

NORMALIZE = {"instrinsicMode": ["intrinsicMode"], "exstrinsicMode": ["extrinsicMode"], "mode": ["intrinsicMode", "extrinsicMode"]}


def parse_list(text):
    names = re.findall(r"«(\w+)»", text)[1:]
    normalized, changed = set(), []
    for n in names:
        if n in NORMALIZE:
            normalized.update(NORMALIZE[n])
            changed.append(f"«{n}» read as " + " and ".join(f"«{m}»" for m in NORMALIZE[n]))
        else:
            normalized.add(n)
    return names, normalized, changed


rows_allowed = []
for (stereotype, kind), (chapter, line, text) in sorted(spec_allowed.items(), key=lambda kv: (kv[1][0], kv[1][1])):
    if kind == "Allowed Ends":
        continue
    names, normalized, changed = parse_list(text)
    implemented = (IMPL_SUPERTYPES if kind == "Allowed Supertypes" else IMPL_SUBTYPES).get(stereotype)
    rule = "allowedSupertypes" if kind == "Allowed Supertypes" else "allowedSubtypes"
    if implemented != normalized:
        fail(f"{kind} of {stereotype} differ: spec {sorted(normalized)} impl {sorted(implemented or [])}")
    status = ADJ if changed else AS
    count("allowed", status)
    rows_allowed.append(f"""<tr data-status="{status}"><td><code class="name">«{stereotype}»</code>{spec_loc(chapter, line)}</td>
<td>{kind.split()[1].capitalize()}</td><td>{e(", ".join("«" + n + "»" for n in names))}</td>
<td>{impl_link(rule)}<div class="loc">{len(implemented)} stereotypes, identical after normalization</div></td>
<td>{pill(status)}</td><td class="note">{e("; ".join(changed) + "." if changed else "")} {issue("§4, §8" if changed else "")}</td></tr>""")
for stereotype in ("abstract",):
    count("allowed", AS)
    rows_allowed.append(f"""<tr data-status="{AS}"><td><code class="name">«abstract»</code><span class="loc warn">section commented out</span></td>
<td>Both</td><td class="muted">none given</td><td><span class="loc">exempt from allowedSupertypes and allowedSubtypes</span></td>
<td>{pill(AS)}</td><td class="note">Nothing to implement. {issue("§6.2")}</td></tr>""")

rows_ends = []
for stereotype, (status, summary, note) in ENDS.items():
    chapter, line, text = spec_allowed[(stereotype, "Allowed Ends")]
    rule = stereotype + "AllowedEnds"
    count("ends", status)
    rows_ends.append(f"""<tr data-status="{status}"><td><code class="name">«{stereotype}»</code>{spec_loc(chapter, line)}</td>
<td class="prose">{e(text)}</td><td>{impl_link(rule)}<div class="loc">{e(summary)}</div></td>
<td>{pill(status)}</td><td class="note">{e(note)}</td><td>{evidence(rule)}</td></tr>""")

GENSETS = ["ontouml-classes", "sortals", "non-sortals", "rigid-sortals", "anti-rigid-sortals", "anti-rigid-non-sortals",
           "ultimate-sortals"]
rows_gensets = []
for g in GENSETS:
    count("stereotypes", MECH)
    rows_gensets.append(f"""<tr data-status="{MECH}"><td><code class="name">{g}</code> <span class="loc">{{complete, disjoint}}</span></td>
<td>{impl_link("classesMustHaveExactlyOneStereotype")}</td><td>{pill(MECH)}</td>
<td class="note">Complete: every general in the set is an abstract stereotype, so only its specializations can be applied. Disjoint: a class may carry only one OntoUML class stereotype. Recorded as comments in profile/ontouml.properties.</td></tr>""")

rows_added = [f"""<tr><td>{impl_link(rule)}</td><td class="note">{e(why)}</td><td>{evidence(rule)}</td></tr>""" for rule, why in ADDED_RULES]

totals = {}
for section in counts.values():
    for status, n in section.items():
        totals[status] = totals.get(status, 0) + n
total = sum(totals.values())


def section_counts(key):
    c = counts.get(key, {})
    return " · ".join(f"{STATUS_TEXT[s]} {c[s]}" for s in (AS, ADJ, INT, MECH, "gap") if c.get(s))


cards = "".join(f'<div class="card {s}"><div class="n">{totals.get(s, 0)}</div><div>{STATUS_TEXT[s]}</div></div>'
                for s in (AS, ADJ, INT, MECH, "gap"))
n_constraints = len(spec_constraints)
n_ocl = sum(1 for c in spec_constraints if c["kind"] == "OCL")
n_prose = sum(1 for c in spec_constraints if c["kind"] == "prose only")
n_derive = sum(1 for c in spec_constraints if c["kind"] == "derivation")
n_allowed = sum(1 for k in spec_allowed if k[1] != "Allowed Ends")
n_ends = sum(1 for k in spec_allowed if k[1] == "Allowed Ends")

page = f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>OntoUML profile for Papyrus — conformance to the OntoUML specification</title>
<style>
:root {{
  --fg: #1d2330; --muted: #6a7282; --line: #e3e6ec; --bg: #ffffff; --soft: #f6f7f9;
  --as: #1f7a4d; --as-bg: #e5f4ec; --adj: #8a5a00; --adj-bg: #fdf1d8; --int: #1f5a99; --int-bg: #e3eefb;
  --mech: #6b3fa0; --mech-bg: #efe7f8; --gap: #a32020; --gap-bg: #fbe4e4;
}}
* {{ box-sizing: border-box; }}
body {{ margin: 0; font: 14px/1.5 -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif; color: var(--fg); background: var(--bg); }}
header, main {{ max-width: 1440px; margin: 0 auto; padding: 0 28px; }}
header {{ padding-top: 36px; padding-bottom: 8px; }}
h1 {{ font-size: 26px; margin: 0 0 6px; letter-spacing: -0.01em; }}
h2 {{ font-size: 19px; margin: 44px 0 4px; padding-top: 8px; border-top: 1px solid var(--line); }}
h3 {{ font-size: 15px; margin: 24px 0 6px; }}
p {{ max-width: 860px; }}
.sub {{ color: var(--muted); margin: 0; }}
.meta {{ display: flex; flex-wrap: wrap; gap: 6px 22px; color: var(--muted); font-size: 13px; margin: 14px 0 0; }}
.meta b {{ color: var(--fg); font-weight: 600; }}
.verdict {{ margin: 22px 0 6px; padding: 14px 18px; border-left: 4px solid var(--as); background: var(--as-bg); border-radius: 4px; max-width: 980px; }}
.cards {{ display: flex; gap: 12px; flex-wrap: wrap; margin: 18px 0 4px; }}
.card {{ flex: 1 1 150px; border: 1px solid var(--line); border-radius: 8px; padding: 12px 14px; font-size: 13px; color: var(--muted); }}
.card .n {{ font-size: 26px; font-weight: 650; color: var(--fg); line-height: 1.1; }}
.card.as-specified {{ border-top: 3px solid var(--as); }} .card.adjusted {{ border-top: 3px solid var(--adj); }}
.card.interpreted {{ border-top: 3px solid var(--int); }} .card.mechanism {{ border-top: 3px solid var(--mech); }}
.card.gap {{ border-top: 3px solid var(--gap); }}
nav.toc {{ margin: 18px 0 0; font-size: 13px; }} nav.toc a {{ margin-right: 14px; }}
.filters {{ position: sticky; top: 0; z-index: 5; background: rgba(255,255,255,0.96); backdrop-filter: blur(4px); padding: 10px 0; margin-top: 16px; border-bottom: 1px solid var(--line); display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }}
.filters span {{ color: var(--muted); font-size: 13px; margin-right: 4px; }}
.filters button {{ font: inherit; font-size: 13px; padding: 4px 11px; border-radius: 999px; border: 1px solid var(--line); background: var(--bg); color: var(--fg); cursor: pointer; }}
.filters button.on {{ background: var(--fg); color: #fff; border-color: var(--fg); }}
.counts {{ color: var(--muted); font-size: 13px; margin: 0 0 10px; }}
table {{ width: 100%; border-collapse: collapse; margin: 8px 0 8px; font-size: 13px; }}
th {{ text-align: left; font-weight: 600; color: var(--muted); font-size: 12px; text-transform: uppercase; letter-spacing: 0.03em; padding: 8px 10px; border-bottom: 2px solid var(--line); background: var(--soft); }}
td {{ vertical-align: top; padding: 9px 10px; border-bottom: 1px solid var(--line); overflow-wrap: anywhere; }}
td:first-child {{ width: 230px; min-width: 230px; }}
td:first-child .loc {{ white-space: nowrap; word-break: normal; }}
tr.hidden {{ display: none; }}
code {{ font: 12.5px/1.4 ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; }}
code.name {{ font-weight: 600; word-break: break-word; }}
.loc {{ display: block; color: var(--muted); font: 11.5px/1.4 ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; word-break: break-word; }}
.warn {{ color: var(--adj); }}
.muted {{ color: var(--muted); }}
.prose {{ max-width: 380px; }}
.note {{ max-width: 340px; color: #3b4251; }}
.pill {{ display: inline-block; white-space: nowrap; font-size: 12px; font-weight: 600; padding: 2px 9px; border-radius: 999px; }}
.pill.as-specified {{ color: var(--as); background: var(--as-bg); }} .pill.adjusted {{ color: var(--adj); background: var(--adj-bg); }}
.pill.interpreted {{ color: var(--int); background: var(--int-bg); }} .pill.mechanism {{ color: var(--mech); background: var(--mech-bg); }}
.pill.gap {{ color: var(--gap); background: var(--gap-bg); }}
.ev {{ font-weight: 600; }}
a {{ color: #1f5a99; text-decoration: none; }} a:hover {{ text-decoration: underline; }}
.issue {{ font-size: 12px; white-space: nowrap; }}
details summary {{ cursor: pointer; color: #1f5a99; font-size: 12px; margin-top: 4px; }}
pre {{ background: var(--soft); border: 1px solid var(--line); border-radius: 6px; padding: 8px 10px; overflow-x: auto; font-size: 11.5px; }}
dl.legend {{ display: grid; grid-template-columns: max-content 1fr; gap: 6px 14px; max-width: 900px; }}
dl.legend dd {{ margin: 0; }}
footer {{ max-width: 1280px; margin: 40px auto; padding: 16px 28px; color: var(--muted); font-size: 12px; border-top: 1px solid var(--line); }}
@media print {{ .filters {{ display: none; }} tr.hidden {{ display: table-row; }} details {{ display: none; }} }}
</style>
</head>
<body>
<header>
<h1>Conformance of the OntoUML profile for Papyrus to the OntoUML specification</h1>
<p class="sub">Traceability from every stereotype, meta-property, constraint and allowed-type/allowed-end section of the specification to its implementation.</p>
<div class="meta">
<div>Specification: <b>{e(SPEC.resolve().name)}</b> (LaTeX sources, chapters 10–13)</div>
<div>Implementation: <b>commit {e(COMMIT)}</b></div>
<div>Toolchain: Eclipse UML2 5.5, Eclipse OCL 3.22, Epsilon EVL 2.9</div>
<div>Generated: {datetime.date.today().isoformat()}</div>
</div>
<div class="verdict"><b>Every element of the specification is implemented.</b> {total} items traced: {totals.get(AS, 0)} as specified,
{totals.get(ADJ, 0)} with a documented adjustment, {totals.get(INT, 0)} by interpreting a rule stated only in prose,
{totals.get(MECH, 0)} by a mechanism other than a validation rule, and {totals.get("gap", 0)} not implemented.
Each adjustment is forced by a gap or contradiction in the specification.</div>
<div class="cards">{cards}</div>
<nav class="toc"><a href="#method">Method</a><a href="#stereotypes">Stereotypes</a><a href="#tags">Meta-properties</a><a href="#table">Stereotype table</a><a href="#constraints">Constraints</a><a href="#allowed">Allowed supertypes and subtypes</a><a href="#ends">Allowed ends</a><a href="#added">Added rules</a></nav>
</header>
<main>
<div class="filters"><span>Show</span>
<button class="on" data-filter="all">All</button>
<button data-filter="{AS}">As specified</button><button data-filter="{ADJ}">Adjusted</button>
<button data-filter="{INT}">Prose interpreted</button><button data-filter="{MECH}">By mechanism</button>
</div>

<h2 id="method">Method</h2>
<p>The specification items were extracted from the LaTeX sources: every active <code>constraint</code> block ({n_constraints}: {n_ocl} with OCL, {n_prose} in prose only, {n_derive} derivations), every “Allowed Supertypes” and “Allowed Subtypes” section ({n_allowed}), every “Allowed Ends” section ({n_ends}), every stereotype section, the meta-properties of OntoUMLClass, and the stereotype table <code>tab:stereotype-properties</code>. The stereotype hierarchy was read from the profile diagrams (<code>img/*.svg</code>), since several abstract stereotypes have no section in the text. <code>profile.xml</code> was not used as a source.</p>
<p>The implementation was read from the generated profile (<code>examples/OntoUML.profile.uml</code>), the rule files (<code>rules/ontouml.ocl</code>, <code>rules/ontouml.evl</code>) and the validator. The allowed-type lists were read by evaluating the rule file's own <code>supertypesAllowed</code> and <code>subtypesAllowed</code> operations and comparing them with the specification's lists. The report generator refuses to produce a report if any specification item is untraced, if a traced rule does not exist, or if a traced rule never fires on the test model.</p>
<p><b>Evidence.</b> <code>examples/valid.uml</code> passes every rule. <code>examples/invalid.uml</code> breaks each rule at least once; the evidence column gives the number of findings and the elements reported. Both models are generated by <code>Examples.java</code> and checked by <code>scripts/smoke.sh</code>.</p>
<dl class="legend">
<dt>{pill(AS)}</dt><dd>Same meaning as the specification. Navigation from a stereotype application to its base element may be corrected, since much of the specification's OCL confuses the two (§1.1).</dd>
<dt>{pill(ADJ)}</dt><dd>Implemented with a change forced by a gap or contradiction in the specification. The change and its reason are given.</dd>
<dt>{pill(INT)}</dt><dd>The specification states the rule only in prose; the reading implemented is given.</dd>
<dt>{pill(MECH)}</dt><dd>Realized by something other than a validation rule, such as the profile's structure or a derivation applied before validation.</dd>
</dl>

<h2 id="stereotypes">Stereotypes</h2>
<p class="counts">{section_counts("stereotypes")}</p>
<table><thead><tr><th>Stereotype</th><th>Parent (diagram)</th><th>Abstract</th><th>Metaclass</th><th>Implementation</th><th>Status</th><th>Note</th></tr></thead>
<tbody>{"".join(rows_stereotypes)}</tbody></table>
<h3>Generalization sets of the profile</h3>
<table><thead><tr><th>Set (diagram)</th><th>Implementation</th><th>Status</th><th>Note</th></tr></thead><tbody>{"".join(rows_gensets)}</tbody></table>

<h2 id="tags">Meta-properties and ontological natures</h2>
<p class="counts">{section_counts("tags")}</p>
<table><thead><tr><th>Item</th><th>Specification</th><th>Implementation</th><th>Status</th><th>Note</th></tr></thead>
<tbody>{"".join(rows_tags)}</tbody></table>

<h2 id="table">Stereotype table (tab:stereotype-properties)</h2>
<p class="counts">{section_counts("table")} · rigidity and sortality are realized by the stereotype hierarchy above</p>
<table><thead><tr><th>Stereotype</th><th>Rigidity, sortality</th><th>restrictedTo</th><th>order</th><th>isAbstract</th><th>Implementation</th><th>Status</th><th>Note</th></tr></thead>
<tbody>{"".join(rows_summary)}</tbody></table>

<h2 id="constraints">Constraints</h2>
<p class="counts">{section_counts("constraints")}</p>
<table><thead><tr><th>Specification</th><th>Statement</th><th>Implementation</th><th>Status</th><th>Adjustment or reading</th><th>Evidence (invalid.uml)</th></tr></thead>
<tbody>{"".join(rows_constraints)}</tbody></table>

<h2 id="allowed">Allowed supertypes and subtypes</h2>
<p class="counts">{section_counts("allowed")}</p>
<p>Each list is implemented as a table in <code>rules/ontouml.evl</code>. <code>allowedSupertypes</code> checks each generalization's general class against the specific class's list; <code>allowedSubtypes</code> checks the specific class against the general class's list. Where the two lists of the specification disagree (§4), the generalization is reported by one of the two rules.</p>
<table><thead><tr><th>Stereotype</th><th>List</th><th>Specification</th><th>Implementation</th><th>Status</th><th>Note</th></tr></thead>
<tbody>{"".join(rows_allowed)}</tbody></table>

<h2 id="ends">Allowed ends of association stereotypes</h2>
<p class="counts">{section_counts("ends")}</p>
<table><thead><tr><th>Stereotype</th><th>Specification</th><th>Implementation</th><th>Status</th><th>Adjustment</th><th>Evidence (invalid.uml)</th></tr></thead>
<tbody>{"".join(rows_ends)}</tbody></table>

<h2 id="added">Rules added by the implementation</h2>
<p>These rules are not in the specification. None of them forbids a model the specification allows, except where the specification itself presupposes the condition.</p>
<table><thead><tr><th>Rule</th><th>Why</th><th>Evidence (invalid.uml)</th></tr></thead><tbody>{"".join(rows_added)}</tbody></table>
</main>
<footer>Generated from the specification's LaTeX sources and the repository at commit {e(COMMIT)}. Section numbers such as §3.2 refer to a separate report on issues in the specification.</footer>
<script>
document.querySelectorAll('.filters button').forEach(function (button) {{
  button.addEventListener('click', function () {{
    document.querySelectorAll('.filters button').forEach(function (b) {{ b.classList.toggle('on', b === button); }});
    var filter = button.dataset.filter;
    document.querySelectorAll('tbody tr[data-status]').forEach(function (row) {{
      row.classList.toggle('hidden', filter !== 'all' && row.dataset.status !== filter);
    }});
  }});
}});
</script>
</body>
</html>
"""

if problems:
    print("\n".join(problems), file=sys.stderr)
    sys.exit(1)
OUT.write_text(page, encoding="utf-8")
print(f"Wrote {OUT}: {total} items; " + ", ".join(f"{STATUS_TEXT[s]} {n}" for s, n in totals.items()))
