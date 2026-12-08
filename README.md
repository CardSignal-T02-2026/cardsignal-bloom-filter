# CardSignal Bloom Filter

CardSignal checks incoming transactions for blocked cards. This Scala module uses a Bloom filter to quickly rule out cards that are absent from the blocklist. When the filter finds a possible match, an exact lookup decides whether to raise an alert.

This repository includes the reusable card checker, three examples that verify its decisions, and a benchmark comparing the Bloom filter with a Scala `Set[String]`.

## How the card check works

The checker reads the synthetic card IDs in [blocked_cards_reference.json](data/blocked_cards_reference.json). It inserts the same IDs into a Spark Bloom filter and an exact Scala set.

Each transaction receives three fields. `bloom_match` records the filter’s first answer, `exact_check` records the verification decision, and `confirmed_alert` tells the streaming application whether to create an alert.

| Card ID | `bloom_match` | `exact_check` | `confirmed_alert` | What happened |
| --- | --- | --- | --- | --- |
| `0-0` | `true` | `BLOCKED` | `true` | The filter found a possible match, and the exact set confirmed the card was blocked. |
| `0-1` | `false` | `SKIPPED` | `false` | The filter ruled out the card, so the checker skipped the exact lookup. |
| `56-0` | `true` | `UNLISTED` | `false` | The filter found a possible match, but the exact set found no entry. |

The last row shows why the exact check matters. The runner searches for an actual false positive and checks that it produces no alert. `56-0` was the example found in the recorded run.

## Run the project

Use JDK 21 and sbt. The project uses Scala 2.13. The examples and benchmark run locally using the JSON reference file. You can run both without starting Kafka or MongoDB.

```sh
git clone https://github.com/CardSignal-T02-2026/cardsignal-bloom-filter.git
cd cardsignal-bloom-filter
```

Choose the command for the shell you are using.

| What to run | Terminal or PowerShell | IntelliJ sbt shell |
| --- | --- | --- |
| Verify the three card decisions | `sbt "runMain Main"` | `runMain Main` |
| Run the benchmark | `sbt "runMain BloomBenchmark"` | `runMain BloomBenchmark` |

The card check prints `PASS: all 3 blocked-card checks` when all decisions match their expected values. It saves one JSON object per transaction in [blocked_card_check_results.jsonl](data/blocked_card_check_results.jsonl).

## Benchmark and results

Both methods use the same blocklist and receive the same 1,001 lookups in the same order. Three lookups are known blocked cards. The other 998 are known unlisted cards. The Bloom filter was configured for 3 entries and a target false-positive rate of 1%. Its bit array occupied 64 bits.

The benchmark counts errors in one pass before exact verification. For timing, it warms up each method for 10 rounds, then measures 100 rounds and calculates the average lookup time per card. Construction is timed separately after reading the input file. Memory is estimated with Java Object Layout (JOL) using the same approach for both structures.

| Metric from the recorded run | Exact Scala set | Spark Bloom filter |
| --- | ---: | ---: |
| False positives | 0 | 10 |
| True negatives | 998 | 988 |
| False negatives | 0 | 0 |
| Observed false-positive rate | 0% | 1.002% |
| Estimated memory | 168 bytes | 72 bytes |
| Build time | 48,400 ns | 4,108,300 ns |
| Average lookup time per card | 108.23 ns | 220.39 ns |

The filter flagged 10 of the 998 unlisted cards. Its observed false-positive rate was `10 / (10 + 988) = 1.002%`. Exact verification rejected those matches. All three blocked cards passed the filter.

On this small blocklist, the exact set was faster to build and query. The Bloom filter used less memory on its own. The complete alert checker keeps both structures. Timing and memory estimates can vary between runs.

The full measurements are saved in [benchmark_results.csv](data/benchmark_results.csv).

## Integration with the streaming application

The [CardSignal streaming application](https://github.com/CardSignal-T02-2026/credit-card-fraud-detection) uses the checker after Spark validates each transaction and before it writes the results to MongoDB. The `transactions` collection stores the three decision fields. A confirmed blocked card also produces a document in `alerts`.

To make the checker and its packaged blocklist available on your machine, run this command from the Bloom repository root.

```sh
sbt publishLocal
```

The streaming project uses this dependency in `build.sbt`.

```scala
libraryDependencies += "cardsignal-bloom-filter" %% "cardsignal-bloom-filter" % "0.1.0-SNAPSHOT"
```

To verify that Spark can load the packaged blocklist and reproduce all three decisions, open the **streaming project’s** IntelliJ sbt shell and run `runMain BloomIntegrationTest`.

## Source files

| File | What it does |
| --- | --- |
| [BlockedCardChecker.scala](src/main/scala/BlockedCardChecker.scala) | Checks a card with the Bloom filter, verifies possible matches, and returns the decision. |
| [Main.scala](src/main/scala/Main.scala) | Runs the three example transactions, checks the expected outcomes, and exports the results as JSON Lines. |
| [BloomBenchmark.scala](src/main/scala/BloomBenchmark.scala) | Measures accuracy, lookup time, construction time, and memory, then saves the comparison as CSV. |
| [build.sbt](build.sbt) | Defines the dependencies and packages the reference blocklist with the checker. |

## Project contribution

**Sana Saleh** prepared the reference blocklist, implemented the card checker using Spark’s Bloom filter, and connected its decisions to the streaming application. She also wrote the three-case verification and the benchmark so the team can reproduce the alert decisions and measurements.
