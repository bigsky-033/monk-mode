# Sets keep the unit they were recorded in

Each weight in a Set is stored exactly as entered, together with its own unit (kg or lb). In a Superset, every Part has its own. Weights are not converted to kg when saved. The same Exercise can use an lb machine in one gym and a kg machine in another, and the log must show the number that was on the machine.

## Considered options

- **Store everything in kg and convert for display.** Sorting would be simpler, but rounding would turn a recorded 100 lb into 99.9 or 100.1 lb.

## Consequences

- Code that compares or sorts weights must convert them first.
- Each Part of an Exercise has a Default Unit, which only decides how new Sets start and which earlier Sets are used to fill them in.
