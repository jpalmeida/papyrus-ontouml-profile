# Third-party notices

Reviewed on 2026-12-02 against `pom.xml`, `scripts/eclipse-bundles.txt`,
the resolved Maven compile classpath, dependency POMs (including parents),
and the matching JARs' legal files. The inventory includes runtime transitive
dependencies. Build tools and the separately installed Papyrus application are
not shipped by this repository and are outside this inventory.

The project's original code is licensed under [MIT](LICENSE). Third-party content retains
its upstream terms; this file does not relicense it. No dependency JARs or
third-party Java sources are tracked. Maven and the bootstrap script download
libraries separately into the local Maven repository and ignored `target/`.
The copies below document their terms and support future distributions.

## Dependency inventory

Coordinates are `groupId:artifactId:version`. Local Eclipse coordinates are
assigned by the bootstrap script, whose generated POMs omit license metadata.

| Coordinate | License and included notices |
| --- | --- |
| `local.eclipse.simrel:org.eclipse.uml2.uml:5.5.0.v20221116-1811` | EPL-2.0; conflicting older about text (see below); [upstream about](third-party/org.eclipse.uml2.uml-5.5.0.v20221116-1811/about.html) |
| `local.eclipse.simrel:org.eclipse.uml2.common:2.5.0.v20221116-1811` | EPL-2.0; conflicting older about text (see below); [upstream about](third-party/org.eclipse.uml2.common-2.5.0.v20221116-1811/about.html) |
| `local.eclipse.simrel:org.eclipse.uml2.types:2.5.0.v20221116-1811` | EPL-2.0; conflicting older about text (see below); [upstream about](third-party/org.eclipse.uml2.types-2.5.0.v20221116-1811/about.html) |
| `local.eclipse.simrel:org.eclipse.uml2.uml.resources:5.5.0.v20221116-1811` | EPL-2.0; conflicting older about text (see below); [upstream about](third-party/org.eclipse.uml2.uml.resources-5.5.0.v20221116-1811/about.html) |
| `local.eclipse.simrel:org.eclipse.uml2.uml.profile.standard:1.5.0.v20221116-1811` | EPL-2.0; conflicting older about text (see below); [upstream about](third-party/org.eclipse.uml2.uml.profile.standard-1.5.0.v20221116-1811/about.html) |
| `local.eclipse.simrel:org.eclipse.ocl:3.22.0.v20240902-1518` | EPL-2.0; conflicting older about text (see below); [upstream about](third-party/org.eclipse.ocl-3.22.0.v20240902-1518/about.html) |
| `local.eclipse.simrel:org.eclipse.ocl.ecore:3.22.0.v20240902-1518` | EPL-2.0; conflicting older about text (see below); [upstream about](third-party/org.eclipse.ocl.ecore-3.22.0.v20240902-1518/about.html) |
| `local.eclipse.simrel:org.eclipse.ocl.common:1.22.0.v20240902-1518` | EPL-2.0; conflicting older about text (see below); [upstream about](third-party/org.eclipse.ocl.common-1.22.0.v20240902-1518/about.html) |
| `local.eclipse.simrel:lpg.runtime.java:2.0.17.v201004271640` | EPL-1.0; [upstream about](third-party/lpg.runtime.java-2.0.17.v201004271640/about.html) |
| `org.eclipse.emf:org.eclipse.emf.common:2.45.0` | EPL-2.0; [upstream about](third-party/org.eclipse.emf.common-2.45.0/about.html) |
| `org.eclipse.emf:org.eclipse.emf.ecore:2.42.0` | EPL-2.0; embedded XML4J/Xerces terms; [upstream about](third-party/org.eclipse.emf.ecore-2.42.0/about.html) |
| `org.eclipse.platform:org.eclipse.osgi:3.23.100` | EPL-2.0; Apache-2.0 for OSGi materials; [upstream about](third-party/org.eclipse.osgi-3.23.100/about.html) |
| `org.eclipse.emf:org.eclipse.emf.ecore.xmi:2.40.0` | EPL-2.0; [upstream about](third-party/org.eclipse.emf.ecore.xmi-2.40.0/about.html) |
| `org.eclipse.emf:org.eclipse.emf.mapping.ecore2xml:2.13.0` | EPL-2.0; [upstream about](third-party/org.eclipse.emf.mapping.ecore2xml-2.13.0/about.html) |
| `org.eclipse.epsilon:org.eclipse.epsilon.emc.emf:2.9.0` | EPL-2.0; [license](third-party/EPL-2.0.txt) |
| `org.eclipse.epsilon:org.eclipse.epsilon.eol.engine:2.9.0` | EPL-2.0; [license](third-party/EPL-2.0.txt) |
| `org.eclipse.epsilon:org.eclipse.epsilon.common:2.9.0` | EPL-2.0; [license](third-party/EPL-2.0.txt) |
| `org.antlr:antlr-runtime:3.5.2` | BSD-3-Clause; [license and copyrights](third-party/antlr-runtime-3.5.2/LICENSE.txt) |
| `commons-collections:commons-collections:3.2.2` | Apache-2.0; [NOTICE](third-party/commons-collections-3.2.2/META-INF/NOTICE.txt), [license](third-party/commons-collections-3.2.2/META-INF/LICENSE.txt) |
| `org.eclipse.emf:org.eclipse.emf.ecore.change:2.14.0` | EPL-2.0; [upstream about](third-party/org.eclipse.emf.ecore.change-2.14.0/about.html) |
| `commons-logging:commons-logging:1.2` | Apache-2.0; [NOTICE](third-party/commons-logging-1.2/META-INF/NOTICE.txt), [license](third-party/commons-logging-1.2/META-INF/LICENSE.txt) |
| `org.eclipse.epsilon:org.eclipse.epsilon.evl.engine:2.9.0` | EPL-2.0; [license](third-party/EPL-2.0.txt) |
| `org.eclipse.epsilon:org.eclipse.epsilon.erl.engine:2.9.0` | EPL-2.0; [license](third-party/EPL-2.0.txt) |

