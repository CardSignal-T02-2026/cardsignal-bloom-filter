import cardsignal.bloom.{BlockedCardChecker, CardCheck}
import java.nio.file.{Files, Paths}

object Main {
  def main(args: Array[String]): Unit = {
    val reference = ujson.read(
      Files.readString(Paths.get("data", "blocked_cards_reference.json"))
    )
    val blockedCards = reference("blocked_card_ids").arr.map(_.str).toSet
    val checker = new BlockedCardChecker(blockedCards)

    val falsePositiveCard = (3 to 100000).iterator
      .map(id => s"$id-0")
      .find(id => !blockedCards.contains(id) && checker.check(id).bloomMatch)
      .getOrElse(sys.error("No false positive found in the test range"))

    val cases = Seq(
      ("t09-blocked", "0-0", CardCheck(true, "BLOCKED", true)),
      ("t09-unlisted", "0-1", CardCheck(false, "SKIPPED", false)),
      ("t09-false-positive", falsePositiveCard, CardCheck(true, "UNLISTED", false))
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

    Files.writeString(Paths.get("data", "t09-results.jsonl"), rows.mkString("", "\n", "\n"))
    rows.foreach(println)
    println("PASS: all 3 blocked-card checks")
  }
}