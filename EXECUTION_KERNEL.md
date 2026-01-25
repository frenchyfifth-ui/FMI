# EXECUTION_KERNEL
## Runtime Rules for Preventing Cognitive Deadlock

### Scope
This kernel defines non-negotiable execution rules for high-capacity cognitive systems operating under sustained abstraction load. Its sole purpose is to preserve liveness (progress) and prevent livelock (thinking without shipping).

This document is operational. It is not descriptive, therapeutic, or aspirational.

---

## Invariants (Must Always Hold)

1. **Execution > Ideation**
   - No new idea may enter active memory unless an artifact exits the system first.

2. **Single-Mode Operation**
   - The system operates in exactly one mode at any time.

3. **Observable Completion**
   - Work is not complete unless it produces an external, observable artifact.

4. **Human Baseline**
   - Biological maintenance is mandatory and preempts all other work.

Violation of any invariant constitutes a runtime error.

---

## Operating Modes

The system supports four modes:

- **THINK** — analysis, modeling, exploration
- **BUILD** — implementation, writing, construction
- **MAINTAIN** — cleanup, review, sustainment
- **HUMAN** — sleep, food, movement, social contact

### Mode Rules
- Only one mode may be active.
- Cross-mode actions are forbidden.
- Mode switches must be explicit.

Examples:
- THINK cannot redesign BUILD artifacts mid-execution.
- BUILD cannot re-architect the system.
- MAINTAIN cannot introduce new scope.
- HUMAN cannot optimize or plan.

---

## Backpressure Mechanism

### One-In / One-Out Rule
- The idea queue is bounded.
- A new idea is accepted only after one artifact is completed and externalized.

Accepted artifacts include:
- A committed file
- A published document
- A delivered task visible to others

Ideas that cannot be queued externally are discarded.

---

## Definition of Done (Hard)

Every task must declare a DONE condition that is:
- **Observable** — visible outside the system
- **External** — exists beyond internal thought
- **Boring** — no longer emotionally or intellectually stimulating

If a task still feels exciting, DONE has not been met.

---

## Watchdog

A watchdog timer monitors execution.

if (no_artifact_emitted > 72 hours):
reduce_scope(50%)
simplify_output()

This action is automatic and non-negotiable.

---

## Garbage Collection

Unfinished tasks older than one planning cycle must be:
- Completed
- Reduced
- Archived
- Deleted

Tasks do not persist indefinitely in active memory.

---

## Human Baseline (Non-Optional)

The following processes preempt all modes:

- Sleep
- Eat
- Move
- Speak to another human

Skipping these invalidates execution results and increases error rates.

---

## Worldbuilding Constraint

Worlds, models, and simulations are:
- Test harnesses
- Documentation layers
- Emulators

They are not production.

Production is lived reality.
All abstractions must serve production or be terminated.

---

## Acceptance Criteria

The kernel is functioning if:
- At least one artifact ships per cycle
- The system can stop without guilt
- Thinking no longer blocks doing
- Work exists on disk, not only in memory

---

## Versioning

Behavioral changes require a version increment.
Unversioned edits are forbidden.

Current version: V1

Next (and final) action to close the loop
Within 24 hours:

git add EXECUTION_KERNEL.md
git commit -m "docs: add execution kernel to prevent cognitive deadlock"

Once committed, the bug is patched.
After that, we do not discuss it—we run it.

If you want, next we can:

Mirror this kernel into a .txt constraint variant, or

Add a one-line reference to it in the repo README (no duplication)

Say the word—or ship it and move on.