# Diagnosis: first observations (before any code change)

These are my observations from running the starter code as received, before I changed
any code. The full diagnosis and the fixes come later.

## How I tested

- JDK 21, compiled with `javac -d target/classes src/main/java/BatchTally.java`
- `java -cp target/classes BatchTally run`: one normal settlement run (8 threads)
- `java -cp target/classes BatchTally stress`: 200 runs on 16 threads, run twice
- `java -cp target/classes BatchTally stress 200 1`: 200 runs on 1 thread, as a control
- Expected answer (`data/EXPECTED.txt`): grand total **31,961,066** pesewas, pool fares
  **2,916,834**, **662** pool settlement notes

## Results at a glance

| Command | Wrong runs | Runs with a crashed worker | Readers opened / closed |
|---|---|---|---|
| `stress` (200 × 16 threads), first run | 200 / 200 | 41 | 30000 / 0 |
| `stress` (200 × 16 threads), second run | 200 / 200 | 40 | 30000 / 0 |
| `stress 200 1` (1 thread) | **0 / 200** | **0** | 30000 / **0** |

A single normal `run` threw 9 `ConcurrentModificationException`s, then printed a
report anyway: total paid **30,589,126** instead of 31,961,066 (drivers underpaid by
1,371,940 pesewas = **GH₵13,719.40**), with 621 pool trips instead of 662. It still
exited normally.

## What I observed

| # | Symptom | Evidence | Type |
|---|---|---|---|
| 1 | Driver earnings totals are wrong (too low) | 200/200 runs wrong on 16 threads; the totals differ between runs on the same input (run 2: 31,742,140, then 31,768,506 on a rerun); 0/200 wrong on 1 thread | Only under load, intermittent |
| 2 | Pool fares collected are wrong | Some runs are correct (2,916,834), others low (2,911,204; 2,903,224). Correct on 1 thread | Only under load, intermittent |
| 3 | Pool settlement notes count is wrong | Wrong in every 16-thread run shown (391–620 instead of 662). Correct on 1 thread | Only under load, intermittent (but frequent) |
| 4 | Worker threads crash with `ConcurrentModificationException` in `addWarning` | About 20% of runs (41/200, 40/200). These runs are far off (e.g. 21,335,535). 0 crashes on 1 thread | Only under load, intermittent |
| 5 | Some runs lose most of the data | Run 9 of the second stress: grand total 5,839,786 (18% of correct), 2 pool notes | Only under load, intermittent, rare |
| 6 | Log readers are never closed | 30,000 opened, 0 closed, **with 1 thread as well** | Deterministic |
| 7 | A crash does not stop the report | `run` printed totals and exited normally after worker crashes | Deterministic (whenever a worker fails) |

Symptoms 1, 2 and 3 are independent: some runs have correct pool fares but a wrong grand
total, so each shared variable has its own problem.

## Suspected causes

- **#1 Driver totals: lost updates on a shared `HashMap`** (lines 19, 49, 51).
  `totals.put(key, totals.getOrDefault(key, 0L) + share)` is read, add, write. When two
  threads do it for the same driver at once, one update overwrites the other. `HashMap`
  is also not thread-safe internally: concurrent `put`s during a resize can lose whole
  entries, which would explain #5. `final` does not help: it fixes the reference, not
  the contents of the map.
- **#2 Pool fares: unsynchronised `long` counter** (lines 20, 52). `poolFares = poolFares + value`
  is the same read, add, write race. It is only touched on pool trips (~1 in 14), so it
  collides less often than the totals, which is why it is sometimes right.
