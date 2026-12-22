package dk.hop.collection.service;

import java.util.Locale;

public final class IsbnEan {

    private IsbnEan() {
    }

    // ISBN/EAN is optional. Remove separators before checking the check digit.
    public static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String code = value.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (code.matches("[0-9]{9}[0-9X]")) {
            int sum = 0;
            for (int i = 0; i < 10; i++) {
                int digit = code.charAt(i) == 'X' ? 10 : code.charAt(i) - '0';
                sum += digit * (10 - i);
            }
            if (sum % 11 == 0) {
                return code;
            }
        } else if (code.matches("[0-9]{8}|[0-9]{13}")) {
            int sum = 0;
            for (int i = code.length() - 1; i >= 0; i--) {
                int weight = (code.length() - 1 - i) % 2 == 0 ? 1 : 3;
                sum += (code.charAt(i) - '0') * weight;
            }
            if (sum % 10 == 0) {
                return code;
            }
        }

        throw new IllegalArgumentException("Invalid ISBN/EAN");
    }
}
