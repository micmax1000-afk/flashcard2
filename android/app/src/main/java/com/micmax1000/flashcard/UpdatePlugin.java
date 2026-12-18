package com.micmax1000.flashcard;

import android.app.Activity;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/** Plugin Capacitor locale: espone al JS versione, interruttore avvisi e controllo manuale. */
@CapacitorPlugin(name = "AppUpdate")
public class UpdatePlugin extends Plugin {

    @PluginMethod
    public void getInfo(PluginCall call) {
        JSObject result = new JSObject();
        result.put("versionName", Updater.installedName(getContext()));
        result.put("versionCode", Updater.installedCode(getContext()));
        result.put("autoCheck", Updater.autoCheck(getContext()));
        call.resolve(result);
    }

    @PluginMethod
    public void setAutoCheck(PluginCall call) {
        boolean enabled = Boolean.TRUE.equals(call.getBoolean("enabled", true));
        Updater.setAutoCheck(getContext(), enabled);
        JSObject result = new JSObject();
        result.put("autoCheck", Updater.autoCheck(getContext()));
        call.resolve(result);
    }

    @PluginMethod
    public void checkNow(PluginCall call) {
        Activity activity = getActivity();
        if (activity == null) {
            call.reject("Attività non disponibile");
            return;
        }
        activity.runOnUiThread(() -> UpdateUi.check(activity, true));
        call.resolve();
    }
}
