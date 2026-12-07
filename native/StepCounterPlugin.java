package com.dailyflow.app;

import android.Manifest;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import androidx.health.connect.client.HealthConnectClient;
import java.util.Set;

/** Daily steps from Health Connect, or the phone's step sensor when Health Connect isn't set up. */
@CapacitorPlugin(
    name = "StepCounter",
    permissions = { @Permission(strings = { Manifest.permission.ACTIVITY_RECOGNITION }, alias = "activity") }
)
public class StepCounterPlugin extends Plugin {

    private boolean sensorAllowed() {
        return Build.VERSION.SDK_INT < 29 || getPermissionState("activity") == PermissionState.GRANTED;
    }

    @PluginMethod
    public void read(PluginCall call) {
        boolean hc = HealthSteps.available(getContext()) && HealthSteps.granted(getContext()).contains(HealthSteps.READ_STEPS);
        if (!hc && !sensorAllowed() && !Boolean.TRUE.equals(call.getBoolean("quiet", false))) {
            requestPermissionForAlias("activity", call, "permCallback");
            return;
        }
        doRead(call);
    }

    @PermissionCallback
    private void permCallback(PluginCall call) { doRead(call); }

    private void doRead(final PluginCall call) {
        final boolean sensorOk = sensorAllowed();
        new Thread(() -> {
            try {
                String src = HealthSteps.sync(getContext(), sensorOk);
                HealthSteps.schedule(getContext());
                DailyFlowWidget.updateAll(getContext());
                JSObject r = new JSObject();
                r.put("source", src);
                r.put("health", healthState());
                r.put("history", JSObject.fromJSONObject(HealthSteps.history(getContext())));
                call.resolve(r);
            } catch (Exception e) {
                call.reject(e.getMessage() == null ? "Could not read steps" : e.getMessage());
            }
        }).start();
    }

    private String healthState() {
        int s = HealthSteps.sdkStatus(getContext());
        if (s == HealthConnectClient.SDK_AVAILABLE) {
            return HealthSteps.granted(getContext()).contains(HealthSteps.READ_STEPS) ? "connected" : "available";
        }
        return s == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ? "install" : "unsupported";
    }

    @PluginMethod
    public void status(PluginCall call) {
        new Thread(() -> {
            JSObject r = new JSObject();
            r.put("health", healthState());
            call.resolve(r);
        }).start();
    }

    /** Opens the Health Connect permission screen, or its Play Store page if it needs installing. */
    @PluginMethod
    public void connectHealth(final PluginCall call) {
        int s = HealthSteps.sdkStatus(getContext());
        if (s != HealthConnectClient.SDK_AVAILABLE) {
            if (s == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + HealthSteps.PROVIDER + "&url=healthconnect%3A%2F%2Fonboarding"));
                i.setPackage("com.android.vending");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { getContext().startActivity(i); } catch (Exception e) {
                    getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + HealthSteps.PROVIDER)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                }
                JSObject r = new JSObject();
                r.put("health", "install");
                call.resolve(r);
            } else {
                call.reject("Health Connect is not supported on this phone");
            }
            return;
        }
        if (MainActivity.hcLauncher == null) { call.reject("Please restart the app"); return; }
        MainActivity.hcCallback = (Set<String> granted) -> {
            JSObject r = new JSObject();
            r.put("health", granted.contains(HealthSteps.READ_STEPS) ? "connected" : "available");
            r.put("background", granted.contains(HealthSteps.READ_BACKGROUND));
            call.resolve(r);
        };
        getActivity().runOnUiThread(() -> MainActivity.hcLauncher.launch(HealthSteps.permissions()));
    }
}
