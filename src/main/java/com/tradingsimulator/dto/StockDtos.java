package com.tradingsimulator.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class StockDtos {
    private StockDtos() {}

    public record StockSummaryDto(
            Long id,
            String symbol,
            String companyName,
            boolean synthetic,
            String sourceType,
            String priceColumnUsed,
            int recordCount,
            LocalDate earliestDate,
            LocalDate latestDate,
            BigDecimal latestPrice,
            LocalDateTime updatedAt
    ) {}

    public record StockImportResultDto(
            StockSummaryDto stock,
            int totalParsedRows,
            int insertedRows,
            int updatedRows,
            int skippedInvalidRows,
            int duplicateDateRows,
            List<String> warnings
    ) {}

    public record StockPriceDto(
            Long id,
            LocalDate date,
            BigDecimal open,
            BigDecimal high,
            BigDecimal low,
            BigDecimal close,
            BigDecimal adjClose,
            BigDecimal analysisPrice,
            Long volume
    ) {}
}
