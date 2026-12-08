import cardsignal.bloom.{BlockedCardChecker, CardCheck}
import java.nio.file.{Files, Paths}

object Main {
  def main(args: Array[String]): Unit = {
    val referencePath = Paths.get("data", "blocked_cards_reference.json")
    val reference = ujson.read(Files.readString(referencePath))
    val blockedCards = reference("blocked_card_ids").arr.map(_.str).toSet
    val checker = new BlockedCardChecker(blockedCards)

    // Find an unlisted card that produces a Bloom match.
    val falsePositiveCard = (3 to 100000).iterator
      .map(id => s"$id-0")
      .find(id => !blockedCards.contains(id) && checker.check(id).bloomMatch)
      .getOrElse(sys.error("No false positive found in the test range"))

    val cases = Seq(
      ("blocked-card-confirmed", "0-0", CardCheck(true, "BLOCKED", true)),
      ("unlisted-card-no-match", "0-1", CardCheck(false, "SKIPPED", false)),
      ("bloom-false-positive-no-alert", falsePositiveCard, CardCheck(true, "UNLISTED", false))
    )

    val rows = cases.map { case (transactionId, cardId, expected) =>
      val actual = checker.check(cardId)
      require(actual == expected, s"$transactionId expected $expected but got $actual")

      ujson.write(ujson.Obj(
        "transaction_id" -> transactionId,
        "card_id" -> cardId,
        "bloom_match" -> actual.bloomMatch,
        "exact_check" -> actual.exactCheck,
        "confirmed_alert" -> actual.confirmedAlert
      ))
    }

    val outputPath = Paths.get("data", "blocked_card_check_results.jsonl")
    Files.writeString(outputPath, rows.mkString("", "\n", "\n"))
    rows.foreach(println)
    println("PASS: all 3 blocked-card checks")
  }
}