- **#3 and #4 Pool notes: shared `ArrayList` with a check-then-add** (lines 21, 61–67).
  `addWarning` loops over the list while other threads call `add` on it. The fail-fast
  iterator throws `ConcurrentModificationException` (#4); concurrent `add`s can also
  overwrite each other, so notes go missing even without a crash (#3).
- **#4 Lost work after a crash.** The exception escapes `processFile`, so that worker
  abandons the rest of its file. `pool.execute()` is fire-and-forget, so the main thread
  is never told; `awaitTermination`'s result is also ignored. This explains #7.
- **#6 Resource leak** (lines 38–58). `openLog` returns a reader that is never closed,
  not on success and not on error (no try-with-resources). Every file leaks an OS file
  handle. Over a long-running process this runs out, which matches "after a while it
  starts failing to read new trip files". Not related to threads.
- **Unknown trip types are silently ignored** (seen in the code, not yet observed in a
  run). The `if STANDARD / else if POOL` chain has no `else`: a `DELIVERY` line (or a
  typo) earns the driver nothing and raises no error. This is how a new trip type can
  make totals silently wrong. Malformed lines (`NumberFormatException`,
  `ArrayIndexOutOfBoundsException`) would also kill the worker, and an `IOException` only
  prints a message and skips the file while the report carries on.

## Which is most dangerous for Odo, and why

The **lost updates on the driver totals (#1)**, because they are silent. The report looks
normal, the numbers are plausible, and nothing in the output says they are wrong, so
drivers get underpaid and only a manual spot-check by finance would notice. A crash that
stopped the job would at least be visible. Here even the crash (#4) is quiet: the job
still prints totals as if it finished.

Running on 1 thread hides #1–#5 but is not a fix: it gives up the speed the job needs on
busy days as the driver base grows, and it still leaks every file it opens (#6).

---

# Full diagnosis (written after investigating and fixing)

Everything above this line is the first-observation list, committed before any code change
and left as it was. This part explains each defect fully: the root cause, why it shows up
only sometimes, what it risks for Odo, and how it was fixed. Line numbers refer to the
starter `BatchTally.java` on the `main` branch. Before and after numbers are in
[evidence/README.md](evidence/README.md).

## Summary

| # | Defect | Kind | Business risk | Fixed by |
|---|---|---|---|---|
| D1 | Lost updates on the shared earnings map | Under load, intermittent | Drivers underpaid, silently | Thread confinement |
| D2 | Lost updates on the pool-fares counter | Under load, intermittent | Pool report wrong, silently | Thread confinement |
| D3 | Shared notes list: crash and lost notes | Under load, intermittent | Pool-trip count wrong; triggers D4 | Thread confinement, `Set` |
| D4 | A crashed worker is invisible | Deterministic once a worker fails | Wrong report looks complete | `invokeAll` + `Future.get()`, fail the settlement |
| D5 | Log readers never closed | Deterministic | Job stops reading files after a while | try-with-resources |
| D6 | Unknown trip types silently ignored | Deterministic, waiting for new data | Deliveries paid 0, unnoticed | `sealed` types, exhaustive `switch`, parser rejects |
| D7 | Bad lines and unreadable files swallowed | Deterministic | Trips missing from pay, unnoticed | Parser validation, fail the settlement with file and line |

## D1: Lost updates on the shared earnings map

**Where:** lines 19, 49, 51: `totals.put(key, totals.getOrDefault(key, 0L) + share)` on a
plain `HashMap` shared by every worker thread.

**Root cause:** the update is three steps (read the driver's total, add the share, write it
back) and nothing stops two threads interleaving them. If two workers both read 1,000 for
DRIVER_03, then one writes 4,410 and the other writes 1,500, the first trip's 3,410 is gone.
`HashMap` is also not safe for concurrent structural changes: two `put`s during a resize can
drop entries entirely, which explains the rare runs that lost most of the day (a grand total
of 5,839,786 instead of 31,961,066). The field is `final`, but that only fixes which map it
points to, not what happens inside the map.

**Why intermittent:** it only goes wrong when two threads touch the same driver within the
same few nanoseconds, which depends on how the operating system schedules threads. With 12
drivers shared across 9,000 trips, collisions are near-certain on 16 threads but never
happen on 1 thread. More files and more threads (a busy day) mean more collisions.

**Business risk:** drivers are underpaid, and nothing says so. The totals are plausible,
the job exits normally, and only finance's manual spot-checks could catch it.

**Fix:** thread confinement. Each worker settles its file into its own private tally
(`SettlementAccumulator`) and shares nothing while it works; the calling thread combines
the per-file results after every worker has finished. There is no shared mutable state left
to race on. See [DESIGN.md](DESIGN.md) for why this was chosen over locks or concurrent maps.

## D2: Lost updates on the pool-fares counter

**Where:** lines 20, 52: `poolFares = poolFares + value` on a plain `long` field.

**Root cause:** the same read, add, write race as D1. `long` writes are not even guaranteed
to be atomic in Java, and without synchronisation one thread's update may not be visible to
another at all.

**Why intermittent:** only pool trips (about 1 in 14) touch it, so collisions are rarer than
in D1. That is why some runs had correct pool fares but a wrong grand total: D1 and D2 are
separate defects.

**Business risk:** the pool report given to finance is wrong.

**Fix:** the same thread confinement as D1.

## D3: The shared notes list crashes and loses notes

**Where:** lines 21, 53, 61–67: `addWarning` loops over a shared `ArrayList` to check for a
duplicate, then calls `add`.

**Root cause:** while one thread iterates the list, another adds to it. `ArrayList`'s
fail-fast iterator detects the change and throws `ConcurrentModificationException`, which is
the crash. Concurrent `add` calls can also overwrite each other's slot, so notes vanish even
without a crash. The pool-trip count in the report is the size of this list, so it comes out
wrong. The check-then-add loop is also O(n²) over the day.

**Why intermittent:** it needs one thread iterating while another adds. That happened in
roughly 15–20% of 16-thread runs and never on 1 thread.

**Business risk:** the pool-trip count is wrong, and every crash triggers D4.

**Fix:** each worker collects notes in its own `HashSet` (which removes duplicates without a
loop), combined on one thread.

## D4: A crashed worker is invisible

**Where:** lines 72–74: `pool.execute(...)`, then `awaitTermination(1, MINUTES)` with its
result ignored.

**Root cause:** `execute` is fire-and-forget. When a task throws, the exception goes to the
worker thread's uncaught-exception handler, the rest of that file is never read, and the
main thread is never told. `tally` then sums whatever made it into the map and the report is
printed as normal. If the job ever took more than a minute, `awaitTermination` would return
`false`, which is ignored, and totals would be printed while workers were still adding to
them.

**Why it matters:** this turns every other failure into a *silent* one. In the first
observation run, 9 workers crashed and the job still printed a report that underpaid drivers
by GH₵13,719.40, then exited with success.

**Fix:** `invokeAll` waits for every file; `Future.get()` rethrows any worker's exception on
the calling thread. The settlement then fails as a whole: no report is printed, the error
names the file and line, and the process exits with code 1. No report is better than a
report that pays someone wrong.

## D5: Log readers are never closed

**Where:** line 40: `BufferedReader r = openLog(f);` with no `close()` on any path.

**Root cause:** every file opened holds an operating-system file handle until it is closed.
Nothing closes it, not when the file is read fully and not when an exception escapes. The
garbage collector may eventually release some, but at an unpredictable time.

**Why deterministic but slow to show:** 150 handles leak on every settlement, on any number
of threads (the 1-thread control leaked 30,000 of 30,000). Nothing fails until the process
reaches the operating system's limit on open files. Then opening a new log fails, which is
the founder's "after a while it starts failing to read new trip files".

**Business risk:** in a long-running process, settlement stops being able to read logs at
all, and before D4 was fixed that would have meant missing trips rather than an error.

**Fix:** try-with-resources, which closes the reader on every way out of the block,
including exceptions. After the fix, even runs where a worker crashed closed every reader
(evidence/after-fix1).

## D6: Unknown trip types are silently ignored

**Where:** lines 48–54: `if (STANDARD) ... else if (POOL) ...` with no `else`.

**Root cause:** any other type falls through both branches and is skipped. No error, no log,
no count of skipped lines. There are also two separate places that care about trip type (the
share and the pool report), with nothing tying them together, so a new type can be handled
in one and forgotten in the other.

**Why it matters now:** this is exactly how the founder's earlier "silently wrong for a week"
happened, and deliveries are about to launch. In [evidence/delivery-line](evidence/delivery-line/)
one `DELIVERY` line was added to the sample data: the original program still reported
"50 correct" in the stress harness, because even the checker could not see the missing trip.
The driver was paid 0 for it.

**Fix:** two layers.
- In code: `Trip` is a `sealed` interface and every place that treats trip types
  differently is a `switch` over it with no `default`. Adding `DeliveryTrip` makes the build
  fail at each of those places until it is handled. This was tested by adding a
  `DeliveryTrip` to a copy of the code: the compiler flagged `EarningsPolicy`, then
  `SettlementAccumulator`.
- In data: the parser rejects an unknown type, so a `DELIVERY` line arriving before the code
  supports it fails the settlement with `trips_042_h17.log line 61: unknown trip type
  'DELIVERY'` instead of being dropped.

## D7: Bad lines and unreadable files are swallowed

**Where:** lines 43–47 and 56–57.

**Root cause:** a line with too few fields or a non-numeric fare throws
`ArrayIndexOutOfBoundsException` or `NumberFormatException`, which is not caught, so the
worker dies (and D4 hides it). An `IOException` is caught, printed as one line among the
output, and the file is skipped while the report carries on.

**Business risk:** trips missing from the pay run with nothing in the report to say so.

**Fix:** `TripParser` validates every field and throws `InvalidTripRecordException` with a
reason; the engine adds the file name and line number and fails the settlement. Trip records
validate themselves on creation, so a negative fare or blank driver id cannot exist.
Blank lines are skipped, since they hold no trip.

## Which is most dangerous for Odo, and why

**Silently wrong driver totals: D1, made worse by D4.** For a business whose drivers can
leave for a competitor after one wrong payment, a failure that announces itself is a bad day;
a failure that hides is lost trust. D1 produced a wrong total on every busy run, with
numbers that looked plausible, and D4 meant that even the crashes it caused produced a
normal-looking report and a success exit code. Nothing in the system could tell finance that
the numbers were wrong; only a manual spot-check could, and that does not scale.

D6 is the same kind of danger waiting to happen: silent and wrong, and it would have started
the day deliveries launched.

The leak (D5) is serious but loud: when it bites, files fail to open. The crashes (D3), once
D4 is fixed, are loud too. Loud failures cost time; silent ones cost drivers.
