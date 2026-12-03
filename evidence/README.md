# Stress-harness evidence

**Which folder is authoritative:** [after/](after/) holds the final results. [before/](before/) is the
starter code. [after-fix1/](after-fix1/) and [after-fix2/](after-fix2/) are historical stages kept to show
what each fix did on its own; each has a one-line README saying so.

Every file in this folder is unedited output from the provided stress harness (`stress [runs] [threads]`),
which settles the sample data repeatedly and compares each result with the independently generated answer
in `data/EXPECTED.txt`: total paid to drivers **31,961,066** pesewas, pool fares **2,916,834**, **662** pool
settlement notes.

## Before and after

| Load | Before (starter code) | After (final code) |
|---|---|---|
| 200 runs × 16 threads | **200 wrong**, 43 with a crashed worker ([a](before/stress-200x16-a.txt)); **200 wrong**, 28 crashed ([b](before/stress-200x16-b.txt)) | **0 wrong, 0 crashed**, three separate runs ([a](after/stress-200x16-a.txt), [b](after/stress-200x16-b.txt), [c](after/stress-200x16-c.txt)) |
| 500 runs × 32 threads | **500 wrong**, 70 crashed ([file](before/stress-500x32.txt)) | **0 wrong, 0 crashed** ([file](after/stress-500x32.txt)) |
| 1000 runs × 64 threads | **1000 wrong**, 101 crashed ([file](before/stress-1000x64.txt)) | **0 wrong, 0 crashed** ([file](after/stress-1000x64.txt)) |
| 200 runs × 1 thread (control) | 0 wrong, 0 crashed ([file](before/stress-200x1.txt)) | 0 wrong, 0 crashed ([file](after/stress-200x1.txt)) |
| Log readers opened / closed | **150,000 / 0** at 1000 × 64: every file handle leaked, on every thread count | **150,000 / 150,000** at 1000 × 64: every reader closed |

In total the final code settled the day **2,300 times** on 1 to 64 threads with no wrong result, no crash
and no leaked reader. The 1-thread control is correct in both versions, which is what showed that the
wrong totals and crashes are concurrency defects; the leak appears even on 1 thread, which showed it is not.

The exact numbers in the "before" column change from run to run (compare the two 200 × 16 runs). That
variation is itself evidence: the failures depend on how the threads happen to be scheduled.

## How each fix moved the numbers

| Stage | 200 × 16 threads | Readers opened / closed |
|---|---|---|
| Starter code ([before/](before/)) | 200 wrong, 28–43 crashed | 30,000 / 0 |
| After fix 1, try-with-resources ([after-fix1/](after-fix1/)) | 200 wrong, 33 crashed | 30,000 / **30,000** |
| After fix 2, thread confinement ([after-fix2/](after-fix2/)) | **0 wrong, 0 crashed** | 30,000 / 30,000 |
| Final restructured code ([after/](after/)) | 0 wrong, 0 crashed | 30,000 / 30,000 |

After fix 1, the runs where a worker crashed still closed every reader: try-with-resources closes on the
exception path too.

## The report is unchanged

[after/run.txt](after/run.txt) is the final `run` output. It is identical to the approved report in
`src/test/resources/golden/run-output.txt`, which was checked line by line against an independent
recomputation of the sample data. `SettlementReportGoldenTest` fails the build if it ever differs.

## An unknown trip type

| | Result |
|---|---|
| [Before](delivery-line/before.txt) | A `DELIVERY` line is skipped without a word. The harness still reports "50 correct", because nothing anywhere notices the missing trip. The driver is paid 0 for it. |
| [After](delivery-line/after.txt) | `Settlement failed, no totals were produced: data\trips_042_h17.log line 61: unknown trip type 'DELIVERY'`, exit code 1. |

## A trip logged twice (the improvement)

| | Result |
|---|---|
| [Before](duplicate-trip/before.txt) | Trip `T042-17` copied into a second log is paid twice. DRIVER_02 gets 3,570 pesewas too much, exit code 0, and the report looks normal. |
| [After](duplicate-trip/after.txt) | `trip T042-17 appears more than once, at data\trips_042_h17.log line 17 and at data\trips_099_h14.log line 61; it would be paid twice`, no report, exit code 1. |

On the real sample data the guard changes nothing: [200 × 16](duplicate-trip/stress-200x16.txt) is still
0 wrong, and the report is identical to the golden file. The full suite now has 62 tests, 0 failures.

## Automated tests

[after/mvn-test.txt](after/mvn-test.txt): 31 tests, 0 failures. When the first regression tests were added
(`build/junit` branch), the same tests were also run against the starter code: 5 of 6 failed (every
multi-threaded run, the reader-leak check and the golden report), and only the 1-thread run passed.
That is the check that the tests really detect the defects.