## Redistributed in the Papyrus validation feature

The p2 update site built by `plugin/build.sh` redistributes these bundles
unmodified, because Papyrus Desktop 7.1.0 does not include them. They are pinned
by version and SHA-256 in [plugin/thirdparty.txt](plugin/thirdparty.txt). All
other runtime dependencies, including EMF, UML2, OCL and ANTLR, come from the
user's Papyrus installation and are not redistributed.

| Bundle | License and included notices |
| --- | --- |
| `org.eclipse.epsilon.common` 2.9.0.202610022019 | EPL-2.0; `about.html` and `EPL-2.0.html` inside the bundle |
| `org.eclipse.epsilon.eol.engine` 2.9.0.202610022019 | EPL-2.0; `about.html` and `EPL-2.0.html` inside the bundle |
| `org.eclipse.epsilon.erl.engine` 2.9.0.202610022019 | EPL-2.0; `about.html` and `EPL-2.0.html` inside the bundle |
| `org.eclipse.epsilon.evl.engine` 2.9.0.202610022019 | EPL-2.0; `about.html` and `EPL-2.0.html` inside the bundle |
| `org.eclipse.epsilon.emc.emf` 2.9.0.202610022019 | EPL-2.0; `about.html` and `EPL-2.0.html` inside the bundle |
| `org.apache.commons.collections` 3.2.2 (Maven Central `commons-collections:commons-collections:3.2.2`) | Apache-2.0; `META-INF/LICENSE.txt` and `META-INF/NOTICE.txt` inside the bundle |

The feature `org.example.ontouml.validation` also carries this file, the
project's [LICENSE](LICENSE), the [EPL-2.0 text](third-party/EPL-2.0.txt), and
copies of the Commons Collections license and NOTICE.

## Attributions and license copies

