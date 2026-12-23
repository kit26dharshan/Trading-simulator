# Trading Signal Simulator Using Moving Averages and Decision Tree

An educational, full-stack Java Spring Boot stock-market trading signal simulator combining **Simple Moving Averages (SMA)** with an actual **Weka J48 Decision Tree (C4.5)** machine-learning classifier.

> **Educational Simulation Disclaimer:** This application is for educational and research purposes only. All trades use virtual money (default ₹100,000). It never executes real trades or connects to real brokerage accounts. Historical results and simulated backtests do not guarantee future performance.

---

## Key Features

- **Historical Stock Data Management**: Import Yahoo Finance CSV files (`Date, Open, High, Low, Close, Adj Close, Volume`) or minimal `Date, Close` CSVs with strict validation, duplicate-date handling, chronological sorting, and Adjusted Close preference.
- **Built-in Synthetic Demo Dataset**: Automatically seeds a clearly-labelled 420-row synthetic dataset (`DEMO-SYNTH`) on first launch so every chart, model, signal, and backtest works immediately.
- **Moving Average Engine**: Strictly causal Short-term SMA (default 5) and Long-term SMA (default 20), SMA difference, bullish/bearish/neutral trend, daily return, 5-day & 10-day momentum, Wilder's RSI(14), and volume ratio.
- **Weka J48 Decision Tree ML Module**: Genuine C4.5 decision tree (`weka-stable:3.8.6`) trained on a chronological 70/30 split with a **1-bar purge gap** to prevent boundary label leakage. Predicts next trading day's direction (`UP`, `DOWN`, `FLAT`) using a configurable return threshold.
- **Combined Signal Generator**:
  - `BUY`: Bullish MA trend + J48 predicts `UP`
  - `SELL`: Bearish MA trend + J48 predicts `DOWN`
  - `HOLD`: Disagreement, `FLAT` prediction, unavailable model, or insufficient history
- **Virtual Paper-Trading Simulator**: BigDecimal-safe execution, configurable transaction fee & slippage, weighted-average cost tracking, duplicate-signal guard, no negative cash, and no short selling.
- **Out-of-Sample Historical Backtesting**: Signals computed after bar `t` close are executed at bar `t+1` opening price (with close fallback disclosed if open is unavailable). Reports return %, buy-and-hold benchmark, win rate, max drawdown, realized/unrealized P/L, and trade ledger.
- **Persistent H2 Database**: File-based embedded storage (`./data/tradingsimulator.mv.db`) retains imported stocks, trained models, portfolio state, trades, and simulation runs across restarts.
- **Responsive Dashboard UI**: Single-application Spring Boot frontend using HTML5, CSS3, Bootstrap 5, and Chart.js (all vendored locally — works offline!).

---

## Technology Stack

| Layer | Technology |
|---|---|
| Backend | Java 21 LTS, Spring Boot 3.3.5, Spring Web, Spring Data JPA, Bean Validation |
| Machine Learning | Weka 3.8.6 (`weka.classifiers.trees.J48`) |
| CSV Parsing | Apache Commons CSV 1.11.0 |
| Database | H2 Database (persistent file-based storage) |
| Frontend | HTML5, CSS3, Vanilla JS, Bootstrap 5.3.3, Chart.js 4.4.4 |
| Build & Tests | Maven 3.9.9, JUnit 5, Spring Boot Test, MockMvc |

---

## Project Structure

```text
trading-signal-simulator/
├── pom.xml
├── README.md
├── .gitignore
├── src/main/java/com/tradingsimulator/
│   ├── TradingSimulatorApplication.java
│   ├── config/          # SimulatorProperties, DemoDataInitializer
│   ├── controller/      # 8 REST controllers (/api/*)
│   ├── dto/             # Java record DTOs
│   ├── entity/          # 9 JPA entities + domain enums
│   ├── exception/       # GlobalExceptionHandler & error response
│   ├── indicator/       # TechnicalIndicatorService (SMA, RSI, momentum)
│   ├── ml/              # DecisionTreeService (Weka J48)
│   ├── portfolio/       # PortfolioService (virtual ledger & CSV export)
│   ├── report/          # ReportService (KPI & equity curve aggregation)
│   ├── repository/      # 9 Spring Data JPA repositories
│   ├── signal/          # SignalGenerationService
│   ├── simulator/       # BacktestService (strict next-bar execution)
│   ├── stock/           # CsvStockParser, StockDataService
│   └── util/            # MoneyUtil, InputSanitizer
├── src/main/resources/
│   ├── application.yml
│   ├── data/sample-stock-prices.csv   # Clearly labelled synthetic demo data
│   └── static/
│       ├── index.html
│       ├── css/styles.css
│       ├── js/ (api.js, charts.js, app.js)
│       └── vendor/ (bootstrap, chart.js)
└── src/test/java/com/tradingsimulator/
    ├── stock/CsvStockParserTest.java
    ├── indicator/TechnicalIndicatorServiceTest.java
    ├── signal/SignalGenerationServiceTest.java
    ├── ml/DecisionTreeSplitTest.java
    └── simulator/TradingSimulatorIntegrationTest.java
```

---

## How the Decision Tree Works

