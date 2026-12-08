package cardsignal.bloom

import com.google.common.hash.{BloomFilter, Funnels}
import java.nio.charset.StandardCharsets

final case class CardCheck(
                            bloomMatch: Boolean,
                            exactCheck: String,
                            confirmedAlert: Boolean
                          )

final class BlockedCardChecker(blockedCards: Set[String]) extends Serializable {
  private val bloom = BloomFilter.create[CharSequence](
    Funnels.stringFunnel(StandardCharsets.UTF_8),
    math.max(1, blockedCards.size),
    0.01
  )
  blockedCards.foreach(cardId => bloom.put(cardId))

  def check(cardId: String): CardCheck = {
    if (!bloom.mightContain(cardId))
      CardCheck(false, "SKIPPED", false)
    else if (blockedCards.contains(cardId))
      CardCheck(true, "BLOCKED", true)
    else
      CardCheck(true, "UNLISTED", false)
  }
}