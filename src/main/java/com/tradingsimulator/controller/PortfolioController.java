package com.tradingsimulator.controller;

import com.tradingsimulator.dto.TradingDtos.PortfolioDto;
import com.tradingsimulator.dto.TradingDtos.ResetPortfolioRequest;
import com.tradingsimulator.dto.TradingDtos.SettingsUpdateRequest;
import com.tradingsimulator.portfolio.PortfolioService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/portfolio")
public class PortfolioController {

    private final PortfolioService portfolioService;

    public PortfolioController(PortfolioService portfolioService) {
        this.portfolioService = portfolioService;
    }

    @GetMapping
    public PortfolioDto getPortfolio() {
        return portfolioService.getPortfolioSnapshot();
    }

    @PostMapping("/reset")
    public PortfolioDto resetPortfolio(@Valid @RequestBody ResetPortfolioRequest request) {
        return portfolioService.resetPortfolio(request);
    }

    @PutMapping("/settings")
    public PortfolioDto updateSettings(@Valid @RequestBody SettingsUpdateRequest request) {
        return portfolioService.updateSettings(request);
    }
}
