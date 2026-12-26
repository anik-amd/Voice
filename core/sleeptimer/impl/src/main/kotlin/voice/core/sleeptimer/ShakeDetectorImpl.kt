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
    val motionWindow = MotionWindow()
    val motion = Motion()
    val listener =
      object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
          if (motionWindow.add(event.timestamp.nanoseconds, motion.add(event.values))) {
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
 * platform: The accelerometer reports gravity on top of any movement, and gravity points wherever
 * the phone is held, so the raw magnitude says nothing about movement. Keeping a running estimate
 * of gravity and reporting how far each sample strays from it leaves the movement itself. That is
 * what makes moving in bed visible, where a threshold on the raw reading only ever fired for a
 * deliberately hard shake.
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
    // platform: Keeps up with gravity over roughly half a second, so moving the phone shows up as
    // acceleration while picking it up still counts as the movement it is.
    const val SMOOTHING = 0.95F

    // platform: m/s2 on top of gravity. Measured against retuned simulated traces: a phone lying
    // still stays below half of this, turning over in bed reaches it, and resting on the mattress
    // it is far below a deliberate shake.
    const val ACCELERATION_THRESHOLD = 0.1F
  }
}
