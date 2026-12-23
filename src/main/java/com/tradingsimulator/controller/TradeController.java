package com.tradingsimulator.controller;

import com.tradingsimulator.dto.TradingDtos.PagedTradesDto;
import com.tradingsimulator.dto.TradingDtos.TradeDto;
import com.tradingsimulator.dto.TradingDtos.TradeOrderRequest;
import com.tradingsimulator.entity.TradeSide;
import com.tradingsimulator.portfolio.PortfolioService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/trades")
public class TradeController {

    private final PortfolioService portfolioService;

    public TradeController(PortfolioService portfolioService) {
        this.portfolioService = portfolioService;
    }

    @PostMapping("/buy")
    public ResponseEntity<TradeDto> buy(@Valid @RequestBody TradeOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(portfolioService.executeBuy(request));
    }

    @PostMapping("/sell")
    public ResponseEntity<TradeDto> sell(@Valid @RequestBody TradeOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(portfolioService.executeSell(request));
    }

    @GetMapping
    public PagedTradesDto listTrades(
            @RequestParam(required = false) Long stockId,
            @RequestParam(required = false) TradeSide side,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "tradeDate") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        return portfolioService.searchTrades(stockId, side, startDate, endDate, search, page, size, sortBy, sortDir);
    }

    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam(required = false) Long stockId,
            @RequestParam(required = false) TradeSide side,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        String csv = portfolioService.exportTradesCsv(stockId, side, startDate, endDate);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"trade-history.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
