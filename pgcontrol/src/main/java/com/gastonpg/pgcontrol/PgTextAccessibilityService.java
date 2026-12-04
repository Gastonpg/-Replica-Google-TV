package com.gastonpg.pgcontrol;

import android.accessibilityservice.AccessibilityService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.util.Base64;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** TV companion: reports focused editors and receives complete text over local Wi-Fi. */
public final class PgTextAccessibilityService extends AccessibilityService {
    private static volatile PgTextAccessibilityService active;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile ServerSocket server;
    private volatile Socket client;
    private volatile BufferedWriter output;
    private final Object outputLock = new Object();
    private volatile boolean running;
    private volatile long lastFocusSignal;

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        active = this;
        startWifiServer();
    }

    private void startWifiServer() {
        if (running) return;
        running = true;
        Thread thread = new Thread(() -> {
            try (ServerSocket listener = new ServerSocket(8766)) {
                server = listener;
                listener.setReuseAddress(true);
                while (running) {
                    Socket accepted = listener.accept();
                    accepted.setTcpNoDelay(true);
                    client = accepted;
                    try {
                        BufferedReader input = new BufferedReader(new InputStreamReader(accepted.getInputStream(), "UTF-8"));
                        output = new BufferedWriter(new OutputStreamWriter(accepted.getOutputStream(), "UTF-8"));
                        if (hasFocusedEditable()) writeLine("FOCUS");
                        String line;
                        while (running && (line = input.readLine()) != null) {
                            if (line.startsWith("TEXT\t")) {
                                String encoded = line.substring(5);
                                String value = new String(Base64.decode(encoded, Base64.DEFAULT), "UTF-8");
                                final boolean[] result = new boolean[]{false};
                                CountDownLatch done = new CountDownLatch(1);
                                main.post(() -> {
                                    try { result[0] = setFocusedText(value); }
                                    finally { done.countDown(); }
                                });
                                boolean completed = done.await(2500, TimeUnit.MILLISECONDS);
                                writeLine("ACK\t" + (completed && result[0] ? "1" : "0"));
                            }
                        }
                    } catch (Exception ignored) {
                    } finally {
                        output = null;
                        client = null;
                        try { accepted.close(); } catch (Exception ignored) { }
                    }
                }
            } catch (Exception ignored) {
            } finally {
                running = false;
            }
        }, "PG-WiFi-Keyboard");
        thread.setDaemon(true);
        thread.start();
    }

    private boolean hasFocusedEditable() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        boolean editable = focused != null && focused.isEditable();
        if (focused != null) focused.recycle();
        root.recycle();
        return editable;
    }

    private void writeLine(String line) {
        BufferedWriter writer = output;
        if (writer == null) return;
        synchronized (outputLock) {
            try { writer.write(line); writer.write("\n"); writer.flush(); }
            catch (Exception ignored) { }
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        active = this;
        if (event == null) return;
        int type = event.getEventType();
        if (type != AccessibilityEvent.TYPE_VIEW_FOCUSED &&
            type != AccessibilityEvent.TYPE_VIEW_CLICKED &&
            type != AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED &&
            type != AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) return;
        AccessibilityNodeInfo source = event.getSource();
        boolean editable = source != null && source.isEditable();
        if (!editable) {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                editable = focused != null && focused.isEditable();
                if (focused != null) focused.recycle();
                root.recycle();
            }
        }
        if (source != null) source.recycle();
        if (!editable) return;
        long now = System.currentTimeMillis();
        if (now - lastFocusSignal < 450L) return;
        lastFocusSignal = now;
        writeLine("FOCUS");
    }

    @Override public void onInterrupt() { }

    @Override public void onDestroy() {
        running = false;
        try { if (client != null) client.close(); } catch (Exception ignored) { }
        try { if (server != null) server.close(); } catch (Exception ignored) { }
        if (active == this) active = null;
        super.onDestroy();
    }

    static boolean setFocusedText(String value) {
        PgTextAccessibilityService service = active;
        if (service == null || value == null) return false;
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (target == null || !target.isEditable()) target = findEditableFocus(root);
        if (target == null) { root.recycle(); return false; }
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
