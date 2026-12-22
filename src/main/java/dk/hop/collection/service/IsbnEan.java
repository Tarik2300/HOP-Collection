package dk.hop.collection.service;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class IsbnEan {

    private IsbnEan() {
    }

    // A single search field accepts ordinary titles and ISBN-10/ISBN-13.
    // Short numeric titles (e.g. 1984) are still ordinary text searches.
    public static String openLibraryQuery(String query) {
        String text = query.strip();
        String code = text.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (!code.matches("[0-9]{9}[0-9X]|[0-9]{13}")) {
            return text;
        }

        String isbn = normalize(code);
        if (isbn.length() == 13 && !isbn.startsWith("978") && !isbn.startsWith("979")) {
            throw new IllegalArgumentException("Invalid ISBN");
        }
        return "isbn:" + isbn;
    }

    // Metadata can contain invalid identifiers; ignore them rather than invent a match.
    public static String validBookIsbn(String value) {
        try {
            String isbn = normalize(value);
            if (isbn != null && (isbn.length() == 10
                    || (isbn.length() == 13 && (isbn.startsWith("978") || isbn.startsWith("979"))))) {
                return isbn;
            }
        } catch (IllegalArgumentException ignored) {
            // External catalog metadata is optional.
        }
        return null;
    }

    public static boolean matchesBookIsbn(String requested, List<String> candidates) {
        String isbn = validBookIsbn(requested);
        if (isbn == null) {
            return false;
        }
        String comparison = comparisonCode(isbn);
        return candidates.stream()
                .map(IsbnEan::validBookIsbn)
                .filter(Objects::nonNull)
                .map(IsbnEan::comparisonCode)
                .anyMatch(comparison::equals);
    }

    // ISBN-10 and its equivalent ISBN-13 should match in searches.
    public static String comparisonCode(String value) {
        String code = normalize(value);
        if (code == null || code.length() != 10) {
            return code;
        }

        String prefix = "978" + code.substring(0, 9);
        int sum = 0;
        for (int i = 0; i < prefix.length(); i++) {
            sum += (prefix.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
        }
        return prefix + ((10 - sum % 10) % 10);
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
