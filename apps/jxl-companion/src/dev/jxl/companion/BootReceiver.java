package dev.jxl.companion;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                && context.getSharedPreferences("startup", Context.MODE_PRIVATE).contains("address")) {
            context.startForegroundService(new Intent(context, CompanionService.class));
        }
    }
}
