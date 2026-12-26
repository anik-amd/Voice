package voice.core.sleeptimer

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.core.content.getSystemService
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation

@ContributesBinding(AppScope::class)
class ShakeDetectorImpl(private val context: Context) : ShakeDetector {

  override suspend fun detect() {
    val sensorManager = context.getSystemService<SensorManager>() ?: awaitCancellation()
    val accelerometer =
      sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: awaitCancellation()
    val shaken = CompletableDeferred<Unit>()
    val shakeWindow = ShakeWindow()
    val movement = Movement()
    val listener =
      object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
          if (shakeWindow.add(event.timestamp.nanoseconds, movement.change(event.values))) {
            shaken.complete(Unit)
          }
        }

        override fun onAccuracyChanged(
          sensor: Sensor,
          accuracy: Int,
        ) {}
      }
    sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
    try {
      shaken.await()
    } finally {
      sensorManager.unregisterListener(listener)
    }
  }
}

/**
 * platform: The accelerometer reports gravity on top of any movement, and gravity depends on how
 * the phone is held, so comparing the raw magnitude against a fixed threshold never fires for a
 * normal hand shake. What separates a shake from a phone lying still or being set down is how
 * quickly the reading changes, so each sample is compared with the previous one.
 */
private class Movement {

  private var previous: FloatArray? = null

  fun change(values: FloatArray): Boolean {
    val last = previous
    previous = values.copyOf()
    if (last == null) return false
    var sum = 0F
    for (index in values.indices) {
      val delta = values[index] - last[index]
      sum += delta * delta
    }
    return sqrt(sum) >= MOVEMENT_THRESHOLD
  }

  private companion object {
    // platform: m/s2 between two consecutive samples. A phone held or lying still stays below 0.5,
    // a hand shake moves the reading by several m/s2 per sample.
    const val MOVEMENT_THRESHOLD = 1.5F
  }
}

