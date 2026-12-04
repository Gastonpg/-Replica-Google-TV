package com.gastonpg.pgcontrol;

import android.inputmethodservice.InputMethodService;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.os.Handler;
import android.os.Looper;
import android.view.inputmethod.InputConnection;

/** Minimal TV-side IME. It commits a complete string in one InputConnection operation. */
public final class PgRemoteImeService extends InputMethodService {
    private static volatile PgRemoteImeService active;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override public void onCreate() {
        super.onCreate();
        active = this;
    }

    @Override public void onDestroy() {
        if (active == this) active = null;
        super.onDestroy();
    }

    @Override public View onCreateInputView() {
        FrameLayout blank = new FrameLayout(this);
        blank.setLayoutParams(new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return blank;
    }

    @Override public boolean onEvaluateInputViewShown() {
        return false;
    }

    static void commitText(String value) {
        PgRemoteImeService service = active;
        if (service == null || value == null) return;
        service.main.post(() -> {
            InputConnection connection = service.getCurrentInputConnection();
            if (connection != null) {
                connection.beginBatchEdit();
                connection.commitText(value, 1);
                connection.endBatchEdit();
            }
        });
    }
}