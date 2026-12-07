package com.dailyflow.app;

import android.Manifest;
import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import java.util.concurrent.atomic.AtomicBoolean;

/** Reads the phone's hardware step counter (steps since last reboot). */
@CapacitorPlugin(
    name = "StepCounter",
    permissions = { @Permission(strings = { Manifest.permission.ACTIVITY_RECOGNITION }, alias = "activity") }
)
public class StepCounterPlugin extends Plugin {

    @PluginMethod
    public void read(PluginCall call) {
        if (Build.VERSION.SDK_INT >= 29 && getPermissionState("activity") != PermissionState.GRANTED) {
            requestPermissionForAlias("activity", call, "permCallback");
            return;
        }
        doRead(call);
    }

    @PermissionCallback
    private void permCallback(PluginCall call) {
        if (getPermissionState("activity") == PermissionState.GRANTED) doRead(call);
        else call.reject("Physical activity permission denied");
    }

    private void doRead(final PluginCall call) {
        final SensorManager sm = (SensorManager) getContext().getSystemService(Context.SENSOR_SERVICE);
        final Sensor s = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (s == null) { call.reject("No step sensor"); return; }
        final AtomicBoolean done = new AtomicBoolean(false);
        final Handler h = new Handler(Looper.getMainLooper());
        final SensorEventListener[] holder = new SensorEventListener[1];
        holder[0] = new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent e) {
                if (!done.compareAndSet(false, true)) return;
                sm.unregisterListener(this);
                JSObject r = new JSObject();
                r.put("steps", (long) e.values[0]);
                r.put("bootTime", System.currentTimeMillis() - SystemClock.elapsedRealtime());
                call.resolve(r);
            }
            @Override
            public void onAccuracyChanged(Sensor sensor, int accuracy) {}
        };
        sm.registerListener(holder[0], s, SensorManager.SENSOR_DELAY_NORMAL);
        h.postDelayed(() -> {
            if (done.compareAndSet(false, true)) {
                sm.unregisterListener(holder[0]);
                call.reject("Step sensor timeout");
            }
        }, 8000);
    }
}
