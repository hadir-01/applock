package org.local.applock;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Settings and password hash, kept in app-private storage. */
final class Store {
    private final SharedPreferences p;

    Store(Context c) { p = c.getSharedPreferences("s", Context.MODE_PRIVATE); }

    Set<String> locked() { return new HashSet<>(p.getStringSet("locked", new HashSet<>())); }

    void setLocked(String pkg, boolean on) {
        Set<String> s = locked();
        if (on) s.add(pkg); else s.remove(pkg);
        p.edit().putStringSet("locked", s).apply();
    }

    /** Milliseconds; -1 means until the screen turns off. */
    long duration() { return p.getLong("duration", 0); }
    void setDuration(long ms) { p.edit().putLong("duration", ms).apply(); }

    boolean flag(String key) { return p.getBoolean(key, false); }
    void setFlag(String key, boolean v) { p.edit().putBoolean(key, v).apply(); }

    boolean usageMode() { return p.getBoolean("usage", false); }

    /** Recent apps lock is on unless the user turns it off. */
    boolean recents() { return p.getBoolean("recents", true); }

    /** The last few home screen and system windows, to help fix recent apps detection. */
    String systemWindows() { return p.getString("windows", "none yet"); }

    void addSystemWindow(String w) {
        String old = p.getString("windows", "");
        if (old.startsWith(w)) return;
        String[] lines = (w + "\n" + old).split("\n");
        p.edit().putString("windows",
                String.join("\n", Arrays.copyOf(lines, Math.min(lines.length, 8)))).apply();
    }

    boolean hasPassword() { return p.contains("hash"); }

    void setPassword(String pw) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        p.edit().putBoolean("pin", pw.matches("[0-9]+"))
                .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString("hash", Base64.encodeToString(hash(pw, salt), Base64.NO_WRAP))
                .apply();
    }

    /** Time and app name of wrong attempts, newest first. Kept only on the phone. */
    List<String> failures() {
        String s = p.getString("log", "");
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split("\n")));
    }

    void addFailure(String app) {
        List<String> l = failures();
        l.add(0, DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date())
                + "  " + app.replace('\n', ' '));
        if (l.size() > 30) l = l.subList(0, 30);
        p.edit().putString("log", String.join("\n", l)).apply();
    }

    void clearFailures() { p.edit().remove("log").apply(); }

    long waitSeconds() {
        long left = p.getLong("blockedUntil", 0) - System.currentTimeMillis();
        return left > 0 ? (left + 999) / 1000 : 0;
    }

    boolean check(String pw) {
        if (waitSeconds() > 0 || !hasPassword()) return false;
        byte[] salt = Base64.decode(p.getString("salt", ""), Base64.NO_WRAP);
        byte[] want = Base64.decode(p.getString("hash", ""), Base64.NO_WRAP);
        if (MessageDigest.isEqual(want, hash(pw, salt))) {
            p.edit().remove("fails").remove("blockedUntil").apply();
            return true;
        }
        int fails = p.getInt("fails", 0) + 1;
        SharedPreferences.Editor e = p.edit().putInt("fails", fails);
        if (fails % 5 == 0) e.putLong("blockedUntil", System.currentTimeMillis() + 30_000);
        e.apply();
        return false;
    }

    private static byte[] hash(String pw, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pw.toCharArray(), salt, 210_000, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
