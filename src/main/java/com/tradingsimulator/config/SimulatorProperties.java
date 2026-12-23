package com.tradingsimulator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

@ConfigurationProperties(prefix = "app.simulator")
public class SimulatorProperties {

    private BigDecimal defaultInitialCash = new BigDecimal("100000.00");
    private int defaultShortSma = 5;
    private int defaultLongSma = 20;
    private BigDecimal defaultFeePercent = new BigDecimal("0.10");
    private BigDecimal defaultSlippagePercent = new BigDecimal("0.05");
    private double defaultReturnThresholdPercent = 0.30;
    private double defaultTrainRatio = 0.70;
    private long maxCsvSizeBytes = 5L * 1024L * 1024L;
    private boolean seedDemoData = true;
    private String demoSymbol = "DEMO-SYNTH";
    private String demoCompanyName = "Synthetic Demo Tech Corp (Educational Demo Data)";
    private String demoCsvPath = "data/sample-stock-prices.csv";

    public BigDecimal getDefaultInitialCash() { return defaultInitialCash; }
    public void setDefaultInitialCash(BigDecimal defaultInitialCash) { this.defaultInitialCash = defaultInitialCash; }

    public int getDefaultShortSma() { return defaultShortSma; }
    public void setDefaultShortSma(int defaultShortSma) { this.defaultShortSma = defaultShortSma; }

    public int getDefaultLongSma() { return defaultLongSma; }
    public void setDefaultLongSma(int defaultLongSma) { this.defaultLongSma = defaultLongSma; }

    public BigDecimal getDefaultFeePercent() { return defaultFeePercent; }
    public void setDefaultFeePercent(BigDecimal defaultFeePercent) { this.defaultFeePercent = defaultFeePercent; }

    public BigDecimal getDefaultSlippagePercent() { return defaultSlippagePercent; }
    public void setDefaultSlippagePercent(BigDecimal defaultSlippagePercent) { this.defaultSlippagePercent = defaultSlippagePercent; }

    public double getDefaultReturnThresholdPercent() { return defaultReturnThresholdPercent; }
    public void setDefaultReturnThresholdPercent(double defaultReturnThresholdPercent) { this.defaultReturnThresholdPercent = defaultReturnThresholdPercent; }

    public double getDefaultTrainRatio() { return defaultTrainRatio; }
    public void setDefaultTrainRatio(double defaultTrainRatio) { this.defaultTrainRatio = defaultTrainRatio; }

    public long getMaxCsvSizeBytes() { return maxCsvSizeBytes; }
    public void setMaxCsvSizeBytes(long maxCsvSizeBytes) { this.maxCsvSizeBytes = maxCsvSizeBytes; }

    public boolean isSeedDemoData() { return seedDemoData; }
    public void setSeedDemoData(boolean seedDemoData) { this.seedDemoData = seedDemoData; }

    public String getDemoSymbol() { return demoSymbol; }
    public void setDemoSymbol(String demoSymbol) { this.demoSymbol = demoSymbol; }

    public String getDemoCompanyName() { return demoCompanyName; }
    public void setDemoCompanyName(String demoCompanyName) { this.demoCompanyName = demoCompanyName; }

    public String getDemoCsvPath() { return demoCsvPath; }
    public void setDemoCsvPath(String demoCsvPath) { this.demoCsvPath = demoCsvPath; }
}
