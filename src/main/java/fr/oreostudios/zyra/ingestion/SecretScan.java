package fr.oreostudios.zyra.ingestion;

import java.util.regex.Pattern;

/** Last check before text enters the bundle. A false positive only costs one passage. */
final class SecretScan {
    private static final Pattern SECRET = Pattern.compile(
            "-----BEGIN [A-Z ]*PRIVATE KEY|\\bgh[opsur]_[A-Za-z0-9]{20,}|\\bgithub_pat_\\w{20,}|\\bAKIA[0-9A-Z]{16}\\b"
            + "|\\bcz[mk]_[A-Za-z0-9]{4,}_[A-Za-z0-9]{12,}|\\beyJ[\\w-]{10,}\\.[\\w-]{10,}\\.|discord(?:app)?\\.com/api/webhooks/\\d"
            + "|(?i)\\b(?:password|secret|token|api[_-]?key)\\s*[:=]\\s*[\"']?(?=[A-Za-z0-9+/_-]*\\d)[A-Za-z0-9+/_-]{16,}");

    static boolean found(String text) {
        return SECRET.matcher(text).find();
    }

    private SecretScan() {}
}
