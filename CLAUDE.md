# Monk Mode

A personal Android app of discipline tools. The first tool is a gym log. This repository is **public**.

## Gate

Build only the ticket the owner asked for. The spec is approved, but its approval does not start any work by itself.

## Read before you act

| Before you | Read |
|---|---|
| Name anything in code, UI or docs | `GLOSSARY.md`. Use its words, and add a term there when a new one is needed |
| Build a ticket | The GitHub issue, and the issues it is blocked by. While `docs/gym-log-plan.md` exists, the tickets are still a draft there |
| Build or change behaviour that is not built yet | `docs/gym-log-spec.md` |
| Touch data, files, modules, versions, tests or CI | `docs/gym-log-design.md` |
| Build a screen | `docs/mockup/gym-log.html`, opened in a browser at phone width |
| Go against something that looks odd | `docs/adr/` |

If a document has already been deleted, its part is built: read the code and tests.

## Documents

Code and tests are the source of truth for what the app does. The spec, design and plan cover only what is **not built yet**: the pull request that finishes a part deletes it from them. When the spec leaves a behaviour open, ask the owner and write the answer into the spec before building it.

## Guardrails

- **Public repository:** tracked files, issues and pull requests contain only made-up data. `private/` holds the owner's personal notes. It is git-ignored: read it for context, and keep its contents out of everything tracked.
- **Permissions:** the manifest asks for none. Adding one, `INTERNET` above all, needs the owner's approval.
- **Versions:** stable releases only, in `android/gradle/libs.versions.toml`. The design explains why Kotlin is held back.
- **Data:** the owner's training log lives only on their phone. From the first release on, every database change ships with a tested migration, and every Backup version stays readable.

## Commits and pull requests

**Every commit has a single purpose.** This matters more than its size.

- **Test for it:** the subject line says everything the commit does, without "and". If it cannot, split the commit.
- A rule with its tests is one purpose. A refactoring, a dependency change, a formatting change and a new behaviour are four. Make the refactoring first, in its own commit, so the behaviour change stays easy to read.
- **Size is the warning sign:** aim for under 200 changed lines, and stay under 400. Added and deleted lines both count, tests included. Not counted: generated files (Gradle wrapper, Room schemas), pure renames, and `docs/`.
- **Green:** every commit builds and passes the tests on its own.
- **Plan the commits first.** Before writing code for a ticket, list its commits in the issue, one purpose per line. Commit each step when it is green, then start the next one.
- **Too big?** Split by rule or by layer inside the ticket: model, then rule, then storage, then screen. Code and its tests stay together.
- **Message:** a short imperative subject such as `Add unit conversion to Workout`, then why, if it is not obvious, and the issue number.
- **Pull requests:** aim for under 500 changed lines, and stay under 1000. A larger ticket becomes several pull requests. The description says what changed, how it was checked, and has light and dark screenshots for a changed screen.
- Work on a branch from `main`. The owner merges, with **rebase and merge**, so the small commits stay in the history.

## Agent skills

### Issue tracker

Work is tracked in this repository's GitHub issues, through the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

The five default labels, with `ready-for-agent` and `ready-for-human` telling who can take an issue. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one `GLOSSARY.md` and `docs/adr/` at the root. See `docs/agents/domain.md`.
