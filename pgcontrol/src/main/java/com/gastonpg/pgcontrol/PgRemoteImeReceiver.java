package com.gastonpg.pgcontrol;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Base64;

/** Receives a Base64 payload from the authenticated local ADB shell. */
public final class PgRemoteImeReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String encoded = intent.getStringExtra("text_b64");
        if (encoded == null || encoded.isEmpty()) return;
        try {
            String value = new String(Base64.decode(encoded, Base64.DEFAULT), "UTF-8");
            PgRemoteImeService.commitText(value);
        } catch (Exception ignored) { }
    }
}