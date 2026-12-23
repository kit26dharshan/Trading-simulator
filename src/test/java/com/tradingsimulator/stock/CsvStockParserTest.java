package com.tradingsimulator.stock;

import com.tradingsimulator.exception.BusinessValidationException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class CsvStockParserTest {

    private final CsvStockParser parser = new CsvStockParser();

    @Test
    void parsesYahooFormatPreferringAdjCloseAndSortsChronologically() {
        String csv = """
                Date,Open,High,Low,Close,Adj Close,Volume
                2024-06-05,102,105,101,104,100.50,500000
                2024-06-03,100,103,99,102,98.25,450000
                2024-06-04,101,104,100,103,99.10,480000
                """;
        CsvStockParser.ParseResult result = parser.parse(stream(csv));
        assertEquals(3, result.rows().size());
        assertEquals(LocalDate.of(2024, 6, 3), result.rows().get(0).date());
        assertEquals(LocalDate.of(2024, 6, 5), result.rows().get(2).date());
        assertEquals(0, new BigDecimal("98.25").compareTo(result.rows().get(0).analysisPrice()));
        assertEquals("ADJ_CLOSE", result.priceColumnUsed());
        assertEquals(0, result.skippedInvalidRows());
    }

    @Test
    void parsesMinimalDateAndCloseCsvAndFallsBackToClose() {
        String csv = """
                Date,Close
                2024-06-01,250.5
                2024-06-02,255.0
                """;
        CsvStockParser.ParseResult result = parser.parse(stream(csv));
        assertEquals(2, result.rows().size());
        assertEquals("CLOSE", result.priceColumnUsed());
        assertEquals(0, new BigDecimal("250.5").compareTo(result.rows().get(0).analysisPrice()));
        assertNull(result.rows().get(0).open());
    }

    @Test
    void skipsInvalidRowsAndDeduplicatesDuplicateDates() {
        String csv = """
                Date,Open,High,Low,Close,Adj Close,Volume
                2024-06-01,100,102,99,101,101,1000
                2024-06-01,100,103,99,102,102,2000
                bad-date,100,102,99,101,101,1000
                2024-06-02,102,104,101,null,null,1500
                2024-06-03,103,105,102,104,,1600
                """;
        CsvStockParser.ParseResult result = parser.parse(stream(csv));
        assertEquals(2, result.rows().size());
        assertEquals(1, result.duplicateDateRows());
        assertEquals(2, result.skippedInvalidRows());
        assertEquals(0, new BigDecimal("102").compareTo(result.rows().get(0).analysisPrice()));
        assertEquals(0, new BigDecimal("104").compareTo(result.rows().get(1).analysisPrice()));
        assertEquals("ADJ_CLOSE_FALLBACK_CLOSE", result.priceColumnUsed());
    }

    @Test
    void rejectsEmptyOrMissingHeaderColumns() {
        assertThrows(BusinessValidationException.class, () -> parser.parse(stream("")));
        assertThrows(BusinessValidationException.class, () -> parser.parse(stream("Date,Open,High\n2024-06-01,1,2\n")));
        assertThrows(BusinessValidationException.class, () -> parser.parse(stream("Open,Close\n1,2\n")));
    }

    private ByteArrayInputStream stream(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }
}
