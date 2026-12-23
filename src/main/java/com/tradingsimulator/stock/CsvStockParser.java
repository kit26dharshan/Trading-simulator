package com.tradingsimulator.stock;

import com.tradingsimulator.exception.BusinessValidationException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

@Component
public class CsvStockParser {

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("M/d/yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("MM-dd-yyyy"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd")
    );

    public record ParsedPriceRow(
            LocalDate date,
            BigDecimal open,
            BigDecimal high,
            BigDecimal low,
            BigDecimal close,
            BigDecimal adjClose,
            BigDecimal analysisPrice,
            Long volume,
            boolean usedAdjClose
    ) {}

    public record ParseResult(
            List<ParsedPriceRow> rows,
            int skippedInvalidRows,
            int duplicateDateRows,
            String priceColumnUsed,
            List<String> warnings
    ) {}

    public ParseResult parse(InputStream inputStream) {
        if (inputStream == null) {
            throw new BusinessValidationException("CSV input stream is missing.");
        }

        List<String> warnings = new ArrayList<>();
        Map<LocalDate, ParsedPriceRow> byDate = new TreeMap<>();
        int skipped = 0;
        int duplicates = 0;
        int usedAdjCount = 0;
        int usedCloseCount = 0;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            reader.mark(4);
            int firstChar = reader.read();
            if (firstChar == -1) {
                throw new BusinessValidationException("The uploaded CSV file is empty.");
            }
            // Strip UTF-8 BOM if present
            if (firstChar != '\uFEFF') {
                reader.reset();
            }

            CSVFormat format = CSVFormat.DEFAULT.builder()
                    .setHeader()
                    .setSkipHeaderRecord(true)
                    .setIgnoreHeaderCase(true)
                    .setTrim(true)
                    .setIgnoreEmptyLines(true)
                    .build();

            try (CSVParser parser = format.parse(reader)) {
                Map<String, Integer> rawHeaders = parser.getHeaderMap();
                if (rawHeaders == null || rawHeaders.isEmpty()) {
                    throw new BusinessValidationException("CSV file is missing a header row.");
                }

                // Normalize header keys (lowercase, collapsed whitespace)
                Map<String, String> headerLookup = new HashMap<>();
                for (String h : rawHeaders.keySet()) {
                    String norm = normalizeHeader(h);
                    headerLookup.put(norm, h);
                }

                String dateHeader = headerLookup.get("date");
                String closeHeader = headerLookup.get("close");
                if (dateHeader == null) {
                    throw new BusinessValidationException("CSV file must include a 'Date' column.");
                }
                if (closeHeader == null) {
                    throw new BusinessValidationException("CSV file must include a 'Close' column.");
                }

                String openHeader = headerLookup.get("open");
                String highHeader = headerLookup.get("high");
                String lowHeader = headerLookup.get("low");
                String adjCloseHeader = headerLookup.get("adjclose");
                String volumeHeader = headerLookup.get("volume");

                long rowNum = 1;
                for (CSVRecord record : parser) {
                    rowNum++;
                    try {
                        String rawDate = safeGet(record, dateHeader);
                        String rawClose = safeGet(record, closeHeader);

                        if (isBlankOrNa(rawDate) || isBlankOrNa(rawClose)) {
                            skipped++;
                            continue;
                        }

                        LocalDate date = parseDate(rawDate);
                        BigDecimal close = parsePositiveDecimal(rawClose, "Close");
                        if (close == null) {
                            skipped++;
                            continue;
                        }

                        BigDecimal open = openHeader != null ? parseOptionalPositiveDecimal(safeGet(record, openHeader)) : null;
                        BigDecimal high = highHeader != null ? parseOptionalPositiveDecimal(safeGet(record, highHeader)) : null;
                        BigDecimal low = lowHeader != null ? parseOptionalPositiveDecimal(safeGet(record, lowHeader)) : null;
                        BigDecimal adjClose = adjCloseHeader != null ? parseOptionalPositiveDecimal(safeGet(record, adjCloseHeader)) : null;
                        Long volume = volumeHeader != null ? parseOptionalVolume(safeGet(record, volumeHeader)) : null;

                        boolean useAdj = adjClose != null && adjClose.compareTo(BigDecimal.ZERO) > 0;
                        BigDecimal analysisPrice = useAdj ? adjClose : close;
                        if (useAdj) {
                            usedAdjCount++;
                        } else {
                            usedCloseCount++;
                        }

                        // Basic OHLC sanity check (warn but don't fail if Adj Close shifted OHLC)
                        if (high != null && low != null && high.compareTo(low) < 0) {
                            BigDecimal tmp = high;
                            high = low;
                            low = tmp;
                            if (warnings.size() < 5) {
                                warnings.add("Row " + rowNum + " (" + date + "): High was lower than Low; values were swapped.");
                            }
                        }

                        ParsedPriceRow parsedRow = new ParsedPriceRow(
                                date, open, high, low, close, adjClose, analysisPrice, volume, useAdj
                        );

                        if (byDate.containsKey(date)) {
                            duplicates++;
                        }
                        // Latest valid occurrence wins for duplicate dates within the same CSV
                        byDate.put(date, parsedRow);
                    } catch (Exception rowEx) {
                        skipped++;
                        if (warnings.size() < 5) {
                            warnings.add("Skipped invalid row " + rowNum + ": " + rowEx.getMessage());
                        }
                    }
                }
            }
        } catch (BusinessValidationException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new BusinessValidationException("Unable to read CSV file: " + ex.getMessage());
        } catch (IllegalArgumentException ex) {
            throw new BusinessValidationException("Malformed CSV content: " + ex.getMessage());
        }

        if (byDate.isEmpty()) {
            throw new BusinessValidationException(
                    "No valid historical price rows were found in the CSV file. Ensure Date and Close columns contain valid values.");
        }

        if (skipped > 0) {
            warnings.add("Skipped " + skipped + " invalid or incomplete row(s).");
        }
        if (duplicates > 0) {
            warnings.add("Deduplicated " + duplicates + " duplicate date row(s) within the file.");
        }

        String primaryCol;
        if (usedAdjCount > 0 && usedCloseCount == 0) {
            primaryCol = "ADJ_CLOSE";
        } else if (usedAdjCount > 0) {
            primaryCol = "ADJ_CLOSE_FALLBACK_CLOSE";
        } else {
            primaryCol = "CLOSE";
        }

        return new ParseResult(new ArrayList<>(byDate.values()), skipped, duplicates, primaryCol, warnings);
    }

    private String normalizeHeader(String raw) {
        if (raw == null) return "";
        return raw.replace("\uFEFF", "")
                .trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }

    private String safeGet(CSVRecord record, String header) {
        if (header == null || !record.isMapped(header)) return null;
        return record.get(header);
    }

    private boolean isBlankOrNa(String s) {
        if (s == null) return true;
        String t = s.trim();
        return t.isEmpty() || t.equalsIgnoreCase("null") || t.equalsIgnoreCase("n/a")
                || t.equalsIgnoreCase("na") || t.equals("-") || t.equals(".");
    }

    private LocalDate parseDate(String raw) {
        String s = raw.trim();
        // Handle Yahoo timestamps like "2024-06-03 00:00:00"
        if (s.length() > 10 && s.charAt(10) == ' ') {
            s = s.substring(0, 10);
        } else if (s.length() > 10 && s.charAt(10) == 'T') {
            s = s.substring(0, 10);
        }
        for (DateTimeFormatter fmt : DATE_FORMATS) {
            try {
                return LocalDate.parse(s, fmt);
            } catch (DateTimeParseException ignored) {
                // try next format
            }
        }
        throw new IllegalArgumentException("Invalid date format '" + raw + "'");
    }

    private BigDecimal parsePositiveDecimal(String raw, String field) {
        String cleaned = raw.trim().replace(",", "").replace("$", "").replace("₹", "");
        BigDecimal value = new BigDecimal(cleaned);
        if (value.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(field + " must be positive");
        }
        return value;
    }

    private BigDecimal parseOptionalPositiveDecimal(String raw) {
        if (isBlankOrNa(raw)) return null;
        try {
            String cleaned = raw.trim().replace(",", "").replace("$", "").replace("₹", "");
            BigDecimal value = new BigDecimal(cleaned);
            return value.compareTo(BigDecimal.ZERO) > 0 ? value : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Long parseOptionalVolume(String raw) {
        if (isBlankOrNa(raw)) return null;
        try {
            String cleaned = raw.trim().replace(",", "");
            if (cleaned.contains(".")) {
                double d = Double.parseDouble(cleaned);
                return d >= 0 ? Math.round(d) : null;
            }
            long v = Long.parseLong(cleaned);
            return v >= 0 ? v : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
