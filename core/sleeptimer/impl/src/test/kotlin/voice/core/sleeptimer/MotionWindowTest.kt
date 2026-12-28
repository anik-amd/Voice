package voice.core.sleeptimer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class MotionWindowTest {

  private val window = MotionWindow()

  @Test
  fun `sustained movement is reported once it spans the minimum window`() {
    val results = (0 until 15).map { index -> window.add((index * 20).milliseconds, moving = true) }

    // product: Six samples are collected first, then the movement has to span 200 ms before it
    // counts.
    assertFalse(results.take(10).any { it })
    assertTrue(results.drop(10).all { it })
  }

  @Test
  fun `a single jolt is not movement`() {
    val results =
      (0 until 25).map { index -> window.add((index * 20).milliseconds, moving = index < 4) }
    assertFalse(results.any { it })
  }

  @Test
  fun `a phone that is only now and then accelerated is not moving`() {
    val results =
      (0 until 30).map { index -> window.add((index * 20).milliseconds, moving = index % 4 == 0) }
    assertFalse(results.any { it })
  }

  @Test
  fun `a short burst at the very start is not enough`() {
    assertFalse(window.add(0.milliseconds, moving = true))
    assertFalse(window.add(20.milliseconds, moving = true))
    assertFalse(window.add(40.milliseconds, moving = true))
    assertFalse(window.add(60.milliseconds, moving = true))
    assertFalse(window.add(80.milliseconds, moving = true))
  }

  @Test
  fun `old samples do not pile up into a false detection`() {
    repeat(20) { index -> assertFalse(window.add((index * 20).milliseconds, moving = false)) }
    assertFalse(window.add(1000.milliseconds, moving = true))
    assertFalse(window.add(1020.milliseconds, moving = true))
  }

  @Test
  fun `a full window of movement is a single detection`() {
    assertEquals(
      expected = true,
      actual = (0 until 6).map { window.add((it * 40).milliseconds, moving = true) }.last(),
    )
  }
}
