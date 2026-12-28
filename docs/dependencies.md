# Abhängigkeiten und Lizenzen / Dependencies and licences · 4.0.0

Stand / Updated: 2026-12-28. [Übersicht / Index](README.md).

## Grundlage / Baseline

Die folgenden Angaben stammen aus `pom.xml`, den lokal aufgelösten Maven-Artefakten, `package.json`, `package-lock.json` und den eingebundenen Browser-Dateien. Sie dokumentieren den geprüften Projektstand, keine Aussage über die jeweils neueste verfügbare Version oder eine vollständige Sicherheitsprüfung.

These versions describe the checked project contents, based on the Maven artifacts, package lock and bundled assets. They are not a claim about the latest available release or a complete vulnerability assessment. Java 21 is the language baseline; Node.js is needed only for development/browser tests.

| Komponente / Component        | Version                 | Lizenz / Licence                                   |
| ----------------------------- | ----------------------- | -------------------------------------------------- |
| Zeus Charge Control           | 4.0.0                   | Apache-2.0                                         |
| Spring Boot / Spring Data JPA | 4.2.1                   | Apache-2.0                                         |
| Spring Framework              | 7.1.1                   | Apache-2.0                                         |
| Jackson core/databind         | 3.1.9                   | Apache-2.0                                         |
| Apache Tomcat                 | 11.0.30                 | Apache-2.0                                         |
| Apache HttpClient             | 5.6.5                   | Apache-2.0                                         |
| Hibernate ORM                 | 7.4.18.Final            | Apache-2.0, according to the resolved artifact POM |
| H2                            | 2.5.252                 | MPL-2.0 / EPL-1.0                                  |
| Thymeleaf                     | 3.1.7.RELEASE           | Apache-2.0                                         |
| Spring Retry                  | 2.0.13                  | Apache-2.0                                         |
| Bootstrap CSS / JS            | 5.3.9                   | MIT                                                |
| Font Awesome Free             | 7.3.1                   | CSS: MIT; font: SIL OFL 1.1                        |
| Chart.js                      | 4.6.3                   | MIT                                                |
| Luxon                         | 3.7.2                   | MIT                                                |
| chartjs-adapter-luxon         | 1.3.1                   | MIT                                                |
| Roboto font                   | 3.009; local v47 subset | SIL OFL 1.1                                        |
| Maven Enforcer                | 3.7.0                   | Apache-2.0; build tool / Build-Werkzeug            |
| Playwright                    | 1.66.1                  | Apache-2.0; development only / nur Entwicklung     |
| axe Playwright                | 4.14.1                  | MPL-2.0; development only / nur Entwicklung        |
| Prettier                      | 3.10.3                  | MIT; development only / nur Entwicklung            |

Die Übersicht nennt zentrale Java-Komponenten; sie ersetzt nicht die vollständigen Lizenzhinweise der einzelnen Artefakte. Die unveränderte H2-Abhängigkeit wird ohne Gewähr bereitgestellt; ihre Original-Lizenz enthält die vollständigen Bedingungen und Haftungshinweise. Die Oberfläche verwendet nur diese bereits geprüften Bibliotheken. Es kommt keine weitere UI-Komponente hinzu. Apache-2.0- und MIT-Code, SIL-OFL-Schriften sowie unveränderte MPL-2.0-/EPL-Bibliotheken dürfen in diesem Apache-2.0-Projekt mit ihren Originalhinweisen ausgeliefert werden. GPL-Komponenten werden nicht eingebunden.

This table lists key Java components, not every transitive artifact. The unmodified H2 dependency is provided without warranties; its original licence contains the full terms and liability notices. The interface uses only these already reviewed libraries. No further UI component was added. Apache-2.0 and MIT code, SIL OFL fonts, and unmodified MPL-2.0/EPL libraries may be shipped in this Apache-2.0 project together with their original notices. GPL components are not included.

## Browser-Dateien und Schriften / Browser assets and fonts

`scripts/vendor-assets.cjs` synchronisiert Browser-Dateien und deren Original-Lizenzen aus den festgeschriebenen npm-Paketen. Nicht direkt in minimierten Fremdbibliotheken editieren. Die separate Roboto-Datei bleibt erhalten; ihre Metadaten nennen Version 3.009 und die Open Font License. Sie wurde zuvor fälschlich als Apache-2.0 bezeichnet. Der passende Originaltext liegt jetzt ebenfalls lokal vor.

The vendor script copies browser files and original licences from pinned npm packages. Do not edit minified third-party files directly. The separately bundled Roboto file identifies version 3.009 and the Open Font License in its metadata; the previous Apache-2.0 notice was incorrect and has been corrected. Its original licence is now bundled locally.

Lokale Originaltexte / Local original notices:

- [Project · Apache-2.0](../src/main/resources/static/vendor-licenses/zeus-charge-control.txt)
- [Bootstrap](../src/main/resources/static/vendor-licenses/bootstrap.txt)
- [Font Awesome Free](../src/main/resources/static/vendor-licenses/fortawesomefontawesome-free.txt)
- [Chart.js](../src/main/resources/static/vendor-licenses/chart.js.txt)
- [Luxon](../src/main/resources/static/vendor-licenses/luxon.txt)
- [chartjs-adapter-luxon](../src/main/resources/static/vendor-licenses/chartjs-adapter-luxon.txt)
- [Roboto · SIL OFL 1.1](../src/main/resources/static/vendor-licenses/roboto.txt)

Font Awesome wird als CSS und Schrift ausgeliefert; die in seinem Lizenztext ebenfalls beschriebene CC-BY-Lizenz betrifft SVG-/JS-Icons. Zeus liefert diese Font-Awesome-Iconformate hier nicht aus.

Font Awesome is shipped as CSS and a font. Its separate CC-BY licence applies to SVG/JS icons, which are not shipped here. The TT mark is a project SVG adaptation of the supplied branding, not a Font Awesome icon.

Die App-Infoseiten `/license?lang=de` und `/license?lang=en` sowie die statischen Kopien `license_de.html` und `license_en.html` verwenden dieselben Angaben. Browser-Dateien und Lizenztexte werden lokal ausgeliefert; die App benötigt kein CDN.

The in-app and static licence pages use the same notices. Browser files and licence texts are served locally; the application needs no CDN. Upstream attribution and licence files must remain with redistributed assets.

## Reproduzieren / Reproduce

Mit JDK 21, Maven >= 3.9 und für Browser-Tests Node.js >= 22 / With JDK 21, Maven >= 3.9 and Node.js >= 22 for browser tooling:

```bash
mvn -B verify
mvn dependency:list -DincludeScope=runtime
npm ci --ignore-scripts
npm run vendor
npm run format:check
npm run test:ui
```

Der ausführbare JAR enthält die Java-Laufzeitabhängigkeiten. Die ZIP-Erstellung ergänzt Startskripte, eine neutrale Konfigurationsvorlage und lokale Lizenztexte. Private Konfiguration und Zugangsdaten gehören nicht ins Paket oder Repository. [Deployment](deployment.md).

The executable JAR includes Java runtime dependencies. The ZIP adds launchers, a neutral configuration example and local notices. Private configuration and credentials must remain outside the package and repository. [Verification](verification.md).

## Quellen / Sources

- [Font Awesome Free licence](https://fontawesome.com/license/free)
- [Roboto Classic original OFL](https://github.com/googlefonts/roboto-classic/blob/main/OFL.txt)
- [H2 licence](https://h2database.com/html/license.html)
- [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)

Maßgeblich sind die Originaltexte und die konkret ausgelieferten Artefakte. / The original notices and the actual distributed artifacts govern.
