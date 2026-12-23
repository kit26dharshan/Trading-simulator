package com.tradingsimulator.stock;

import com.tradingsimulator.config.SimulatorProperties;
import com.tradingsimulator.dto.StockDtos.StockImportResultDto;
import com.tradingsimulator.dto.StockDtos.StockPriceDto;
import com.tradingsimulator.dto.StockDtos.StockSummaryDto;
import com.tradingsimulator.entity.StockInstrument;
import com.tradingsimulator.entity.StockPrice;
import com.tradingsimulator.exception.BusinessValidationException;
import com.tradingsimulator.exception.ResourceNotFoundException;
import com.tradingsimulator.repository.*;
import com.tradingsimulator.util.InputSanitizer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class StockDataService {

    private final StockInstrumentRepository stockRepo;
    private final StockPriceRepository priceRepo;
    private final TradingSignalRepository signalRepo;
    private final TradingModelRepository modelRepo;
    private final ModelEvaluationRepository evaluationRepo;
    private final PortfolioHoldingRepository holdingRepo;
    private final TradeRepository tradeRepo;
    private final SimulationRunRepository simRepo;
    private final CsvStockParser csvParser;
    private final SimulatorProperties props;

    public StockDataService(StockInstrumentRepository stockRepo,
                            StockPriceRepository priceRepo,
                            TradingSignalRepository signalRepo,
                            TradingModelRepository modelRepo,
                            ModelEvaluationRepository evaluationRepo,
                            PortfolioHoldingRepository holdingRepo,
                            TradeRepository tradeRepo,
                            SimulationRunRepository simRepo,
                            CsvStockParser csvParser,
                            SimulatorProperties props) {
        this.stockRepo = stockRepo;
        this.priceRepo = priceRepo;
        this.signalRepo = signalRepo;
        this.modelRepo = modelRepo;
        this.evaluationRepo = evaluationRepo;
        this.holdingRepo = holdingRepo;
        this.tradeRepo = tradeRepo;
        this.simRepo = simRepo;
        this.csvParser = csvParser;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public List<StockSummaryDto> listStocks(String search) {
        List<StockInstrument> all = stockRepo.findAllByOrderBySymbolAsc();
        String q = (search == null || search.isBlank()) ? null : search.trim().toLowerCase(Locale.ROOT);
        return all.stream()
                .filter(s -> q == null
                        || s.getSymbol().toLowerCase(Locale.ROOT).contains(q)
                        || s.getCompanyName().toLowerCase(Locale.ROOT).contains(q))
                .map(this::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public StockSummaryDto getStockSummary(Long stockId) {
        return toSummary(requireStock(stockId));
    }

    @Transactional(readOnly = true)
    public StockInstrument requireStock(Long stockId) {
        if (stockId == null) {
            throw new BusinessValidationException("Please select a stock.");
        }
        return stockRepo.findById(stockId)
                .orElseThrow(() -> new ResourceNotFoundException("Stock not found with ID: " + stockId));
    }

    @Transactional(readOnly = true)
    public List<StockPriceDto> getPrices(Long stockId, LocalDate startDate, LocalDate endDate) {
        requireStock(stockId);
        List<StockPrice> prices = fetchPriceEntities(stockId, startDate, endDate);
        return prices.stream()
                .map(p -> new StockPriceDto(
                        p.getId(),
                        p.getPriceDate(),
                        p.getOpenPrice(),
                        p.getHighPrice(),
                        p.getLowPrice(),
                        p.getClosePrice(),
                        p.getAdjClosePrice(),
                        p.getAnalysisPrice(),
                        p.getVolume()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StockPrice> fetchPriceEntities(Long stockId, LocalDate startDate, LocalDate endDate) {
        if (startDate != null && endDate != null) {
            if (startDate.isAfter(endDate)) {
                throw new BusinessValidationException("Start date cannot be after end date.");
            }
            return priceRepo.findByStockIdAndPriceDateBetweenOrderByPriceDateAsc(stockId, startDate, endDate);
        }
        List<StockPrice> all = priceRepo.findByStockIdOrderByPriceDateAsc(stockId);
        if (startDate == null && endDate == null) return all;
        return all.stream()
                .filter(p -> (startDate == null || !p.getPriceDate().isBefore(startDate))
                        && (endDate == null || !p.getPriceDate().isAfter(endDate)))
                .toList();
    }

    @Transactional
    public StockImportResultDto importCsv(MultipartFile file, String rawSymbol, String rawCompanyName, boolean synthetic) {
        if (file == null || file.isEmpty()) {
            throw new BusinessValidationException("Please select a CSV file to upload.");
        }
        if (file.getSize() > props.getMaxCsvSizeBytes()) {
            throw new BusinessValidationException("CSV file exceeds maximum allowed size of "
                    + (props.getMaxCsvSizeBytes() / (1024 * 1024)) + " MB.");
        }
        String origName = file.getOriginalFilename();
        if (origName != null && !origName.toLowerCase(Locale.ROOT).endsWith(".csv")
                && !origName.toLowerCase(Locale.ROOT).endsWith(".txt")) {
            throw new BusinessValidationException("Only .csv files are accepted.");
        }
        try (InputStream is = file.getInputStream()) {
            return importFromStream(is, rawSymbol, rawCompanyName, synthetic,
                    synthetic ? "SYNTHETIC_DEMO" : "CSV_UPLOAD");
        } catch (IOException ex) {
            throw new BusinessValidationException("Failed to read uploaded CSV file: " + ex.getMessage());
        }
    }

    @Transactional
    public StockImportResultDto importFromStream(InputStream inputStream,
                                                 String rawSymbol,
                                                 String rawCompanyName,
                                                 boolean synthetic,
                                                 String sourceType) {
        String symbol = InputSanitizer.sanitizeSymbol(rawSymbol);
        String companyName = InputSanitizer.sanitizeText(rawCompanyName, 150, symbol);

        CsvStockParser.ParseResult parsed = csvParser.parse(inputStream);

        StockInstrument stock = stockRepo.findBySymbolIgnoreCase(symbol).orElseGet(() -> {
            StockInstrument s = new StockInstrument();
            s.setSymbol(symbol);
            return s;
        });
        stock.setCompanyName(companyName);
        stock.setSynthetic(synthetic);
        stock.setSourceType(sourceType);
        stock.setPriceColumnUsed(parsed.priceColumnUsed());
        stock = stockRepo.save(stock);

        // Load existing dates for upsert / duplicate prevention
        List<StockPrice> existingList = priceRepo.findByStockIdOrderByPriceDateAsc(stock.getId());
        Map<LocalDate, StockPrice> existingByDate = new HashMap<>(existingList.size() * 2 + 1);
        for (StockPrice ep : existingList) {
            existingByDate.put(ep.getPriceDate(), ep);
        }

        int inserted = 0;
        int updated = 0;
        List<StockPrice> toSave = new ArrayList<>(parsed.rows().size());
        for (CsvStockParser.ParsedPriceRow row : parsed.rows()) {
            StockPrice entity = existingByDate.get(row.date());
            if (entity == null) {
                entity = new StockPrice();
                entity.setStock(stock);
                entity.setPriceDate(row.date());
                inserted++;
            } else {
                updated++;
            }
            entity.setOpenPrice(row.open());
            entity.setHighPrice(row.high());
            entity.setLowPrice(row.low());
            entity.setClosePrice(row.close());
            entity.setAdjClosePrice(row.adjClose());
            entity.setAnalysisPrice(row.analysisPrice());
            entity.setVolume(row.volume());
            toSave.add(entity);
        }
        priceRepo.saveAll(toSave);

        // Refresh metadata strictly from persisted records
        List<StockPrice> refreshed = priceRepo.findByStockIdOrderByPriceDateAsc(stock.getId());
        stock.setRecordCount(refreshed.size());
        if (!refreshed.isEmpty()) {
            stock.setEarliestDate(refreshed.get(0).getPriceDate());
            stock.setLatestDate(refreshed.get(refreshed.size() - 1).getPriceDate());
        }
        stock = stockRepo.save(stock);

        // Clear stale signals since underlying prices changed
        signalRepo.deleteByStockId(stock.getId());

        return new StockImportResultDto(
                toSummary(stock),
                parsed.rows().size(),
                inserted,
                updated,
                parsed.skippedInvalidRows(),
                parsed.duplicateDateRows(),
                parsed.warnings()
        );
    }

    @Transactional
    public void deleteStock(Long stockId) {
        StockInstrument stock = requireStock(stockId);
        // Cascade manually in FK-safe order
        signalRepo.deleteByStockId(stockId);
        tradeRepo.deleteByStockId(stockId);
        simRepo.deleteByStockId(stockId);
        evaluationRepo.deleteByStockId(stockId);
        modelRepo.deleteByStockId(stockId);
        holdingRepo.deleteByStockId(stockId);
        priceRepo.deleteByStockId(stockId);
        stockRepo.delete(stock);
    }

    private StockSummaryDto toSummary(StockInstrument s) {
        BigDecimal latestPrice = priceRepo.findTopByStockIdOrderByPriceDateDesc(s.getId())
                .map(StockPrice::getAnalysisPrice)
                .orElse(null);
        return new StockSummaryDto(
                s.getId(),
                s.getSymbol(),
                s.getCompanyName(),
                s.isSynthetic(),
                s.getSourceType(),
                s.getPriceColumnUsed(),
                s.getRecordCount(),
                s.getEarliestDate(),
                s.getLatestDate(),
                latestPrice,
                s.getUpdatedAt()
        );
    }
}
