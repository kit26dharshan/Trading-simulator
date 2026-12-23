package com.tradingsimulator.controller;

import com.tradingsimulator.dto.TradingDtos.EquityPointDto;
import com.tradingsimulator.dto.TradingDtos.PerformanceReportDto;
import com.tradingsimulator.report.ReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/performance")
    public PerformanceReportDto performance(@RequestParam(required = false) Long stockId) {
        return reportService.getPerformanceReport(stockId);
    }

    @GetMapping("/equity-curve")
    public List<EquityPointDto> equityCurve(
            @RequestParam(required = false) Long stockId,
            @RequestParam(required = false) Long simulationId) {
        return reportService.getEquityCurve(stockId, simulationId);
    }
}
