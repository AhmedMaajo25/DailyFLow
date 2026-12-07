package com.dailyflow.app;

import android.os.Bundle;
import androidx.activity.result.ActivityResultLauncher;
import com.getcapacitor.BridgeActivity;
import java.util.Set;
import java.util.function.Consumer;

public class MainActivity extends BridgeActivity {
    static ActivityResultLauncher<Set<String>> hcLauncher;
    static Consumer<Set<String>> hcCallback;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(SmsReaderPlugin.class);
        registerPlugin(WidgetBridgePlugin.class);
        registerPlugin(StepCounterPlugin.class);
        registerPlugin(BiometricPlugin.class);
        super.onCreate(savedInstanceState);
        hcLauncher = registerForActivityResult(HealthSteps.contract(), granted -> {
            Consumer<Set<String>> cb = hcCallback;
            hcCallback = null;
            if (cb != null) cb.accept(granted);
        });
        try { HealthSteps.schedule(this); } catch (Exception e) { }
    }
}