1. **Feature Engineering (strictly at date `T`)**:
   - `shortSmaRatio` = `(Price / ShortSMA - 1) × 100`
   - `longSmaRatio` = `(Price / LongSMA - 1) × 100`
   - `smaDiffRatio` = `(ShortSMA - LongSMA) / LongSMA × 100`
   - `dailyReturnPct`, `momentum5Pct`, `momentum10Pct`, `rsi14`, and `volumeRatio` (when ≥ 80% of rows have volume).
2. **Label Creation (target only, never an input feature)**:
   - Next trading day return `r = (Close[T+1] - Close[T]) / Close[T] × 100`
   - `UP` if `r > threshold%` (default `0.30%`)
   - `DOWN` if `r < -threshold%`
   - `FLAT` otherwise (filters small market noise around zero so the tree focuses on meaningful moves)
3. **Leakage-Free Chronological Split**:
   - Default 70% earlier history for training, 30% later history for testing.
   - A **1-row purge gap** removes the final training row whose target depends on the first test date.
4. **Persistence**: The trained `J48` classifier object is serialized to H2 alongside its textual tree rules, confusion matrix, and out-of-sample predictions.

---

## Running the Application (Windows PowerShell)

### Prerequisites
- Java 21 LTS
- Maven 3.9+

*(If Java 21 / Maven were installed into `.tools` during setup, add them to your current PowerShell session:)*

```powershell
$env:JAVA_HOME = "C:\Users\SANTHOSH\.tools\jdk-21"
$env:PATH = "$env:JAVA_HOME\bin;C:\Users\SANTHOSH\.tools\apache-maven-3.9.9\bin;$env:PATH"
```

### Build & Run Tests

```powershell
cd c:\Users\SANTHOSH\trading-signal-simulator
mvn test
```

### Start the Application

```powershell
mvn spring-boot:run
```

Then open your browser to:
- **Dashboard:** `http://localhost:8080`
- **H2 Database Console:** `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:file:./data/tradingsimulator`, Username: `sa`, Password: *(empty)*)

---

## Importing Yahoo Finance Historical CSV Data

1. Go to Yahoo Finance, open any ticker (e.g., `RELIANCE.NS`, `TCS.NS`, `AAPL`), navigate to **Historical Data**, select a date range (at least 60–100+ trading days recommended for ML training), and download the CSV.
2. In the dashboard, open **Stock Data**.
3. Enter the stock symbol (e.g., `TCS.NS`) and company name.
4. Select the CSV file and click **Upload & Import CSV**.
5. Navigate to **Decision Tree Model** and click **Train Model**.
6. Inspect **Trading Signals**, execute paper trades in **Trading Simulator**, or run out-of-sample backtests in **Reports & Backtest**.

---

## REST API Overview

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/health` | Health check |
| GET | `/api/stocks` | List/search imported stocks |
| POST | `/api/stocks/import` | Multipart CSV import |
| POST | `/api/stocks/load-demo` | Reload synthetic demo CSV |
| GET | `/api/stocks/{id}/prices` | Filtered historical prices |
| GET | `/api/stocks/{id}/indicators` | SMA, RSI, Momentum, Volume Ratio |
| DELETE | `/api/stocks/{id}` | Delete stock and related records |
| POST | `/api/models/train/{stockId}` | Train & evaluate Weka J48 model |
| GET | `/api/models/{stockId}/status` | Latest model metadata & tree rules |
| GET | `/api/models/{stockId}/evaluation` | Accuracy, precision/recall/F1, confusion matrix |
| GET | `/api/models/{stockId}/predictions` | Chronological test actual vs predicted |
| GET | `/api/signals/{stockId}` | Full combined signal series |
| POST | `/api/signals/{stockId}/refresh` | Recalculate & persist signals |
| GET | `/api/signals/{stockId}/latest` | Latest signal for a stock |
| GET | `/api/portfolio` | Live virtual portfolio snapshot |
| POST | `/api/portfolio/reset` | Reset cash, holdings, and manual trades |
| PUT | `/api/portfolio/settings` | Save default SMA, fee, slippage & threshold |
| POST | `/api/trades/buy` | Execute virtual BUY |
| POST | `/api/trades/sell` | Execute virtual SELL |
| GET | `/api/trades` | Search, filter, sort, paginate trade history |
| GET | `/api/trades/export` | Download trade history as CSV |
| POST | `/api/simulations` | Run historical out-of-sample backtest |
| GET | `/api/simulations` | List saved simulation runs |
| GET | `/api/simulations/{id}` | Detailed backtest results & equity curve |
| GET | `/api/reports/performance` | Dashboard KPI summary |
| GET | `/api/reports/equity-curve` | Equity curve series |

---

## Known Limitations

- Educational single-user local simulator (no authentication / multi-user accounts).
- Historical daily bars only (no live streaming quotes or intraday order books).
- Backtesting uses whole-share quantities without dividends, corporate-action adjustments beyond Yahoo's `Adj Close`, or margin/short selling.
- Synthetic demo data is generated mathematically for demonstration and does not reflect real market behavior.

## Screenshots

- *Dashboard Overview* — `(placeholder)`
- *Decision Tree Model & Confusion Matrix* — `(placeholder)`
- *Backtesting Equity Curve* — `(placeholder)`
