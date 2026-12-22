package dk.hop.collection.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IsbnEanTest {

    @Test
    void codeIsOptional() {
        assertNull(IsbnEan.normalize(null));
        assertNull(IsbnEan.normalize("  "));
    }

    @Test
    void normalizesValidCodes() {
        assertEquals("0306406152", IsbnEan.normalize("0-306-40615-2"));
        assertEquals("080442957X", IsbnEan.normalize("0-8044-2957-x"));
        assertEquals("9780306406157", IsbnEan.normalize("978 0-306-40615-7"));
        assertEquals("96385074", IsbnEan.normalize("96385074"));
    }

    @Test
    void rejectsInvalidCodes() {
        assertThrows(IllegalArgumentException.class,
                () -> IsbnEan.normalize("9780306406158"));
        assertThrows(IllegalArgumentException.class,
                () -> IsbnEan.normalize("ABC"));
        assertThrows(IllegalArgumentException.class,
                () -> IsbnEan.normalize("96385075"));
    }

    @Test
    void equivalentIsbnFormatsHaveSameComparisonCode() {
        assertEquals("9780306406157", IsbnEan.comparisonCode("0-306-40615-2"));
        assertEquals("9780306406157", IsbnEan.comparisonCode("978-0-306-40615-7"));
        assertEquals("96385074", IsbnEan.comparisonCode("96385074"));
        assertNull(IsbnEan.comparisonCode(null));
    }
}
