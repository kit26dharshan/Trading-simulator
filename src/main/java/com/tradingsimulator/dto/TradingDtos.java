package com.tradingsimulator.dto;

import com.tradingsimulator.entity.StrategyType;
import com.tradingsimulator.entity.TradeSide;
import com.tradingsimulator.entity.TradeSource;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class TradingDtos {
    private TradingDtos() {}

    public record TradeOrderRequest(
            @NotNull(message = "Stock ID is required")
            Long stockId,

            @NotNull(message = "Quantity is required")
            @Min(value = 1, message = "Quantity must be at least 1 share")
            Integer quantity,

            LocalDate tradeDate,

            @DecimalMin(value = "0.0", message = "Fee percent cannot be negative")
            @DecimalMax(value = "10.0", message = "Fee percent cannot exceed 10%")
            BigDecimal feePercent,

            @DecimalMin(value = "0.0", message = "Slippage percent cannot be negative")
            @DecimalMax(value = "10.0", message = "Slippage percent cannot exceed 10%")
            BigDecimal slippagePercent,

            LocalDate signalDate,
            Boolean fromSignal,
            String notes
    ) {}

    public record ResetPortfolioRequest(
            @NotNull(message = "Initial cash balance is required")
            @DecimalMin(value = "100.00", message = "Initial balance must be at least ₹100.00")
            @DecimalMax(value = "100000000.00", message = "Initial balance exceeds maximum allowed")
            BigDecimal initialCash,

            @DecimalMin(value = "0.0", message = "Fee percent cannot be negative")
            @DecimalMax(value = "10.0", message = "Fee percent cannot exceed 10%")
            BigDecimal defaultFeePercent,

            @DecimalMin(value = "0.0", message = "Slippage percent cannot be negative")
            @DecimalMax(value = "10.0", message = "Slippage percent cannot exceed 10%")
            BigDecimal defaultSlippagePercent
    ) {}

    public record SettingsUpdateRequest(
            @DecimalMin(value = "0.0", message = "Fee percent cannot be negative")
            @DecimalMax(value = "10.0", message = "Fee percent cannot exceed 10%")
            BigDecimal defaultFeePercent,

            @DecimalMin(value = "0.0", message = "Slippage percent cannot be negative")
            @DecimalMax(value = "10.0", message = "Slippage percent cannot exceed 10%")
            BigDecimal defaultSlippagePercent,

            @Min(value = 2, message = "Short SMA must be at least 2")
            @Max(value = 100, message = "Short SMA cannot exceed 100")
            Integer defaultShortSma,

            @Min(value = 3, message = "Long SMA must be at least 3")
            @Max(value = 250, message = "Long SMA cannot exceed 250")
            Integer defaultLongSma,

            @DecimalMin(value = "0.05", message = "Return threshold must be at least 0.05%")
            @DecimalMax(value = "10.0", message = "Return threshold cannot exceed 10%")
            Double defaultReturnThreshold
    ) {}

    public record HoldingDto(
            Long stockId,
            String symbol,
            String companyName,
            int quantity,
            BigDecimal averageCost,
            BigDecimal latestPrice,
            LocalDate latestPriceDate,
            BigDecimal marketValue,
            BigDecimal costBasis,
            BigDecimal unrealizedPnl,
            double unrealizedPnlPercent,
            BigDecimal realizedPnl
    ) {}

    public record PortfolioDto(
            Long id,
            String name,
            BigDecimal initialCash,
            BigDecimal cashBalance,
            BigDecimal holdingsValue,
            BigDecimal totalPortfolioValue,
            BigDecimal realizedPnl,
            BigDecimal unrealizedPnl,
            BigDecimal totalPnl,
            double totalReturnPercent,
            int totalTrades,
            int completedTrades,
            int winningTrades,
            double winRatePercent,
            BigDecimal defaultFeePercent,
            BigDecimal defaultSlippagePercent,
            int defaultShortSma,
            int defaultLongSma,
            double defaultReturnThreshold,
            List<HoldingDto> holdings,
            LocalDateTime updatedAt
    ) {}

    public record TradeDto(
            Long id,
            Long stockId,
            String symbol,
            TradeSide side,
            LocalDate tradeDate,
            int quantity,
            BigDecimal executionPrice,
            BigDecimal grossAmount,
            BigDecimal feeAmount,
            BigDecimal slippageAmount,
            BigDecimal totalAmount,
            BigDecimal realizedPnl,
            Double tradeReturnPercent,
            TradeSource source,
            LocalDate signalDate,
            String notes,
            LocalDateTime executedAt
    ) {}

    public record PagedTradesDto(
            List<TradeDto> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}

    public record SimulationRequest(
            @NotNull(message = "Stock ID is required")
            Long stockId,

            LocalDate startDate,
            LocalDate endDate,

            @Min(value = 2, message = "Short SMA must be at least 2")
            @Max(value = 100, message = "Short SMA cannot exceed 100")
            Integer shortSmaPeriod,

            @Min(value = 3, message = "Long SMA must be at least 3")
            @Max(value = 250, message = "Long SMA cannot exceed 250")
            Integer longSmaPeriod,

            @DecimalMin(value = "100.00", message = "Initial balance must be at least ₹100.00")
            BigDecimal initialBalance,

            @DecimalMin(value = "0.0", message = "Fee percent cannot be negative")
            @DecimalMax(value = "10.0", message = "Fee percent cannot exceed 10%")
            BigDecimal feePercent,

            @DecimalMin(value = "0.0", message = "Slippage percent cannot be negative")
            @DecimalMax(value = "10.0", message = "Slippage percent cannot exceed 10%")
            BigDecimal slippagePercent,

            @DecimalMin(value = "1.0", message = "Allocation must be at least 1%")
            @DecimalMax(value = "100.0", message = "Allocation cannot exceed 100%")
            BigDecimal allocationPercent,

            StrategyType strategyType,
            Double returnThresholdPercent,
            Double trainRatio
    ) {}

    public record EquityPointDto(
            LocalDate date,
            double portfolioValue,
            double cashBalance,
            double holdingsValue,
            double buyAndHoldValue,
            double closePrice,
            String signal,
            String tradeSide
    ) {}

    public record SimulationRunDto(
            Long id,
            Long stockId,
            String symbol,
            Long modelId,
            StrategyType strategyType,
            LocalDate startDate,
            LocalDate endDate,
            int shortSmaPeriod,
            int longSmaPeriod,
            BigDecimal initialBalance,
            BigDecimal endingValue,
            BigDecimal finalCash,
            int finalHoldingsQty,
            BigDecimal finalHoldingsValue,
            BigDecimal realizedPnl,
            BigDecimal unrealizedPnl,
            BigDecimal totalPnl,
            double totalReturnPercent,
            Double buyAndHoldReturnPercent,
            int buyCount,
            int sellCount,
            int completedTrades,
            int winningTrades,
            int losingTrades,
            double winRatePercent,
            double maxDrawdownPercent,
            double avgTradeReturnPercent,
            BigDecimal feePercent,
            BigDecimal slippagePercent,
            BigDecimal allocationPercent,
            String executionPriceBasis,
            String notes,
            List<EquityPointDto> equityCurve,
            List<TradeDto> trades,
            LocalDateTime createdAt
    ) {}

    public record PerformanceReportDto(
            BigDecimal initialBalance,
            BigDecimal currentPortfolioValue,
            BigDecimal cashBalance,
            BigDecimal holdingsValue,
            BigDecimal realizedPnl,
            BigDecimal unrealizedPnl,
            BigDecimal totalPnl,
            double totalReturnPercent,
            int totalTrades,
            int buyCount,
            int sellCount,
            int completedTrades,
            int winningTrades,
            int losingTrades,
            double winRatePercent,
            double maxDrawdownPercent,
            double avgTradeReturnPercent,
            int totalStocksLoaded,
            int totalSimulationsRun,
            Long latestSimulationId,
            List<EquityPointDto> equityCurve
    ) {}
}
