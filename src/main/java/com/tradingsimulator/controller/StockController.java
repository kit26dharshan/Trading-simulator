package com.tradingsimulator.controller;

import com.tradingsimulator.config.SimulatorProperties;
import com.tradingsimulator.dto.IndicatorDtos.IndicatorSeriesDto;
import com.tradingsimulator.dto.StockDtos.StockImportResultDto;
import com.tradingsimulator.dto.StockDtos.StockPriceDto;
import com.tradingsimulator.dto.StockDtos.StockSummaryDto;
import com.tradingsimulator.exception.BusinessValidationException;
import com.tradingsimulator.indicator.TechnicalIndicatorService;
import com.tradingsimulator.stock.StockDataService;
import org.springframework.core.io.ClassPathResource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/stocks")
public class StockController {

    private final StockDataService stockDataService;
    private final TechnicalIndicatorService indicatorService;
    private final SimulatorProperties props;

    public StockController(StockDataService stockDataService,
                           TechnicalIndicatorService indicatorService,
                           SimulatorProperties props) {
        this.stockDataService = stockDataService;
        this.indicatorService = indicatorService;
        this.props = props;
    }

    @GetMapping
    public List<StockSummaryDto> listStocks(@RequestParam(required = false) String search) {
        return stockDataService.listStocks(search);
    }

    @GetMapping("/{id}")
    public StockSummaryDto getStock(@PathVariable Long id) {
        return stockDataService.getStockSummary(id);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<StockImportResultDto> importCsv(
            @RequestPart("file") MultipartFile file,
            @RequestParam("symbol") String symbol,
            @RequestParam(value = "companyName", required = false) String companyName,
            @RequestParam(value = "synthetic", defaultValue = "false") boolean synthetic) {
        StockImportResultDto result = stockDataService.importCsv(file, symbol, companyName, synthetic);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @PostMapping("/load-demo")
    public ResponseEntity<StockImportResultDto> loadDemoDataset() {
        ClassPathResource resource = new ClassPathResource(props.getDemoCsvPath());
        if (!resource.exists()) {
            throw new BusinessValidationException("Built-in synthetic demo dataset file was not found.");
        }
        try (InputStream is = resource.getInputStream()) {
            StockImportResultDto result = stockDataService.importFromStream(
                    is, props.getDemoSymbol(), props.getDemoCompanyName(), true, "SYNTHETIC_DEMO");
            return ResponseEntity.status(HttpStatus.CREATED).body(result);
        } catch (IOException ex) {
            throw new BusinessValidationException("Failed to load demo dataset: " + ex.getMessage());
        }
    }

    @GetMapping("/{id}/prices")
    public List<StockPriceDto> getPrices(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return stockDataService.getPrices(id, startDate, endDate);
    }

    @GetMapping("/{id}/indicators")
    public IndicatorSeriesDto getIndicators(
            @PathVariable Long id,
            @RequestParam(defaultValue = "5") int shortPeriod,
            @RequestParam(defaultValue = "20") int longPeriod,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return indicatorService.calculateForStock(id, shortPeriod, longPeriod, startDate, endDate);
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> deleteStock(@PathVariable Long id) {
        stockDataService.deleteStock(id);
        return Map.of("deleted", true, "id", id);
    }
}
