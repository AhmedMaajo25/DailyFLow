package com.dailyflow.app;

import android.content.Context;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/** Receives today's data from the app and refreshes the home screen widget. */
@CapacitorPlugin(name = "WidgetBridge")
public class WidgetBridgePlugin extends Plugin {
    @PluginMethod
    public void update(PluginCall call) {
        String data = call.getString("data", "");
        getContext().getSharedPreferences(DailyFlowWidget.PREFS, Context.MODE_PRIVATE).edit().putString("data", data).apply();
        DailyFlowWidget.updateAll(getContext());
        call.resolve();
    }
}
