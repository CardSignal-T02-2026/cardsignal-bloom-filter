import java.nio.file.{Files, Paths}
import org.apache.spark.util.sketch.BloomFilter
import org.openjdk.jol.info.GraphLayout

object BloomBenchmark {
  def main(args: Array[String]): Unit = {
    val path = Paths.get("data", "blocked_cards_reference.json")
    val reference = ujson.read(Files.readString(path))
    val cardIds = reference("blocked_card_ids").arr.map(_.str).toVector

    // Measure construction separately, after reading the input.
    val setStart = System.nanoTime()
    val blockedCards = cardIds.toSet
    val setBuildNs = System.nanoTime() - setStart

    val capacity = math.max(1L, blockedCards.size.toLong)
    val targetRate = 0.01
    val bloomStart = System.nanoTime()
    val bloom = BloomFilter.create(capacity, targetRate)
    cardIds.foreach(card => bloom.putString(card))
    val bloomBuildNs = System.nanoTime() - bloomStart

    // Both methods receive the same cards in the same order.
    val positiveCards = blockedCards.toVector.sorted
    val negativeCards = (1 to 1000)
      .map(i => s"$i-0")
      .filterNot(card => blockedCards.contains(card))
    require(negativeCards.nonEmpty, "At least one known-negative lookup is needed.")
    val lookups = positiveCards ++ negativeCards

    // Measure raw Bloom answers before exact verification.
    val falsePositives = negativeCards.count(bloom.mightContainString)
    val trueNegatives = negativeCards.size - falsePositives
    val falseNegatives = positiveCards.count(card => !bloom.mightContainString(card))
    val observedRate = falsePositives.toDouble / (falsePositives + trueNegatives)

    val repetitions = 100
    def averageLookupNs(contains: String => Boolean, expectedMatches: Int): Double = {
      for (_ <- 1 to 10) {
        lookups.count(contains)
      }

      var totalMatches = 0L
      val start = System.nanoTime()
      for (_ <- 1 to repetitions) {
        totalMatches += lookups.count(contains)
      }
      val elapsedNs = System.nanoTime() - start
      require(totalMatches == expectedMatches.toLong * repetitions)
      elapsedNs.toDouble / (lookups.size.toLong * repetitions)
    }

    val setLookupNs = averageLookupNs(blockedCards.contains, positiveCards.size)
    val bloomMatches = positiveCards.size - falseNegatives + falsePositives
    val bloomLookupNs = averageLookupNs(bloom.mightContainString, bloomMatches)

    // Measure each structure and all JVM objects reachable from it.
    val setBytes = GraphLayout.parseInstance(blockedCards).totalSize()
    val bloomBytes = GraphLayout.parseInstance(bloom).totalSize()

    // Error counts describe one pass. Only lookup timing uses repeated rounds.
    val header = Seq("method", "blocklist_size", "positive_lookups", "negative_lookups",
      "lookup_rounds", "expected_capacity", "target_fpr", "bit_size", "false_positives",
      "true_negatives", "false_negatives", "observed_fpr", "jol_graph_bytes",
      "build_ns", "avg_lookup_ns").mkString(",")
    val common = Seq(blockedCards.size, positiveCards.size, negativeCards.size, repetitions)

    val setRow = Seq("Exact Set") ++ common ++ Seq("", "", "", 0, negativeCards.size,
      0, 0.0, setBytes, setBuildNs, setLookupNs.toString)
    val bloomRow = Seq("Bloom Filter") ++ common ++ Seq(capacity.toString, targetRate.toString,
      bloom.bitSize().toString, falsePositives, trueNegatives, falseNegatives,
      observedRate.toString, bloomBytes, bloomBuildNs, bloomLookupNs.toString)

    val csv = Seq(header, setRow.mkString(","), bloomRow.mkString(",")).mkString("", "\n", "\n")
    val output = Paths.get("data", "benchmark_results.csv")
    Files.writeString(output, csv)

    println(s"False positives: $falsePositives, true negatives: $trueNegatives, false negatives: $falseNegatives")
    println(f"Observed false-positive rate: ${observedRate * 100}%.3f%%")
    println(f"Exact Set: $setBytes%d bytes, $setBuildNs%d ns to build, $setLookupNs%.2f ns/card")
    println(f"Bloom Filter: $bloomBytes%d bytes, $bloomBuildNs%d ns to build, $bloomLookupNs%.2f ns/card")
    println(s"Saved: ${output.toAbsolutePath}")
  }
}