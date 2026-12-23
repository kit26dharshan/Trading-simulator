package com.tradingsimulator.util;

import com.tradingsimulator.exception.BusinessValidationException;

public final class InputSanitizer {

    private InputSanitizer() {}

    public static String sanitizeSymbol(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessValidationException("Stock symbol is required.");
        }
        String cleaned = raw.trim().toUpperCase().replaceAll("[^A-Z0-9._-]", "");
        if (cleaned.isEmpty() || cleaned.length() > 32) {
            throw new BusinessValidationException("Stock symbol must be 1–32 characters (letters, digits, '.', '-', '_').");
        }
        return cleaned;
    }

    public static String sanitizeText(String raw, int maxLen, String fallback) {
        if (raw == null) return fallback;
        String cleaned = raw.replaceAll("[\\p{Cntrl}&&[^\r\n\t]]", "").trim();
        cleaned = cleaned.replaceAll("<[^>]*>", "");
        if (cleaned.isEmpty()) return fallback;
        return cleaned.length() > maxLen ? cleaned.substring(0, maxLen) : cleaned;
    }

    public static String escapeCsv(Object val) {
        if (val == null) return "";
        String s = val.toString();
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }
}
