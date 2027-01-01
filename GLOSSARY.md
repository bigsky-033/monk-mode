# Gym Log

The first tool in monk-mode: a personal log of gym and home training. It records what was done and makes past training easy to look up; it does not teach exercises.

## Language

### Catalog

**Exercise**:
One item in the catalog, such as leg press or pull-up, with one main name and one continuous history.
_Avoid_: Workout, movement, activity

**Part**:
One movement inside an **Exercise**. A **Superset** has two or more; every other **Exercise** has exactly one.
_Avoid_: Movement, sub-exercise

**Superset**:
An **Exercise** made of two or more **Parts** performed back to back in rounds. It has its own name and history, separate from any **Exercise** that trains one of its **Parts** alone.
_Avoid_: Combo, circuit, linked exercises

**Shared Weight**:
One weight that two or more **Parts** of a **Superset** use together, such as the same dumbbells. It is entered once per **Set**, and every one of these **Parts** keeps it.
_Avoid_: Common weight, same weight. Only on screen, where they explain themselves, the app says "Same weight for all parts" and "공통 무게".

**Exercise Type**:
What a **Part** is measured by: weight and reps, reps only, weight and time, time, cardio (speed, minutes, incline), or just done.
_Avoid_: Category, kind

**Default Unit**:
The weight unit, kg or lb, that a **Part** normally uses. A **Set** keeps the unit it was recorded in, even when that differs.
_Avoid_: Exercise unit

**Alias**:
Another name for an **Exercise**, in any language, that finds the same **Exercise**.
_Avoid_: Synonym, nickname

**Tag**:
A free word attached to an **Exercise** for filtering the catalog, such as a body part, equipment or place.
_Avoid_: Category, label

**Fixed Note**:
A note that belongs to an **Exercise** and is shown every time it is performed, such as a machine position.
_Avoid_: Setup note, description

**Hidden**:
What an **Exercise** is when the user does not want to see it any more. It is gone from the list and the search, but stays in every **Workout** and **Routine** that has it.
_Avoid_: Archived, disabled, removed

**Merge**:
To move everything of one **Exercise** to another one and then remove the first. The other one keeps its main name, and the names of the removed one become its **Aliases**.
_Avoid_: Combine, join, replace

### Training

**Workout**:
Everything trained on one calendar date. A date has at most one **Workout**.
_Avoid_: Session, log, day

**Finish**:
To end a **Workout**. Only its **Performed Sets** stay, and it is then a finished **Workout**, for reading. Until then, and when it is edited again, it is a **Workout** in progress.
_Avoid_: Complete, close, save

**Logging view**:
What the Calendar shows of a **Workout** in progress. It has fields for the **Values**, and a tick for each **Set**.
_Avoid_: Edit mode, input screen

**Reading view**:
What the Calendar shows of a finished **Workout**. It has only what was done, and nothing to type into.
_Avoid_: Details, summary

**Forgotten Workout**:
A **Workout** in progress on an earlier date that has not changed for 4 hours. The next time the app is opened, it is finished, or deleted when it has neither a **Performed Set** nor a note. With only a note, it stays in progress.
_Avoid_: Abandoned, stale, unfinished. Only on screen, where nobody should feel blamed, the app says "Earlier workout" and "지난 운동".

**Workout Entry**:
One **Exercise** as it appears in one **Workout**, with its **Sets** and a note for that day.
_Avoid_: Workout exercise, item

**Swap**:
To put another **Exercise** in the place of a **Workout Entry**. It gets a new **Workout Entry**. If the old one has **Performed Sets**, it stays above with only those.
_Avoid_: Replace, change, exchange

**Fill in**:
To start a new **Workout Entry** with the **Performed Sets** of the last time its **Exercise** was done, on an earlier date. They come without their ticks and notes, so they are not training done yet.
_Avoid_: Prefill, autofill. Not **Previous Data**, which is about an import.

**Set**:
One effort within a **Workout Entry**, measured according to the **Exercise Type**. For a **Superset**, one **Set** is one round through all its **Parts**.
_Avoid_: Row, line, record

**Value**:
One number of a **Set**, such as its weight, its reps or its speed. The **Exercise Type** says which **Values** a **Set** has, and which of them it needs before it can be ticked.
_Avoid_: Field, metric, measurement

**Performed Set**:
A **Set** the user has ticked. Only **Performed Sets** count as training done.
_Avoid_: Completed set, done set

**Set Label**:
A short word on a **Set** that says which variation was performed, such as a wide stance or a pause at the bottom. It does not split the **Exercise** history.
_Avoid_: Variant, tag

**Warm-up Set**:
A **Set** marked as preparation. A **Set** is not a **Warm-up Set** unless marked.
_Avoid_: Light set, prep set

**Original Weight**:
What the weight of a **Set** was before its unit was switched. Switching back restores it, as long as no weight was typed in between. It is no record of what was done.
_Avoid_: Previous weight, old weight

**History**:
All **Performed Sets** of one **Exercise**, from every **Workout** that has it, also one in progress.
_Avoid_: Progress, statistics, past sets

**Rest Timer**:
The one stopwatch of the app, for the rest between two **Sets**. It runs only while a **Workout** is in progress, and is not part of the gym log.
_Avoid_: Stopwatch, countdown, break

### Presets

**Routine**:
A reusable preset used to start a **Workout**. Changing the **Workout** never changes the **Routine**.
_Avoid_: Template, preset, program, plan

**Routine Entry**:
One **Exercise** as it appears in one **Routine**, with an optional **Target** and note.
_Avoid_: Routine exercise, item

**Target**:
What a **Routine Entry** suggests: a number of **Sets**, and a short text for each of them, such as a rep range or a time. One of the two can be missing. It is a hint, not a rule.
_Avoid_: Goal, plan

### Data files

**Backup**:
A complete copy of the gym log that can be imported to restore it.
_Avoid_: Export, dump

**Automatic Backup**:
A **Backup** that the app saves by itself after each **Finish**, in the folder that the user has chosen for it.
_Avoid_: Auto-save, sync

**Previous Data**:
The gym log as it was before the last import, or before the last restore. The app keeps it so that the user can go back.
_Avoid_: Safety copy, old Backup

**Table Export**:
A flat table of **Performed Sets** for reading or sharing elsewhere. It cannot be imported.
_Avoid_: Backup

**Period**:
The dates that a **Table Export** is about, from a first to a last one, both included. Without one, it has everything.
_Avoid_: Range, time span
