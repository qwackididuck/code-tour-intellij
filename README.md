<div align="center">

<img src="src/main/resources/icons/codeTourStep.svg" alt="Code Tour flag" width="72" height="72">

# Code Tour Studio

**Record and replay guided tours of a codebase, right inside your IDE.**

[![Build](https://github.com/qwackididuck/code-tour-intellij/actions/workflows/build.yml/badge.svg)](https://github.com/qwackididuck/code-tour-intellij/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/qwackididuck/code-tour-intellij?color=3574F0)](https://github.com/qwackididuck/code-tour-intellij/releases)
[![License: MIT](https://img.shields.io/badge/license-MIT-green)](LICENSE)
[![IntelliJ IDEA](https://img.shields.io/badge/IntelliJ%20IDEA-2026.3%2B-000000?logo=intellijidea&logoColor=white)](https://www.jetbrains.com/idea/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Gradle](https://img.shields.io/badge/Gradle-9-02303A?logo=gradle&logoColor=white)](https://gradle.org/)
[![VS Code CodeTour compatible](https://img.shields.io/badge/format-VS%20Code%20CodeTour%20compatible-007ACC?logo=visualstudiocode&logoColor=white)](https://github.com/microsoft/codetour)
[![ktlint](https://img.shields.io/badge/code%20style-ktlint-8A2BE2)](https://pinterest.github.io/ktlint/)
[![detekt](https://img.shields.io/badge/static%20analysis-detekt-0C8CE9)](https://detekt.dev/)
![Status](https://img.shields.io/badge/status-early-orange)

</div>

---

Walk a teammate (or future you) through a codebase step by step: each step opens a file, highlights the
relevant lines and explains them in Markdown. Tours are plain `.tour` files kept in your repository, in the
same format as the [VS Code CodeTour](https://github.com/microsoft/codetour) extension — so a team split
between IDEs can share the same tours.

## Features

| | |
|---|---|
| **Guided playback** | A tool window lists your tours; *Previous* / *Next* opens the file, line and selection of each step. |
| **Capture from the editor** | Right-click → **Add to Code Tour…**, or click the flag-with-plus that appears in the gutter when you hover a line. Selected code is kept as the step's selection. |
| **Gutter flags** | Every line that is a step shows a flag. Click it to jump to that step in the tool window. |
| **Full editing** | Edit, reorder and delete steps; rename and delete tours. |
| **Markdown descriptions** | CommonMark plus tables and ~~strikethrough~~. `[see step 2](#2)` jumps between steps, relative links open project files, `http(s)` links open the browser. |
| **Resilient anchors** | Point a step at a `line`, at a regex `pattern` (survives edits above it), at a `selection`, or at a whole `directory`. |
| **Light & dark** | Icons and code blocks follow the IDE theme. |

> **Security.** Tours come from the repository, so they are treated as untrusted: raw HTML in descriptions is
> displayed as text, never interpreted, and `javascript:`-style link targets are dropped.

## Getting started

### Install

Not on the JetBrains Marketplace yet. Build the zip and install it from disk:

```sh
task build        # → build/distributions/code-tour-studio-*.zip
```

Then **Settings → Plugins → ⚙ → Install Plugin from Disk…**

### Create your first tour

1. Open a file, put the caret on an interesting line (or select a block).
2. Right-click → **Add to Code Tour…**, choose **New tour…**, give it a title and describe the step.
3. Repeat in other files, then open the **Code Tour** tool window on the right and step through it.

The result is a file such as `.tours/onboarding.tour` that you commit like any other source file.

## Tour format

```json
{
  "title": "Onboarding",
  "steps": [
    { "file": "src/Main.kt", "line": 12, "title": "Entry point", "description": "Starts **here**." },
    { "file": "src/Main.kt", "pattern": "fun parse", "description": "Matched by regex, not by line number." },
    { "directory": "src/ui", "description": "Directory steps select the folder in the Project view." }
  ]
}
```

- Lines and columns are **1-based**.
- Tours are read from `.tours/` and `.vscode/tours/`.
- Supported step keys: `file`, `directory`, `line`, `pattern`, `selection`, `title`, `description`.
- Unknown keys (such as `$schema`) are dropped when the plugin rewrites a file.

See [`.tours/architecture.tour`](.tours/architecture.tour) for a tour of this plugin, written with itself.

## Development

Requirements: JDK 17+ to start Gradle (the build provisions the JDK 25 that the IDE target needs) and
[Task](https://taskfile.dev).

```sh
task run      # launch a sandbox IntelliJ with the plugin installed
task test     # unit + platform tests
task lint     # ktlint + detekt
task format   # auto-fix ktlint issues
task verify   # plugin structure + binary compatibility with the target IDE
task build    # distributable zip
```

### Releasing

Fully automated on every push to `main`, driven by [conventional commits](https://www.conventionalcommits.org/):

| Commits since the last release | Result |
|---|---|
| `feat:` | minor bump (`0.1.0` to `0.2.0`) |
| `fix:` / `perf:` | patch bump (`0.1.0` to `0.1.1`) |
| `feat!:` / `BREAKING CHANGE:` | major bump (minor while still `0.x`) |
| only `ci`, `chore`, `docs`, `test`, `refactor`, `build`, `style` | no release |

When a release is warranted, CI lints, tests and builds the plugin with that version, then creates the
`vX.Y.Z` tag and a GitHub Release with `code-tour-studio-X.Y.Z.zip` attached and generated release notes.
`pluginVersion` in `gradle.properties` is only a placeholder for local builds.
The version logic lives in [`.github/scripts/next-version.sh`](.github/scripts/next-version.sh) and is tested.

If the `PUBLISH_TOKEN` secret exists, the same workflow also signs and publishes the plugin to the
JetBrains Marketplace. The first upload must be done by hand: see [docs/publishing.md](docs/publishing.md).

<details>
<summary>Project layout</summary>

```
src/main/kotlin/dev/codetour/
├── model/                 Tour data classes + JSON (Gson), no platform dependency
├── MarkdownRenderer.kt    Markdown → HTML (commonmark-java), HTML escaped
├── TourService.kt         Loads/saves tours, watches .tour files, caches state
├── StepNavigator.kt       Opens the file / line / selection of a step
├── StepMarkers.kt         Gutter flags and the hover "add" icon
├── actions/               "Add to Code Tour…" and its dialog
└── ui/                    Tool window
```

</details>

**Stack:** Kotlin · [IntelliJ Platform Gradle Plugin](https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin.html) 2.x ·
Gson · commonmark-java

## License

[MIT](LICENSE)
