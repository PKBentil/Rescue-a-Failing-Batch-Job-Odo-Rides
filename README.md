# Odo Rides: Daily Driver Settlement

The end-of-day job that reads the day's trip logs and works out what each driver earned, so
finance can pay them. A driver keeps 80% of a standard ride's fare and 70% of a pool ride's
fare, worked out per trip in pesewas and rounded down.

The starter version was wrong under load, crashed now and then, and leaked a file handle for
every log it read. This version fixes those defects and reports exactly what the original
reported.

- [DIAGNOSIS.md](DIAGNOSIS.md): what was wrong, why it was intermittent, and the risk to Odo
- [DESIGN.md](DESIGN.md): the design decisions and how to add a new trip type safely
- [evidence/](evidence/README.md): stress-harness results before and after the fixes

## Building and running

You need JDK 21 and Maven 3.9+. Sample data is already in `data/`.

```bash
# compile, run all tests, and build target/odo-rides.jar
mvn clean package

# settle the day's logs and print the earnings report
java -jar target/odo-rides.jar run

# stress harness: settle many times and compare each result with data/EXPECTED.txt
# (default 200 runs on 16 threads)
java -jar target/odo-rides.jar stress
java -jar target/odo-rides.jar stress 500 32     # runs, then threads

# regenerate the sample data (optional; rewrites data/ and the expected answer)
java -jar target/odo-rides.jar generate

# settle logs from another folder, or on a different number of threads (defaults: data, 8)
java -Dodo.data=/path/to/logs -Dodo.threads=4 -jar target/odo-rides.jar run
```

If any log cannot be read or contains a line that is not a valid trip, `run` prints which
file and line, produces **no** totals, and exits with code 1. The same happens if one trip ID
appears twice (for example, a log that was re-sent): the message names both places. A partial or
double-counted report would mean a driver is paid the wrong amount. An unknown command or an invalid
number prints the usage and exits with code 2.

## Tests

```bash
mvn test
```

| Test | What it guarantees |
|---|---|
| `SettlementReportGoldenTest` | The report matches the approved output character for character |
| `ConcurrencyRegressionTest` | 25 runs each on 1, 4, 16 and 32 threads all match `EXPECTED.txt`, and every log reader is closed |
| `SettlementEngineTest` | Hand-checked totals; a bad line or unreadable log fails the whole settlement and says where; readers are closed even on failure |
| `EarningsPolicyTest` | 80% / 70% with per-trip rounding down; overflow fails instead of wrapping |
| `TripParserTest` | Valid lines parse; unknown trip types and damaged lines are rejected with a reason |
| `BatchTallyArgumentsTest` | Invalid run or thread counts give a clear usage error, not a stack trace |
| `DuplicateTripGuardTest` | A trip logged twice fails the settlement and names both places, so it is never paid twice |

## Code layout

```
src/main/java/com/amalitech/odorides/
├── domain/      the business data: Trip (sealed), StandardTrip, PoolTrip, Settlement
├── exception/   InvalidTripRecordException, SettlementFailedException, DuplicateTripException
├── parser/      TripParser: one log line into a Trip
├── policy/      EarningsPolicy: the driver's share of each kind of trip
├── service/     SettlementEngine: settles the logs in parallel and refuses repeated trips
├── source/      TripLogSource and its directory, counting and (in tests) in-memory versions
├── report/      SettlementReport: the report finance pays from
└── cli/         BatchTally (entry point), StressHarness, SampleDataGenerator
```

### Adding a new trip type (for example deliveries)

1. Create a record implementing `Trip` in `domain/` and add it to `Trip`'s `permits` list.
2. Build. The compiler now reports every place that must decide how the new type is handled
   (its pay rule in `EarningsPolicy`, what it adds to the reports in `SettlementAccumulator`).
   Fix each one; none can be missed.
3. Add its log code to `TripParser`. Until you do, any log containing the new type fails
   settlement loudly with the file and line, rather than leaving the trip out.
4. Add tests for its pay rule and parsing.
