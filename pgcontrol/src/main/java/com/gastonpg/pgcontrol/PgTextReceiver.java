package com.gastonpg.pgcontrol;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Base64;

public final class PgTextReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String encoded = intent == null ? null : intent.getStringExtra("text_b64");
        if (encoded == null || encoded.isEmpty()) {
            setResultCode(0);
            return;
        }
        try {
            String value = new String(Base64.decode(encoded, Base64.DEFAULT), "UTF-8");
            setResultCode(PgTextAccessibilityService.setFocusedText(value) ? 1 : 0);
        } catch (Exception ignored) {
            setResultCode(0);
        }
    }
}