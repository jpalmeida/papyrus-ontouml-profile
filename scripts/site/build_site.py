#!/usr/bin/env python3
"""Builds the project's GitHub Pages site from the repository's own documents.

    python3 scripts/site/build_site.py [OUTPUT_DIR]

The README becomes the home page and each document of docs/ listed in PAGES becomes a page, rendered
by pandoc with scripts/site/template.html. Links between these documents become links between pages;
links to other repository files go to GitHub (links.lua). The generated conformance report is
published as it is, with links back to the site. The script then checks that every link inside the
site reaches an existing page and anchor, and fails otherwise. Needs pandoc 3.

OUTPUT_DIR defaults to target/site. The site is plain files: open OUTPUT_DIR/index.html to preview it.
"""

import html
import re
import shutil
import subprocess
import sys
from pathlib import Path

REPO_URL = "https://github.com/jpalmeida/papyrus-ontouml-profile"
BRANCH = "main"

# Source document, page, navigation label (None: not in the navigation), description.
PAGES = [
    ("README.md", "index.html", None,
     "OntoUML profile for Eclipse Papyrus, with validation against the OntoUML specification."),
    ("docs/TUTORIAL.md", "tutorial.html", "Tutorial",
     "Build and validate an OntoUML employment model in Papyrus, step by step, with screenshots."),
    ("docs/PAPYRUS_PLUGIN.md", "papyrus-plugin.html", "Papyrus plugin",
     "Install and use OntoUML validation and class coloring in Papyrus."),
    ("docs/EXAMPLES.md", "examples.html", "Examples",
     "The OntoUML specification's example figures, drawn in Papyrus and validated."),
    ("docs/CONFORMANCE.md", "conformance.html", "Conformance",
     "How the profile and its rules implement the OntoUML specification, and where they depart from it."),
    ("docs/PAPYRUS_VALIDATION_PLUGIN.md", "plugin-design.html", "Plugin design",
     "Specification of the OntoUML validation and coloring plug-in for Papyrus."),
]
REPORT = ("docs/conformance.html", "conformance-report.html", "Conformance report")
ASSET_DIRS = ["docs/tutorial", "docs/examples"]


def nav_html(current):
    items = []
    for source, page, label, _ in PAGES + [(REPORT[0], REPORT[1], REPORT[2], None)]:
        if label is None:
            continue
        if page == "conformance-report.html":
            continue
        css = ' class="on"' if page == current else ""
        items.append(f'<a href="{page}"{css}>{label}</a>')
        if page == "conformance.html":
            css = ' class="on"' if current == REPORT[1] else ""
            items.append(f'<a href="{REPORT[1]}"{css}>{REPORT[2]}</a>')
    return "".join(items)


def title_of(markdown):
    match = re.search(r"^# (.+)$", markdown, re.MULTILINE)
    if not match:
        raise SystemExit("No title in document")
    return match.group(1).strip()


def render(repo, out, source, page, description, mapping):
    text = (repo / source).read_text(encoding="utf-8")
    command = [
        "pandoc", source, "--from", "gfm", "--to", "html5", "--standalone",
        "--template", str(repo / "scripts/site/template.html"),
        "--lua-filter", str(repo / "scripts/site/links.lua"),
        "--toc", "--toc-depth=2",
        "--metadata", f"source={source}",
        "--metadata", f"pages={mapping}",
        "--metadata", f"repo={REPO_URL}",
        "--metadata", f"branch={BRANCH}",
        "--metadata", f"pagetitle={title_of(text)}",
        "--variable", f"nav={nav_html(page)}",
        "--variable", f"description={html.escape(description)}",
        "--variable", f"repo={REPO_URL}",
        "--variable", f"branch={BRANCH}",
        "--variable", f"source={source}",
        "--output", str(out / page),
    ]
    if page == "index.html":
        command += ["--variable", "home=true"]
    subprocess.run(command, cwd=repo, check=True)


def publish_report(repo, out):
    """The conformance report as generated, with the site's navigation and links that work on the site."""
    text = (repo / REPORT[0]).read_text(encoding="utf-8")

    def repository_link(match):
        return f'href="{REPO_URL}/blob/{BRANCH}/{match.group(1)}"'

    text = re.sub(r'href="\.\./([^"]+)"', repository_link, text)
    text = text.replace('href="CONFORMANCE.md', 'href="conformance.html')
    bar = (
        '<div class="report-bar" style="background:#fff;border-bottom:1px solid #e2e6ee;'
        'font:15px/1.4 -apple-system,BlinkMacSystemFont,\'Segoe UI\',Roboto,Helvetica,Arial,sans-serif;">'
        '<div style="max-width:1440px;margin:0 auto;padding:14px 28px;display:flex;gap:18px;flex-wrap:wrap;">'
        '<a href="index.html" style="font-weight:650;color:#1c2230;text-decoration:none;">OntoUML profile for Papyrus</a>'
        + "".join(
            f'<a href="{page}" style="color:#2b5d8c;text-decoration:none;">{label}</a>'
            for _, page, label, _ in PAGES if label)
        + "</div></div>"
    )
    text, count = re.subn(r"(<body[^>]*>)", r"\1" + bar.replace("\\", "\\\\"), text, count=1)
    if count != 1:
        raise SystemExit(f"No <body> in {REPORT[0]}")
    (out / REPORT[1]).write_text(text, encoding="utf-8")


def check_links(out):
    """Every link and image inside the site reaches an existing file, and every anchor an element."""
    ids = {}
    for page in out.glob("*.html"):
        ids[page.name] = set(re.findall(r'\sid="([^"]+)"', page.read_text(encoding="utf-8")))
    problems = []
    for page in sorted(out.glob("*.html")):
        text = page.read_text(encoding="utf-8")
        for target in re.findall(r'\s(?:href|src)="([^"]*)"', text):
            target = html.unescape(target)
            if re.match(r"^[a-z][a-z0-9+.-]*:", target):
                continue
            path, _, fragment = target.partition("#")
            name = path or page.name
            if not (out / name).exists():
                problems.append(f"{page.name}: no file {path}")
            elif fragment and name.endswith(".html") and fragment not in ids.get(name, set()):
                problems.append(f"{page.name}: no anchor #{fragment} in {name}")
    return problems


def main():
    repo = Path(__file__).resolve().parents[2]
    out = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else repo / "target/site"
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    titles = {source: title_of((repo / source).read_text(encoding="utf-8")) for source, _, _, _ in PAGES}
    titles[REPORT[0]] = ""
    mapping = ";".join(f"{source}={page}|{titles[source]}"
                       for source, page, _, _ in PAGES + [(REPORT[0], REPORT[1], None, None)])
    for source, page, _, description in PAGES:
        render(repo, out, source, page, description, mapping)
    publish_report(repo, out)
    shutil.copy(repo / "scripts/site/site.css", out / "site.css")
    for directory in ASSET_DIRS:
        shutil.copytree(repo / directory, out / Path(directory).name)
    problems = check_links(out)
    if problems:
        print("\n".join(problems), file=sys.stderr)
        raise SystemExit(f"{len(problems)} broken links in the site")
    print(f"Built {len(PAGES) + 1} pages in {out}")


if __name__ == "__main__":
    main()
