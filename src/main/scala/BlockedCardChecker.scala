package cardsignal.bloom

import org.apache.spark.util.sketch.BloomFilter

final case class CardCheck(
                            bloomMatch: Boolean,
                            exactCheck: String,
                            confirmedAlert: Boolean
                          )

final class BlockedCardChecker(blockedCards: Set[String]) extends Serializable {
  private val expectedCards = math.max(1L, blockedCards.size.toLong)
  private val targetFalsePositiveRate = 0.01

  private val bloom = BloomFilter.create(expectedCards, targetFalsePositiveRate)
  blockedCards.foreach(cardId => bloom.putString(cardId))

  def check(cardId: String): CardCheck = {
    if (!bloom.mightContainString(cardId))
      CardCheck(false, "SKIPPED", false)
    else if (blockedCards.contains(cardId))
      CardCheck(true, "BLOCKED", true)
    else
      CardCheck(true, "UNLISTED", false)
  }
}