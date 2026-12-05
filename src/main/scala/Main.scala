import com.google.common.hash.{BloomFilter, Funnels}
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Paths}

object Main {
  def main(args: Array[String]): Unit = {
    val referenceFile = Paths.get("data", "blocked_cards_reference.json")
    val reference = ujson.read(Files.readString(referenceFile))
    val blockedCards = reference("blocked_card_ids").arr.map(_.str).toSet

    val bloom = BloomFilter.create[CharSequence](
      Funnels.stringFunnel(StandardCharsets.UTF_8),
      blockedCards.size,
      0.01
    )
    blockedCards.foreach(cardId => bloom.put(cardId))

    def check(transactionId: String, cardId: String): ujson.Obj = {
      val bloomMatch = bloom.mightContain(cardId)
      val confirmedAlert = bloomMatch && blockedCards.contains(cardId)

      val exactCheck =
        if (!bloomMatch) "SKIPPED"
        else if (confirmedAlert) "BLOCKED"
        else "UNLISTED"

      ujson.Obj(
        "transaction_id" -> transactionId,
        "card_id" -> cardId,
        "bloom_match" -> bloomMatch,
        "exact_check" -> exactCheck,
        "confirmed_alert" -> confirmedAlert
      )
    }

    // Find a real false positive so we can test that it produces no alert.
    val falsePositiveCard = (3 to 100000).iterator
      .map(userId => s"$userId-0")
      .find(id => !blockedCards.contains(id) && bloom.mightContain(id))
      .getOrElse(sys.error("No false positive found in the test range"))

    val results = Seq(
      check("t09-blocked", "0-0"),
      check("t09-unlisted", "0-1"),
      check("t09-false-positive", falsePositiveCard)
    )

    val output = results.map(row => ujson.write(row)).mkString("\n")
    Files.writeString(Paths.get("data", "t09-results.jsonl"), output + "\n")
    println(output)
  }
}