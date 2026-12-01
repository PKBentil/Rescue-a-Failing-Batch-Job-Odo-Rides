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
