# Design decisions

This explains the key choices in the corrected settlement job: what was chosen, what it was
chosen over, and why. The defects themselves are explained in [DIAGNOSIS.md](DIAGNOSIS.md);
the stress-harness evidence is in [evidence/](evidence/README.md).

The guiding rule throughout: **for a payroll job, a wrong number must never be silent.** Every
decision below either removes a way to get a wrong number, or makes one fail loudly instead.

## 1. How the work was done

Each change went on its own branch and was merged into `develop` through a pull request:

| Branch | Purpose |
|---|---|
| `docs/diagnosis` | First observations and before-evidence, committed before any code change |
| `fix/reader-leak` | D5 only: try-with-resources |
| `fix/thread-safety` | D1–D4: thread confinement and `Future`, a small diff on the original single file |
| `build/junit` | Tests that lock in today's correct output, added *before* restructuring |
| `refactor/structure` | Packages, sealed trip types, fail-loud parsing (D6, D7) |
| `docs/design` | This document, the full diagnosis and the final evidence |
| `feature/duplicate-trip-guard` | The improvement beyond the brief (section 9) |

Fixing and restructuring were kept apart on purpose. The concurrency fix is a small diff that
can be reviewed on its own, its before/after evidence comes from the unmodified harness, and
the restructure then had a safety net: the golden-report test and the stress harness had to
stay green throughout.

## 2. Concurrency: thread confinement instead of shared state

**Decision:** each worker settles one log into its own `SettlementAccumulator`, which nothing
else can see. When `invokeAll` has waited for every worker, the calling thread adds the
per-log `Settlement`s together. No mutable state is shared between threads at any point.

**Alternatives considered:**

| Option | Why not |
|---|---|
| `synchronized` around every update | Correct, but every worker queues for the same lock on every trip, which throws away most of the parallelism. It also relies on every future change remembering the lock; one forgotten `synchronized` brings back a silent bug. |
| `ConcurrentHashMap.merge`, `LongAdder`, a concurrent `Set` | Correct and fast, and the right tool if threads genuinely had to share a running total. But with only 12 drivers, all threads would still contend on the same 12 keys, and it changes the field types the provided harness reads. It also does nothing for D4. |
| Run on one thread | Hides D1–D3 without fixing them, and gives up the speed needed as the driver base grows. Still leaks files (D5). |

Confinement removes the problem instead of managing it: there is nothing left to race on, so
there is nothing for a future change to get wrong. Combining 150 small results on one thread
costs microseconds.

`SettlementAccumulator` is therefore deliberately **not** thread-safe and package-private: only
`SettlementEngine` can create one, and the engine never hands one to two threads.

**The one place that does share state** is `CountingTripLogSource`, which counts readers opened
and closed across all workers for the stress harness. There, sharing is the point, so it uses
`AtomicInteger`. Confinement where possible, atomics where sharing is unavoidable.

## 3. Failures: fail the whole settlement, loudly

**Decision:** `execute` became `invokeAll`, and each result is collected with `Future.get()`,
which rethrows a worker's exception on the calling thread. Any failure (an unreadable log, a
damaged line, an unknown trip type) becomes a `SettlementFailedException` whose message names
the file and line. The command line then prints that message to standard error, prints **no
report**, and exits with code 1.

**Alternative considered:** skip the bad file or line, report the rest and print a warning.
Rejected because the report is what finance pays from. A warning can scroll past; a report
missing 60 trips looks exactly like a correct one. Refusing to report is the only behaviour
that cannot underpay a driver. The exit code lets whatever schedules the job raise an alert.

Other details in the same spirit:
- `Future.get()` also guarantees the calling thread sees everything a worker wrote
  (a *happens-before* relationship), so no extra synchronisation is needed when combining.
- If the settlement is interrupted, the interrupt flag is restored before failing, so the
  caller can see it too.
- `ExecutorService` is closed with try-with-resources (Java 19+), so worker threads are never
  leaked either, even when a worker fails.
- Money arithmetic uses `Math.multiplyExact` and `Math.addExact`. Overflow is impossible with
  real fares, but if it ever happened it would throw instead of wrapping round to a wrong
  amount.
- Blank lines are skipped: they contain no trip, and failing a payroll run over a trailing
  empty line would be all cost and no benefit.

## 4. Trip types: sealed, so a new one cannot be missed

This is the answer to the founder's concern that deliveries could make the totals silently
wrong, as the last new trip type did.

**Decision:** `Trip` is a `sealed` interface that permits exactly `StandardTrip` and
`PoolTrip`, both immutable records. Every place that treats trip types differently is a
`switch` over `Trip` with **no `default` branch**:

| Place | What it decides for each trip type |
|---|---|
| `EarningsPolicy.driverSharePesewas` | The driver's share |
| `SettlementAccumulator.asPoolTrip` | Whether the trip counts towards the pool figures in the report |

Because the compiler knows every permitted type, a `switch` without `default` must cover all
of them. **Adding `DeliveryTrip` to `permits` makes the build fail at every one of these
places until someone decides how deliveries are handled.** This was tested on a copy of the
code: after adding a `DeliveryTrip`, the compiler reported

