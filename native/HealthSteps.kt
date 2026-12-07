package com.dailyflow.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Daily step totals. Uses Health Connect when it is installed and allowed
 * (steps from every app and watch), and the phone's own step sensor otherwise.
 * Results are kept in SharedPreferences so the app, the widget and the
 * background worker all see the same numbers.
 */
object HealthSteps {
    const val PROVIDER = "com.google.android.apps.healthdata"
    const val READ_STEPS = "android.permission.health.READ_STEPS"
    const val READ_BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
    const val PREFS = "dailyflow_steps"
    private const val DAYS = 30

    @JvmStatic fun sdkStatus(ctx: Context): Int = HealthConnectClient.getSdkStatus(ctx, PROVIDER)

    @JvmStatic fun available(ctx: Context): Boolean = sdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE

    @JvmStatic fun permissions(): Set<String> = setOf(READ_STEPS, READ_BACKGROUND)

    @JvmStatic fun contract(): ActivityResultContract<Set<String>, Set<String>> =
        PermissionController.createRequestPermissionResultContract(PROVIDER)

    @JvmStatic fun granted(ctx: Context): Set<String> {
        if (!available(ctx)) return emptySet()
        return try {
            runBlocking { HealthConnectClient.getOrCreate(ctx, PROVIDER).permissionController.getGrantedPermissions() }
        } catch (e: Exception) { emptySet() }
    }

    /** Day totals from Health Connect for the last 30 days, or null if it can't be used. */
    private fun readHealthConnect(ctx: Context): Map<String, Long>? {
        if (!available(ctx) || !granted(ctx).contains(READ_STEPS)) return null
        return try {
            runBlocking {
                val client = HealthConnectClient.getOrCreate(ctx, PROVIDER)
                val start = LocalDate.now().minusDays((DAYS - 1).toLong()).atStartOfDay()
                val res = client.aggregateGroupByPeriod(
                    AggregateGroupByPeriodRequest(
                        metrics = setOf(StepsRecord.COUNT_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(start, LocalDateTime.now()),
                        timeRangeSlicer = Period.ofDays(1)
                    )
                )
                val out = HashMap<String, Long>()
                for (b in res) out[b.startTime.toLocalDate().toString()] = b.result[StepsRecord.COUNT_TOTAL] ?: 0L
                out
            }
        } catch (e: Exception) { null }
    }

    /** One reading of the hardware step counter (steps since the phone last restarted). */
    private fun readSensor(ctx: Context): Long? {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return null
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return null
        val latch = CountDownLatch(1)
        var value: Long? = null
        val thread = HandlerThread("steps").apply { start() }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { if (value == null) { value = e.values[0].toLong(); latch.countDown() } }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        try {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, Handler(thread.looper))
            latch.await(6, TimeUnit.SECONDS)
        } catch (e: Exception) {
        } finally {
            sm.unregisterListener(listener)
            thread.quitSafely()
        }
        return value
    }

    /** Turns raw sensor readings into a total per day, surviving restarts. */
    private fun recordSensor(ctx: Context, v: Long) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val hist = JSONObject(p.getString("hist", "{}") ?: "{}")
        val day = LocalDate.now().toString()
        val bootNow = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        var base = p.getLong("base", Long.MIN_VALUE)
        val last = p.getLong("last", -1L)
        val lastDay = p.getString("day", null)
        val lastBoot = p.getLong("boot", 0L)
        if (base == Long.MIN_VALUE || last < 0) {
            base = v // first reading ever: start counting from now
        } else {
            val rebooted = v < last || Math.abs(bootNow - lastBoot) > 120_000
            val todaySoFar = if (lastDay == day) last - base else 0L
            if (lastDay != day) {
                // new day: steps after the last reading count for today
                base = if (rebooted) 0L else last
            } else if (rebooted) {
                base = -todaySoFar // continue today's count after a restart
            }
        }
        val today = (v - base).coerceAtLeast(0L)
        hist.put(day, maxOf(today, hist.optLong(day, 0L)))
        p.edit().putLong("base", base).putLong("last", v).putString("day", day).putLong("boot", bootNow)
            .putString("hist", trim(hist).toString()).putString("src", "sensor").apply()
    }

    private fun trim(o: JSONObject): JSONObject {
        val keep = LocalDate.now().minusDays(60).toString()
        val out = JSONObject()
        o.keys().forEach { k -> if (k >= keep) out.put(k, o.get(k)) }
        return out
    }

    /** Refreshes today's steps. Call from a background thread. Returns where they came from. */
    @JvmStatic fun sync(ctx: Context, sensorAllowed: Boolean): String {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val hc = readHealthConnect(ctx)
        if (hc != null) {
            val hist = JSONObject(p.getString("hist", "{}") ?: "{}")
            for ((k, v) in hc) hist.put(k, v)
            p.edit().putString("hist", trim(hist).toString()).putString("src", "health").apply()
            return "health"
        }
        if (sensorAllowed) {
            val v = readSensor(ctx)
            if (v != null) { recordSensor(ctx, v); return "sensor" }
        }
        return "none"
    }

    @JvmStatic fun history(ctx: Context): JSONObject =
        JSONObject(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("hist", "{}") ?: "{}")

    @JvmStatic fun todaySteps(ctx: Context): Long = history(ctx).optLong(LocalDate.now().toString(), -1L)

    @JvmStatic fun schedule(ctx: Context) {
        val req = PeriodicWorkRequest.Builder(StepWorker::class.java, 15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("dailyflow-steps", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}

/** Runs about every 15 minutes, even when the app is closed. */
class StepWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        val sensorOk = android.os.Build.VERSION.SDK_INT < 29 ||
            ctx.checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        try { HealthSteps.sync(ctx, sensorOk) } catch (e: Exception) {}
        try { DailyFlowWidget.updateAll(ctx) } catch (e: Exception) {}
        return Result.success()
    }
}
