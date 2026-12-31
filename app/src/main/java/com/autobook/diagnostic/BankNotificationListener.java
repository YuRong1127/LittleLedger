package com.autobook.diagnostic;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public final class BankNotificationListener extends NotificationListenerService {
    @Override public void onListenerConnected() {
        super.onListenerConnected();
        Records.prefs(this).edit().putLong("lastConnected", System.currentTimeMillis()).apply();
    }
    private String text(Bundle extras, String key) {
        if (extras == null) return "";
        CharSequence value = extras.getCharSequence(key);
        return value == null ? "" : value.toString();
    }
    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        String pkg = sbn.getPackageName();
        Notification n = sbn.getNotification();
        if (n == null) return;
        boolean test = getPackageName().equals(pkg) && Records.CHANNEL.equals(n.getChannelId());
        // Return before accessing title or text for any unselected app.
        if (!test && !Records.allowed(this).contains(pkg)) return;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        Bundle extras = n.extras;
        String body = text(extras, Notification.EXTRA_BIG_TEXT);
        if (body.isEmpty()) body = text(extras, Notification.EXTRA_TEXT);
        if (body.isEmpty() && extras != null) {
            CharSequence[] lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (lines != null) for (CharSequence line : lines) body += (line == null ? "" : line.toString()) + "\n";
        }
        String title = text(extras, Notification.EXTRA_TITLE);
        String raw = title + "\n" + body;
        Parser.Result parsed = Parser.parse(raw);
        String label = pkg;
        try { label = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString(); }
        catch (Exception ignored) {}
        // A short-lived duplicate detector, not a copy of notification content.
        String signature = Records.fingerprint(sbn.getKey() + "|" + raw);
        Records.add(this, label, parsed, test, sbn.getPostTime(), signature);
    }
}