```
EarningsPolicy.java: error: the switch expression does not cover all possible input values
```

and, once a delivery pay rule was added, the second place:

```
SettlementAccumulator.java: error: the switch expression does not cover all possible input values
```

A `default -> 0` branch would have compiled and paid deliveries nothing, which is precisely the
bug being designed out, so there is none.

**The second layer, for data:** `TripParser` turns the text type code into a record. That
`switch` is over a `String` from a file, which can contain anything, so it does have a `default`,
and the default *rejects* the line. A `DELIVERY` line that arrives before the code supports
deliveries fails the settlement with its file and line number instead of being skipped
([evidence/delivery-line](evidence/delivery-line/)).

**Adding deliveries, step by step:**
1. Create `record DeliveryTrip(...) implements Trip` in `domain/` and add it to `permits`.
2. Build. Fix each compile error: give deliveries a pay rule in `EarningsPolicy`, and decide in
   `SettlementAccumulator` what they add to the reports.
3. Add `DeliveryTrip.LOG_CODE` to `TripParser`.
4. Add tests for the pay rule and parsing. The golden test keeps the existing report unchanged.

Nothing else in the settlement code mentions trip types, so there is nowhere else to forget.
(`SampleDataGenerator` writes the sample logs; it only needs changing if the sample data should
include deliveries.)

**Alternatives considered:** a `TripType` enum with an `if` chain (the original problem: nothing
forces every chain to be updated), or a polymorphic `driverShare()` method on each trip record
(puts pay rules inside the data, scattering Odo's commercial rules across the domain classes; it
also does not help the reporting decision). Sealed types keep the rules in one place per concern
and still get compiler checking.

## 5. Structure: small parts with one job each

```
domain/     Trip, StandardTrip, PoolTrip, Settlement      the business data, all immutable
exception/  InvalidTripRecordException, SettlementFailedException, DuplicateTripException
parser/     TripParser                                    text to Trip, or a reason why not
policy/     EarningsPolicy                                Odo's pay rules, and nothing else
service/    SettlementEngine, SettlementAccumulator,      parallel settlement, no trip paid twice
            TripRegister
source/     TripLogSource and implementations             where the logs come from
report/     SettlementReport                              the exact report finance uses
cli/        BatchTally, StressHarness, SampleDataGenerator
```

Each business change has one place to go: a new commission rate is a change to `EarningsPolicy`;
a new log format, `TripParser`; a new report layout, `SettlementReport`.

**Depending on interfaces where it buys something.** `SettlementEngine` depends on the
`TripLogSource` interface, not on folders. In production it is given a `DirectoryTripLogSource`;
tests give it an in-memory source with exact data or a deliberately broken log; the stress harness
wraps the real source in `CountingTripLogSource`. Before this, the data folder was a hard-coded
static, and tests such as "an unreadable log fails the settlement" could not be written at all.

`EarningsPolicy` and `TripParser` are plain final classes, not interfaces: there is one set of pay
rules and one log format, and an interface with a single implementation would only add
indirection. They are still passed into the engine's constructor, so swapping them later would not
touch the engine.

**Wiring in one place.** `BatchTally.newEngine` is the only place that chooses the concrete
classes (the *composition root*). Everything else receives what it needs through its constructor.

**Instrumentation kept out of production code.** The original counted readers with static fields
inside the file-opening code. `CountingTripLogSource` is a decorator: it wraps any source and adds
counting without the real source knowing.

**Numbers in the service, words in the report.** A `Settlement` holds the pool trips themselves, and
the pool fares and pool-trip count are worked out from them. The service never builds display text;
only `SettlementReport` turns numbers into words. In `SettlementAccumulator`, `asPoolTrip` answers
"is this a pool trip?" with a value for every trip type, so a standard trip's answer is visible in
the code rather than an empty branch, and a new trip type still fails to compile there.

**Configuration.** The data folder and the `run` thread count default to what the original used
(`data`, 8 threads) and can be changed with `-Dodo.data=<folder>` and `-Dodo.threads=<n>`, so the job
is not tied to the folder it is started from. An unknown command or a bad number prints a usage
message and exits with code 2, so a typo such as `stres` cannot quietly run a settlement instead.

**Immutability.** Trips and settlements are records. Their compact constructors validate input
(no blank ids, no negative fares) and make defensive copies of collections, so an invalid trip
cannot exist and a finished settlement cannot be changed after it is handed between threads.

**Money.** Always `long` pesewas, never floating point, and the unit is in every name
(`farePesewas`, `totalPaidToDriversPesewas`). The share is calculated per trip and rounded down
by integer division, exactly as the original did. That rounding is part of what drivers are paid,
so it was preserved rather than "improved", and `EarningsPolicyTest` pins it (6741 pays 4718,
not 4719).

## 6. Keeping the report exactly the same

The brief requires the report to stay as it was. Three things guarantee that:

- **A golden test.** `SettlementReportGoldenTest` compares the report with an approved copy,
  character for character. The approved copy was checked line by line against an independent
  recomputation of the sample data (an `awk` script over the raw logs), so it records correct
  output, not just the program's opinion of it.
