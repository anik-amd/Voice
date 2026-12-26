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
    val moved = CompletableDeferred<Unit>()
    val motionWindow = MotionWindow()
    val motion = Motion()
    val listener =
      object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
          if (motionWindow.add(event.timestamp.nanoseconds, motion.add(event.values))) {
            moved.complete(Unit)
          }
        }

        override fun onAccuracyChanged(
          sensor: Sensor,
          accuracy: Int,
        ) {}
      }
    sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
    try {
      moved.await()
    } finally {
      sensorManager.unregisterListener(listener)
    }
  }
}

/**
 * platform: The accelerometer reports gravity on top of any movement, and gravity points wherever
 * the phone is held, so the raw magnitude only crosses a high threshold during a deliberate shake.
 * Subtracting a running estimate of gravity leaves the movement itself, which turning over in bed
 * already produces.
 */
private class Motion {

  private var gravity: FloatArray? = null

  fun add(values: FloatArray): Boolean {
    val estimate = gravity ?: values.copyOf().also { gravity = it }
    var sum = 0F
    for (index in values.indices) {
      val linear = values[index] - estimate[index]
      sum += linear * linear
      estimate[index] = SMOOTHING * estimate[index] + (1 - SMOOTHING) * values[index]
    }
    return sqrt(sum) >= ACCELERATION_THRESHOLD
  }

  private companion object {
    // platform: Follows gravity over roughly a tenth of a second, which keeps up with how the phone
    // is held while leaving the movement itself in the residual.
    const val SMOOTHING = 0.8F

    // platform: m/s2 on top of gravity. A phone lying still sits well below this; resting it on the
    // mattress and shifting around in bed both reach it.
    const val ACCELERATION_THRESHOLD = 0.04F
  }
}

