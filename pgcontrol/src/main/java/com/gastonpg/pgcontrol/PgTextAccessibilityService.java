package com.gastonpg.pgcontrol;

import android.accessibilityservice.AccessibilityService;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;

/** TV companion: inserts the entire phone-composed string into the currently focused editor. */
public final class PgTextAccessibilityService extends AccessibilityService {
    private static volatile PgTextAccessibilityService active;

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        active = this;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        // Keep a live reference while Android binds the service; field discovery is handled by
        // the phone's existing focused-editor probe so we don't pop UI for every text change.
        active = this;
    }

    @Override public void onInterrupt() { }

    @Override public void onDestroy() {
        if (active == this) active = null;
        super.onDestroy();
    }

    static boolean setFocusedText(String value) {
        PgTextAccessibilityService service = active;
        if (service == null || value == null) return false;
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (target == null || !target.isEditable()) {
            target = findEditableFocus(root);
        }
        if (target == null) {
            root.recycle();
            return false;
        }
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value);
        boolean changed = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        if (!changed) {
            try {
                ClipboardManager clipboard = (ClipboardManager) service.getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("PG Control", value));
                changed = target.performAction(AccessibilityNodeInfo.ACTION_PASTE);
            } catch (Exception ignored) { }
        }
        target.recycle();
        root.recycle();
        return changed;
    }

    private static AccessibilityNodeInfo findEditableFocus(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isFocused() && node.isEditable()) return AccessibilityNodeInfo.obtain(node);
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            AccessibilityNodeInfo found = findEditableFocus(child);
            if (child != null) child.recycle();
            if (found != null) return found;
        }
        return null;
    }
}