- **The stress harness unchanged in substance.** It was moved to `cli/StressHarness` with the
  same checks and output format. The one difference is how a crash is detected: workers no longer
  die silently, so a failed settlement (an exception from the engine) is counted as a crashed run.
- **An independent oracle.** `SampleDataGenerator` computes the expected answer with its own
  arithmetic rather than calling `EarningsPolicy`. If it used the code under test, a bug in the
  pay rules would also be in the expected answer and every check would still pass.

## 7. Tests

| Test | Guards |
|---|---|
| `SettlementReportGoldenTest` | The report, exactly |
| `ConcurrencyRegressionTest` | 25 settlements each on 1, 4, 16 and 32 threads must all match `EXPECTED.txt` and close every reader (D1–D5) |
| `SettlementEngineTest` | Hand-checked totals; unknown type, damaged line and unreadable log each fail the whole settlement with file and line; readers closed even on failure (D4, D6, D7) |
| `EarningsPolicyTest` | 80% and 70%, rounded down per trip; overflow throws |
| `TripParserTest` | Valid lines parse; seven kinds of damaged line are rejected with a specific reason |
| `DuplicateTripGuardTest` | A trip logged twice, in one log or two, fails the settlement and names both places, the same way on 16 threads every time |

Race conditions are intermittent, so the concurrency test repeats each thread count rather than
running once. The first version of these tests was also run against the starter code, where 5 of 6
failed: a test is only trusted once it has been seen to fail on the bug it guards against.

Plain JUnit 5 assertions are used rather than an assertion library, to keep the build free of
dependencies that add nothing essential.

## 8. Conventions

- Layered packages under `com.amalitech.odorides`; tests mirror the main packages.
- Imports grouped as project, libraries, `java.*`, then `static`, each sorted.
- Names carry units and intent (`farePesewas`, `STANDARD_DRIVER_PERCENT`); no magic numbers.
- Test names state the behaviour they protect, for example
  `anUnknownTripTypeFailsTheWholeSettlementAndSaysWhere`.
- `.editorconfig` fixes indentation, encoding and final newlines for every editor, so diffs show
  only real changes.
- Business-only output (`SettlementReport`) and diagnostics (`System.err` on failure) are kept
  separate, and no class below `cli/` prints anything.

## 9. Improvement beyond the brief: no trip is paid twice

**The risk.** Every fix so far makes sure each trip in the logs is counted exactly once. None of them
asks whether the logs themselves contain the same trip twice. That happens in practice: a phone app
retries an upload, an hour's log is re-sent, or someone re-runs an export into the folder. The
original program, and the corrected code before this change, paid such a trip twice without a word:
[evidence/duplicate-trip/before.txt](evidence/duplicate-trip/before.txt) shows one repeated trip
quietly adding 3,570 pesewas to DRIVER_02's pay, in a report that looks exactly like a correct one.
The original even hid the second copy of a pool trip from its own notes (they were de-duplicated by
text) while still adding its fare and its pay.

Overpaying is the mirror image of the underpayment the founder asked about: money Odo cannot easily
get back, and a total that no longer matches the number of trips taken. It was chosen as the
improvement because it closes the last way, found in this work, for a wrong total to look right.

**Decision.** A trip ID identifies one trip. The engine records where each ID was first seen (log and
line) and fails the whole settlement if it appears again, with a message naming both places:

```
trip T042-17 appears more than once, at data\trips_042_h17.log line 17 and at data\trips_099_h14.log line 61; it would be paid twice
```

([evidence/duplicate-trip/after.txt](evidence/duplicate-trip/after.txt)). It is the same
fail-loudly rule as section 3: refusing to pay is safer than paying twice, and the message tells the
operator exactly which log to remove.

**How it fits the concurrency design.** It keeps thread confinement intact:
- Each worker has its own `TripRegister` for its log and catches a repeat inside that log at once.
- The worker returns it with its settlement (`LogSettlement`). The calling thread then merges the
  registers one log at a time, in the logs' sorted order, and catches a repeat across logs.
- Nothing is shared between workers, so no locks are needed. Because the merge order is fixed, the
  message is the same whatever order the workers finish in. `DuplicateTripGuardTest` checks this
  20 times on 16 threads.

`DuplicateTripException` extends `SettlementFailedException`, so the command line needs no change;
callers that want to treat duplicates differently (for example, to quarantine the re-sent log) can
catch it and read `tripId()`.

**What it costs.** One map entry per trip (9,000 for the sample day), checked in constant time.
The stress harness speed is unchanged.

**What it does not change.** The sample data has no repeated trip IDs (checked: 9,000 IDs,
9,000 distinct), so the report is still identical to the golden file. The stress harness still shows
0 wrong ([evidence/duplicate-trip/stress-200x16.txt](evidence/duplicate-trip/stress-200x16.txt)).

**Alternative considered:** silently skip the second copy. Rejected because the two copies might
not be identical. If the fare or driver differs, the program cannot know which one is right, and
choosing one would be guessing with someone's pay. A person has to look.