This product includes software developed by the Apache Software Foundation
(http://www.apache.org/).

* Eclipse UML2, OCL, EMF and Equinox/OSGi: Eclipse contributors; retain the
  individual `about.html` files under [third-party/](third-party/).
* LPG runtime: software developed by the LPG Project at SourceForge.net;
  [EPL-1.0 text](third-party/lpg.runtime.java-2.0.17.v201004271640/about_files/epl-v10.html).
  Eclipse OCL also includes LPG-derived grammar definitions and generated parser
  code, described in its copied `about.html`.
* Eclipse Epsilon: [EPL-2.0 text](third-party/EPL-2.0.txt), copied from the
  [2.9 release](https://github.com/eclipse-epsilon/epsilon/blob/2.9/LICENSE).
  Its Maven JARs contain no standalone license file; the parent POM declares
  EPL-2.0.
* ANTLR 3.5.2 runtime: Copyright (c) 2005-2009 Terence Parr;
  Copyright (c) 2012 Terence Parr; Copyright (c) 2012 Sam Harwell.
  Both distinct BSD license headers from the matching source archive are
  preserved, with the applicable filenames, in its linked license file.
* Apache Commons Collections: Copyright 2001-2015 The Apache Software Foundation.
* Apache Commons Logging: Copyright 2003-2014 The Apache Software Foundation.
  Both original NOTICE and license files are copied without changes.
* EMF Ecore's XML4J-derived code: Copyright (c) 1999-2004 The Apache Software
  Foundation. Its Xerces2-derived code: Copyright 1999-2010 The Apache Software
  Foundation. The complete terms, including the older XML4J redistribution
  conditions, are preserved in Ecore's `about.html`.
* Equinox's OSGi materials: Copyright (c) 2000, 2006 OSGi Alliance.
  See its `about.html` and accompanying `about_files/LICENSE-2.0.txt`.

The pinned UML2 and OCL JAR manifests declare "Eclipse Public License v2.0",
while their `about.html` files say "Version 1.0" but link to the EPL-2.0 page.
This upstream inconsistency is recorded rather than silently changing the
notices. Both EPL versions are included. Confirm the applicable terms with
upstream before redistributing those bundles under a single asserted version.

## Obtaining corresponding source and redistributing libraries

Eclipse library source is available under the applicable EPL from these
upstream locations:

* UML2 and OCL: the [2025-06 p2 repository](https://download.eclipse.org/releases/2025-06/202506111000/).
  Matching source bundles use `plugins/<bundle>.source_<version>.jar` with the
  bundle names and versions in `scripts/eclipse-bundles.txt` (excluding LPG).
  Project repositories: [UML2](https://github.com/eclipse-uml2/uml2) and
  [OCL](https://github.com/eclipse-ocl/org.eclipse.ocl).
* LPG 2.0.17: the [LPG project](https://sourceforge.net/projects/lpg/).
* EMF and Equinox: matching `-sources.jar` artifacts in
  [Maven Central](https://repo.maven.apache.org/maven2/), using the coordinates
  above. Repositories: [EMF](https://github.com/eclipse-emf/org.eclipse.emf)
  and [Equinox](https://github.com/eclipse-equinox/equinox).
* Epsilon: the [2.9 source release](https://github.com/eclipse-epsilon/epsilon/tree/2.9)
  and matching `2.9.0` source artifacts in Maven Central.
* ANTLR: the [3.5.2 source release](https://github.com/antlr/antlr3/tree/3.5.2)
  and `org/antlr/antlr-runtime/3.5.2/antlr-runtime-3.5.2-sources.jar` in Maven Central.
* Apache Commons: matching source artifacts in Maven Central for
  [Collections](https://commons.apache.org/proper/commons-collections/) and
  [Logging](https://commons.apache.org/proper/commons-logging/).

When distributing these libraries with this project, include their licenses,
copyrights and notices, preserve the legal files inside unmodified JARs, and
provide recipients with the corresponding EPL source and instructions for
obtaining it. Include source changes if distributing modified EPL libraries.
These requirements follow the applicable upstream license texts, including
[EPL-1.0 section 3](https://www.eclipse.org/legal/epl-v10.html) and
[EPL-2.0 section 3](https://www.eclipse.org/legal/epl-2.0/).
A notice inventory alone does not replace those distribution obligations.
Regenerate the inventory and review embedded content when dependencies change.

## OntoUML profile provenance and pending OMG submission

`profile/ontouml.properties` identifies its source as the MagicDraw 2026x export
"2026-11-03 - OntoUML Profile.xml". `rules/ontouml.ocl` and `rules/ontouml.evl`
reuse validation rule names and messages from that export; the generated
`examples/OntoUML.profile.uml` incorporates the profile definitions.
The README documents the adaptations, including the flattened packages,
renamed property stereotype, tag defaults and validation changes.

The repository maintainer reports that the source OntoUML Profile XMI is
currently being submitted to the Object Management Group (OMG), with a license
intended to allow broad use without restrictions. The final license text and
attribution terms are not yet available in this repository. This records the
submission status and licensing intent; it does not assert that OMG has already
published or licensed the profile.

Once the license is available, record its source URL, rights holder, final terms
and required notices here. The repository's MIT license covers its original
code and does not replace the source profile's eventual license or establish a
present license grant for the material transcribed from it. The MagicDraw application's license does not govern a user-authored
model exported from it.
