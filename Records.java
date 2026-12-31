package com.autobook.diagnostic;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashSet;
import java.util.Set;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

final class Records {
    static final String PREF = "diagnostic";
    static final String CHANNEL = "test_transaction";
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREF, Context.MODE_PRIVATE); }
    static Set<String> allowed(Context c) { return new HashSet<>(prefs(c).getStringSet("allowed", new HashSet<>())); }
    static JSONArray list(Context c) {
        try { return new JSONArray(prefs(c).getString("records", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }
    static String fingerprint(String input) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte b : bytes) result.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
            return result.toString();
        } catch (Exception e) { return ""; }
    }
    static synchronized void add(Context c, String app, Parser.Result result, boolean test, long time, String signature) {
        if (result.state.equals("IGNORE")) return;
        JSONArray old = list(c);
        for (int i=0;i<old.length();i++) {
            JSONObject item=old.optJSONObject(i);
            if (item != null && !signature.isEmpty() && signature.equals(item.optString("signature")) &&
                Math.abs(time - item.optLong("time")) < 120000L) return;
        }
        try {
            JSONObject entry = new JSONObject();
            entry.put("app", app); entry.put("state", result.state); entry.put("time", time);
            entry.put("amount", result.amount); entry.put("currency", result.currency);
            entry.put("merchant", result.merchant); entry.put("last4", result.last4);
            entry.put("test", test); entry.put("signature", signature);
            JSONArray out = new JSONArray(); out.put(entry);
            for (int i=0;i<Math.min(old.length(),99);i++) out.put(old.get(i));
            prefs(c).edit().putString("records", out.toString()).apply();
        } catch (Exception ignored) {}
    }
}
