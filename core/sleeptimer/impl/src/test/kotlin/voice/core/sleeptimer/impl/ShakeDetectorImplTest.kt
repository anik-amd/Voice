package voice.core.sleeptimer.impl

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.SensorBuilder
import org.robolectric.shadows.SensorEventBuilder
import voice.core.sleeptimer.ShakeDetectorImpl

@RunWith(AndroidJUnit4::class)
class ShakeDetectorImplTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val sensorManager = shadowOf(context.getSystemService<SensorManager>()!!)
  private val accelerometer =
    SensorBuilder.newBuilder().setType(Sensor.TYPE_ACCELEROMETER).build().also {
      sensorManager.addSensor(it)
    }
  private val shakeDetector = ShakeDetectorImpl(context)

  @Test
  fun `detect returns and stops listening once a shake is detected`() = runTest {
    val detection = launch { shakeDetector.detect() }
    runCurrent()
    assertTrue(sensorManager.getListeners().isNotEmpty())

    shake()
    runCurrent()

    assertTrue(detection.isCompleted)
    assertTrue(sensorManager.getListeners().isEmpty())
  }

  @Test
  fun `detect ignores the device lying still`() = runTest {
    val detection = launch { shakeDetector.detect() }
    runCurrent()

    repeat(25) { index ->
      send(
        timestampMillis = index * 20L,
        x = 0F,
        z = SensorManager.GRAVITY_EARTH,
      )
    }
    runCurrent()

    assertFalse(detection.isCompleted)
    detection.cancel()
  }

  @Test
  fun `detect ignores a phone that is picked up and put down`() = runTest {
    val detection = launch { shakeDetector.detect() }
    runCurrent()

    // A slow change of gravity alone must not read as motion, e.g. while rotating the phone.
    repeat(25) { index ->
      val tilt = index / 25F
      send(
        timestampMillis = index * 20L,
        x = SensorManager.GRAVITY_EARTH * tilt,
        z = SensorManager.GRAVITY_EARTH * (1 - tilt),
      )
    }
    runCurrent()

    assertFalse(detection.isCompleted)
    detection.cancel()
  }

  @Test
  fun `a gentle side to side shake is detected`() = runTest {
    val detection = launch { shakeDetector.detect() }
    runCurrent()

    repeat(25) { index ->
      val seconds = index * 0.02
      send(
        timestampMillis = index * 20L,
        x = 13F * sin(2 * PI * 3 * seconds).toFloat(),
        z = SensorManager.GRAVITY_EARTH,
      )
    }
    runCurrent()

    assertTrue(detection.isCompleted)
  }

  @Test
  fun `a shake with the phone lying flat is detected`() = runTest {
    val detection = launch { shakeDetector.detect() }
    runCurrent()

    // A hand shake on top of gravity only moves the reading by a few m/s² per sample.
    repeat(20) { index ->
      send(
        timestampMillis = index * 20L,
        x = if (index % 2 == 0) 3F else -3F,
        z = SensorManager.GRAVITY_EARTH,
      )
    }
    runCurrent()

    assertTrue(detection.isCompleted)
  }

  @Test
  fun `a short bump is not a shake`() = runTest {
    val detection = launch { shakeDetector.detect() }
    runCurrent()

    repeat(25) { index ->
      send(
        timestampMillis = index * 20L,
        x = if (index < 5) 15F else 0F,
        z = SensorManager.GRAVITY_EARTH,
      )
    }
    runCurrent()

    assertFalse(detection.isCompleted)
    detection.cancel()
  }

  @Test
  fun `detect stops listening when cancelled`() = runTest {
    val detection = launch { shakeDetector.detect() }
    runCurrent()
    assertTrue(sensorManager.getListeners().isNotEmpty())

    detection.cancel()
    runCurrent()

    assertTrue(sensorManager.getListeners().isEmpty())
  }

  private fun send(
    timestampMillis: Long,
    x: Float,
    z: Float,
  ) {
    val event =
      SensorEventBuilder.newBuilder(accelerometer, floatArrayOf(x, 0F, z))
        .setTimestamp(timestampMillis.milliseconds.inWholeNanoseconds)
        .build()
    sensorManager.sendSensorEventToListeners(event)
  }

  private fun shake() {
    repeat(4) { index ->
      val event =
        SensorEventBuilder.newBuilder(
            accelerometer,
            floatArrayOf(if (index % 2 == 0) 8F else -8F, 0F, SensorManager.GRAVITY_EARTH),
          )
          .setTimestamp((index * 100).milliseconds.inWholeNanoseconds)
          .build()
      sensorManager.sendSensorEventToListeners(event)
    }
  }
}
