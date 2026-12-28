package voice.core.sleeptimer

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * product: Looks for sustained movement rather than a single jolt. A phone being set down produces
 * one spike, while moving in bed keeps producing movement, so enough of the samples inside the
 * window have to carry acceleration and they have to span a short stretch of time.
 */
internal class MotionWindow {

  private val samples = ArrayDeque<Sample>()
  private var movingCount = 0

  fun add(
    timestamp: Duration,
    moving: Boolean,
  ): Boolean {
    samples.addLast(Sample(timestamp, moving))
    if (moving) movingCount++
    while (samples.size > MIN_SAMPLES && samples.first().timestamp < timestamp - MAX_WINDOW) {
      if (samples.removeFirst().moving) movingCount--
    }
    val span = samples.last().timestamp - samples.first().timestamp
    return samples.size >= MIN_SAMPLES &&
      movingCount >= samples.size * MIN_MOVING_SHARE &&
      span >= MIN_MOVING_SPAN
  }

  private class Sample(
    val timestamp: Duration,
    val moving: Boolean,
  )

  private companion object {
    // product: Short enough that moving in bed is picked up while it happens, long enough that the
    // movement has to last rather than being one bump.
    val MAX_WINDOW = 500.milliseconds
    val MIN_MOVING_SPAN = 200.milliseconds
    const val MIN_SAMPLES = 6

    // product: A little under half of the samples moving means the phone is being handled for a
    // while,
    // which a phone resting on the mattress does not reach.
    const val MIN_MOVING_SHARE = 0.5
  }
}
