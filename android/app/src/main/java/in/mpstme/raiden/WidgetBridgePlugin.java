package in.mpstme.raiden;

import android.content.Context;

import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/** The web app hands the coming week's classes to the home-screen widget. */
@CapacitorPlugin(name = "WidgetBridge")
public class WidgetBridgePlugin extends Plugin {

    @PluginMethod
    public void setSchedule(PluginCall call) {
        String json = call.getString("json", "{}");
        Context ctx = getContext();
        ctx.getSharedPreferences(RaidenWidget.PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString("data", json)
                .apply();
        RaidenWidget.updateAll(ctx);
        call.resolve();
    }
}
