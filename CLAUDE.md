# Monk Mode

A personal Android app of discipline tools. The first tool is a gym log. This repository is **public**.

## Start

Building starts when the owner asks for it in the session. From then on, take open issues labelled `ready-for-agent` whose blockers are all closed, lowest number first, and continue without asking between issues. Issues labelled `ready-for-human` wait for the owner.

## Read before you act

| Before you | Read |
|---|---|
| Name anything in code, UI or docs | `GLOSSARY.md`. Use its words, and add a term there when a new one is needed |
| Build a ticket | The GitHub issue, and the issues it is blocked by. |
| Build or change behaviour that is not built yet | `docs/gym-log-spec.md` |
| Touch data, files, modules, versions, tests or CI | `docs/gym-log-design.md` |
| Build a screen | `docs/mockup/gym-log.html`, opened in a browser at phone width |
| Go against something that looks odd | `docs/adr/` |

If a document has already been deleted, its part is built: read the code and tests.

## Documents

Code and tests are the source of truth for what the app does. The spec and design cover only what is **not built yet**: the work that finishes a part also deletes it from them.

When the spec leaves a behaviour open, choose the simplest option that fits it, write the choice into the spec in its own commit, and mention it in the issue. Ask the owner only when the choice could lose or change recorded data, needs a permission, goes against the approved spec, or costs money.

## Guardrails

- **Public repository:** tracked files, commit messages and issues contain only made-up data. `private/` holds the owner's personal notes. It is git-ignored: read it for context, and keep its contents out of everything tracked.
- **Copyright:** everything tracked is made for this project. Draw icons and write texts and code yourself. Something from elsewhere may come in only when its license allows it, with its notice kept next to it. That rules out code from Stack Overflow and articles, and images, icons, fonts, sounds and texts from other apps. Libraries in the app need one of the licenses listed in `docs/third-party.md`.
- **Permissions:** the manifest asks for none. Adding one, `INTERNET` above all, needs the owner's approval.
- **Versions:** stable releases only, in `android/gradle/libs.versions.toml`. The design explains why Kotlin is held back.
- **Data:** the owner's training log lives only on their phone. A saved schema never changes, every database change ships with a tested migration, and every Backup version stays readable.

## Code

- **Structure:** rules are functions in `gymlog-domain`. Stores are plain classes that hide Room, without interfaces. A second tool gets its own `<tool>-domain` module and `<tool>` package.
- **Tests:** every rule has one named after it. Others use real stores, a database in memory and a fixed clock. Main flows run in both languages.
- **Look:** pale, with one blue accent for what can be tapped or is done, and no picture but the bird. Contrast is at least 4.5 to 1, touch targets 48dp, and the phone's text size counts.

## Working on an issue

1. **Claim it:** assign the issue, and comment with the planned commits, one purpose per line.
2. **Isolate it:** create a worktree in `.claude/worktrees/` on a new branch `issue/<number>-<short-name>` from the latest `origin/main`.
3. **Build it** in small commits.
4. **Check it** against the issue's end state and the definition of done. Then let a fresh agent review the branch with the `code-review` skill, and fix the real problems.
5. **Land it:** rebase onto the latest `origin/main`, push the branch, and wait for green CI. Then push the same commits to `main` as a fast-forward. If `main` has moved in the meantime, repeat this step.
6. **Close it:** comment how each end state item was verified, close the issue, and remove the worktree and the branch.

There are no pull requests, except those from Dependabot. Its minor and patch updates merge by themselves when the checks are green. Before you start a new issue, look at `gh pr list`: a red update or a major one is work for an agent, and lands like an issue.

**Roles:** the main session orchestrates. It gives each issue to a fresh agent for steps 1 to 4, has another fresh agent review it, and does steps 5 and 6 itself. Agents answer with a short report: the commits, how each end state item was verified, decisions, and open problems. Logs and code stay out of the report.

**Memory:** on the owner's computer, start every Gradle command with `.claude/bin/heavy build` and the emulator with `.claude/bin/heavy phone`, both from the main checkout. They run one build and one emulator at a time, inside a memory limit. Stop the emulator as soon as its check is done. `/tmp` is held in memory there, so clones and builds for a check go into `.claude/worktrees/`.

**In parallel:** up to two issues at once, each in its own worktree. Issues that change the database schema or the Backup format run one after the other. When CI on `main` is red, fixing it comes before everything else.

## Commits

**Every commit has a single purpose.** This matters more than its size.

- **Test for it:** the subject line says everything the commit does, without "and". If it cannot, split the commit.
- A rule with its tests is one purpose. A refactoring, a dependency change, a formatting change and a new behaviour are four. Make the refactoring first, in its own commit, so the behaviour change stays easy to read.
- **Size is the warning sign:** aim for under 200 changed lines, and stay under 400. Added and deleted lines both count, tests included. Not counted: generated files (Gradle wrapper, Room schemas), pure renames, and `docs/`.
- **Green:** every commit builds and passes the tests on its own.
- **Too big?** Split by rule or by layer inside the issue: model, then rule, then storage, then screen. Code and its tests stay together.
- **Message:** a short imperative subject such as `Add unit conversion to Workout`, then why, if it is not obvious, and the issue number.

## Definition of done

- Every end state item of the issue is verified, in the way the issue describes.
- CI is green on `main`.
- New text exists in Korean and English, and new screens were looked at in light and dark mode.
- What was built is deleted from the design, and from the spec once the user can see it in the app.

## Issues and labels

All work is in this repository's GitHub issues. Use the `gh` CLI. When a skill speaks of the issue tracker or of tickets, it means these issues.

- **Blockers** are GitHub's own issue dependencies: `gh issue create --blocked-by 3,16`, or `gh issue edit 19 --add-blocked-by 31`. An issue can start when all its blockers are closed.
- **Labels** tell who acts next:

| Label | Meaning |
|---|---|
| `needs-triage` | New, nobody has looked at it yet |
| `needs-info` | A question has to be answered first |
| `ready-for-agent` | Described well enough for an agent to build it alone |
| `ready-for-human` | Only the owner can do it |
| `wontfix` | Decided against |
