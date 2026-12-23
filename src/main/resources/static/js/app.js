// Trading Signal Simulator Frontend Controller
const App = (() => {
    const state = {
        page: 'dashboard',
        stocks: [],
        selectedStockId: null,
        portfolio: null,
        latestSignal: null,
        pendingDeleteStockId: null,
        histPage: 0,
        histPageSize: 15,
        resetModal: null,
        deleteModal: null
    };

    const pageTitles = {
        dashboard: 'Dashboard',
        stocks: 'Stock Data Management',
        signals: 'Trading Signals',
        model: 'Decision Tree Model (Weka J48)',
        simulator: 'Virtual Trading Simulator',
        portfolio: 'Portfolio Overview',
        history: 'Trade History Ledger',
        reports: 'Backtesting & Reports',
        settings: 'Settings'
    };

    async function init() {
        state.resetModal = new bootstrap.Modal(document.getElementById('resetPortfolioModal'));
        state.deleteModal = new bootstrap.Modal(document.getElementById('deleteStockModal'));
        bindEvents();
        await checkHealth();
        await loadStocksAndPortfolio();
        await loadCurrentPage();
    }

    async function checkHealth() {
        try {
            await API.get('/api/health');
            document.getElementById('backendStatusDot').classList.remove('offline');
            document.getElementById('backendStatusText').textContent = 'Connected';
        } catch {
            document.getElementById('backendStatusDot').classList.add('offline');
            document.getElementById('backendStatusText').textContent = 'Offline';
        }
    }

    async function loadStocksAndPortfolio() {
        try {
            const [stocks, portfolio] = await Promise.all([
                API.get('/api/stocks'),
                API.get('/api/portfolio')
            ]);
            state.stocks = stocks || [];
            state.portfolio = portfolio;

            if (state.stocks.length > 0) {
                const exists = state.stocks.some(s => s.id === state.selectedStockId);
                if (!exists) state.selectedStockId = state.stocks[0].id;
            } else {
                state.selectedStockId = null;
            }

            syncStockSelectors();
            syncDefaultInputsFromPortfolio();
            updateTopbarBadge();
        } catch (err) {
            showToast(err.message || 'Failed to load initial data.', 'error');
        }
    }

    function syncStockSelectors() {
        const globalSel = document.getElementById('globalStockSelect');
        const histSel = document.getElementById('histStockFilter');

        if (state.stocks.length === 0) {
            globalSel.innerHTML = '<option value="">No stocks imported</option>';
        } else {
            globalSel.innerHTML = state.stocks.map(s =>
                `<option value="${s.id}" ${s.id === state.selectedStockId ? 'selected' : ''}>${Fmt.escapeHtml(s.symbol)}${s.synthetic ? ' (Demo)' : ''}</option>`
            ).join('');
        }

        const prevHistVal = histSel.value;
        histSel.innerHTML = '<option value="">All Stocks</option>' + state.stocks.map(s =>
            `<option value="${s.id}" ${String(s.id) === prevHistVal ? 'selected' : ''}>${Fmt.escapeHtml(s.symbol)}</option>`
        ).join('');
    }

    function syncDefaultInputsFromPortfolio() {
        if (!state.portfolio) return;
        const p = state.portfolio;
        const setVal = (id, val) => { const el = document.getElementById(id); if (el) el.value = val; };
        setVal('setShortSma', p.defaultShortSma);
        setVal('setLongSma', p.defaultLongSma);
        setVal('setFeePct', Number(p.defaultFeePercent).toFixed(2));
        setVal('setSlipPct', Number(p.defaultSlippagePercent).toFixed(2));
        setVal('setThreshold', Number(p.defaultReturnThreshold).toFixed(2));
        setVal('simFeePct', Number(p.defaultFeePercent).toFixed(2));
        setVal('simSlipPct', Number(p.defaultSlippagePercent).toFixed(2));
    }

    function selectedStock() {
        return state.stocks.find(s => s.id === state.selectedStockId) || null;
    }

    function updateTopbarBadge() {
        const badge = document.getElementById('dataStatusBadge');
        const st = selectedStock();
        if (!st) {
            badge.className = 'badge-synthetic d-none d-sm-inline-flex';
            badge.textContent = 'No Dataset';
            return;
        }
        if (st.synthetic) {
            badge.className = 'badge-synthetic d-none d-sm-inline-flex';
            badge.textContent = `Synthetic Demo (${st.recordCount} rows)`;
        } else {
            badge.className = 'badge-realcsv d-none d-sm-inline-flex';
            badge.textContent = `CSV Data (${st.recordCount} rows)`;
        }
    }

    function navigate(page) {
        if (!pageTitles[page]) return;
        state.page = page;
        document.querySelectorAll('.page-section').forEach(sec => sec.classList.remove('active'));
        document.getElementById(`page-${page}`).classList.add('active');
        document.querySelectorAll('.sidebar-link').forEach(btn => {
            btn.classList.toggle('active', btn.dataset.page === page);
        });
        document.getElementById('topbarPageTitle').textContent = pageTitles[page];
        closeMobileSidebar();
        loadCurrentPage();
    }

    function closeMobileSidebar() {
        document.getElementById('sidebar').classList.remove('open');
        document.getElementById('sidebarBackdrop').classList.remove('open');
    }

    async function loadCurrentPage() {
        switch (state.page) {
            case 'dashboard': return loadDashboard();
            case 'stocks': return loadStocksPage();
            case 'signals': return loadSignalsPage(false);
            case 'model': return loadModelPage();
            case 'simulator': return loadSimulatorPage();
            case 'portfolio': return loadPortfolioPage();
            case 'history': return loadHistoryPage();
            case 'reports': return loadReportsPage();
            case 'settings': return loadStocksAndPortfolio();
        }
    }

    // ---------- 1. DASHBOARD ----------
    async function loadDashboard() {
        const st = selectedStock();
        try {
            const report = await API.get('/api/reports/performance' + API.buildQuery({ stockId: st ? st.id : null }));
            document.getElementById('kpiInitialBalance').textContent = Fmt.inr(report.initialBalance);
            document.getElementById('kpiPortfolioValue').textContent = Fmt.inr(report.currentPortfolioValue);
            const retEl = document.getElementById('kpiPortfolioReturn');
            retEl.textContent = `${Fmt.pct(report.totalReturnPercent, true)} return`;
            retEl.className = `kpi-meta tabular-nums fw-semibold ${Fmt.pnlClass(report.totalReturnPercent)}`;

            document.getElementById('kpiAvailableCash').textContent = Fmt.inr(report.cashBalance);
            document.getElementById('kpiHoldingsValue').textContent = `Holdings: ${Fmt.inr(report.holdingsValue)}`;

            const pnlEl = document.getElementById('kpiTotalPnl');
            pnlEl.textContent = Fmt.inr(report.totalPnl);
            pnlEl.className = `kpi-value tabular-nums ${Fmt.pnlClass(report.totalPnl)}`;
            document.getElementById('kpiPnlBreakdown').textContent =
                `R: ${Fmt.inr(report.realizedPnl)} | U: ${Fmt.inr(report.unrealizedPnl)}`;

            document.getElementById('kpiTotalTrades').textContent = Fmt.int(report.totalTrades);
            document.getElementById('kpiBuySellSplit').textContent = `${report.buyCount} BUY / ${report.sellCount} SELL`;
            document.getElementById('kpiWinRate').textContent = Fmt.pct(report.winRatePercent);
            document.getElementById('kpiCompletedTrades').textContent = `${report.completedTrades} closed (${report.winningTrades}W)`;

            Charts.renderPnlBar('dashPnlChart', [
                { label: 'Realized P/L', value: report.realizedPnl },
                { label: 'Unrealized P/L', value: report.unrealizedPnl },
                { label: 'Total P/L', value: report.totalPnl }
            ]);

            if (report.equityCurve && report.equityCurve.length > 0) {
                Charts.renderEquityCurve('dashEquityChart', report.equityCurve, true);
            } else {
                Charts.destroy('dashEquityChart');
            }
        } catch (err) {
            showToast(err.message, 'error');
        }

        if (!st) {
            document.getElementById('dashSignalBadge').className = 'signal-badge badge-hold';
            document.getElementById('dashSignalBadge').textContent = 'NO DATA';
            document.getElementById('dashSignalMeta').textContent = 'Import a CSV in Stock Data';
            document.getElementById('dashSignalExplanation').textContent = 'No stock dataset is currently loaded.';
            document.getElementById('dashModelSummary').innerHTML = '<div class="empty-state py-3">Import a CSV dataset to train a J48 Decision Tree.</div>';
            Charts.destroy('dashPriceChart');
            return;
        }

        const shortP = state.portfolio ? state.portfolio.defaultShortSma : 5;
        const longP = state.portfolio ? state.portfolio.defaultLongSma : 20;
        document.getElementById('dashPriceChartSub').textContent =
            `${st.symbol} • SMA(${shortP}) & SMA(${longP}) with BUY/SELL markers${st.synthetic ? ' • Synthetic Demo Data' : ''}`;

        try {
            const [indSeries, sigSeries, modelStatus] = await Promise.all([
                API.get(`/api/stocks/${st.id}/indicators?shortPeriod=${shortP}&longPeriod=${longP}`),
                API.get(`/api/signals/${st.id}?shortPeriod=${shortP}&longPeriod=${longP}&persist=false`),
                API.get(`/api/models/${st.id}/status`)
            ]);

            if (indSeries.points && indSeries.points.length > 0) {
                Charts.renderPriceAndSignals('dashPriceChart', indSeries.points, sigSeries.signals || [], shortP, longP);
            } else {
                Charts.destroy('dashPriceChart');
            }

            if (sigSeries.latestSignal) {
                const ls = sigSeries.latestSignal;
                state.latestSignal = ls;
                document.getElementById('dashSignalBadge').className = `signal-badge badge-${ls.finalSignal.toLowerCase()}`;
                document.getElementById('dashSignalBadge').textContent = ls.finalSignal;
                document.getElementById('dashSignalMeta').textContent = `${ls.symbol} • ${ls.date} • ${Fmt.inr(ls.analysisPrice)}`;
                document.getElementById('dashSignalExplanation').textContent = ls.explanation;
            }

            const msBox = document.getElementById('dashModelSummary');
            if (!modelStatus || modelStatus.trained === false) {
                msBox.innerHTML = `<p class="mb-2">No J48 model trained yet for <strong>${Fmt.escapeHtml(st.symbol)}</strong>.</p>
                    <button class="btn btn-sm btn-primary" onclick="App.navigate('model')">Train Model Now</button>`;
            } else {
                msBox.innerHTML = `
                    <div class="d-flex justify-content-between py-2 border-bottom"><span>Algorithm</span><strong>Weka ${Fmt.escapeHtml(modelStatus.algorithm)}</strong></div>
                    <div class="d-flex justify-content-between py-2 border-bottom"><span>Status</span><span class="signal-badge ${modelStatus.status === 'TRAINED' ? 'badge-buy' : 'badge-hold'}">${Fmt.escapeHtml(modelStatus.status)}</span></div>
                    <div class="d-flex justify-content-between py-2 border-bottom"><span>Test Accuracy</span><strong class="text-primary tabular-nums">${modelStatus.accuracy !== null && modelStatus.accuracy !== undefined ? Fmt.pct(modelStatus.accuracy) : '—'}</strong></div>
                    <div class="d-flex justify-content-between py-2 border-bottom"><span>Train / Test Rows</span><strong class="tabular-nums">${modelStatus.trainingCount} / ${modelStatus.testingCount}</strong></div>
                    <div class="d-flex justify-content-between py-2 border-bottom"><span>Tree Nodes / Leaves</span><strong class="tabular-nums">${modelStatus.treeNodes ?? '—'} / ${modelStatus.treeLeaves ?? '—'}</strong></div>
                    <div class="d-flex justify-content-between py-2"><span>Test Period</span><strong class="tabular-nums small">${modelStatus.testStartDate || '—'} → ${modelStatus.testEndDate || '—'}</strong></div>
                    <div class="mt-2 small text-muted">${Fmt.escapeHtml(modelStatus.notes || '')}</div>
                `;
            }
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    // ---------- 2. STOCK DATA ----------
    async function loadStocksPage() {
        const search = document.getElementById('stockSearchInput').value.trim();
        try {
            const list = await API.get('/api/stocks' + API.buildQuery({ search }));
            const tbody = document.getElementById('stocksTableBody');
            if (!list || list.length === 0) {
                tbody.innerHTML = '<tr><td colspan="7" class="text-center text-muted py-4">No stocks found. Upload a Yahoo Finance CSV or load the demo dataset.</td></tr>';
            } else {
                tbody.innerHTML = list.map(s => `
                    <tr class="${s.id === state.selectedStockId ? 'table-primary' : ''}">
                        <td><strong>${Fmt.escapeHtml(s.symbol)}</strong></td>
                        <td>${Fmt.escapeHtml(s.companyName)}</td>
                        <td>${s.synthetic ? '<span class="badge-synthetic">Synthetic Demo</span>' : '<span class="badge-realcsv">CSV Upload</span>'}</td>
                        <td class="text-end tabular-nums">${Fmt.int(s.recordCount)}</td>
                        <td class="small tabular-nums">${s.earliestDate || '—'} to ${s.latestDate || '—'}</td>
                        <td class="text-end tabular-nums fw-semibold">${Fmt.inr(s.latestPrice)}</td>
                        <td class="text-end text-nowrap">
                            <button class="btn btn-outline-primary btn-sm py-0 px-2" onclick="App.selectStock(${s.id})">Select</button>
                            <button class="btn btn-outline-danger btn-sm py-0 px-2 ms-1" onclick="App.askDeleteStock(${s.id}, '${Fmt.escapeHtml(s.symbol)}')">Delete</button>
                        </td>
                    </tr>
                `).join('');
            }
            await loadPricesTable();
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    async function loadPricesTable() {
        const st = selectedStock();
        const tbody = document.getElementById('pricesTableBody');
        if (!st) {
            tbody.innerHTML = '<tr><td colspan="8" class="text-center text-muted py-4">Select a stock dataset to view prices.</td></tr>';
            return;
        }
        const startDate = document.getElementById('priceStartDate').value;
        const endDate = document.getElementById('priceEndDate').value;
        document.getElementById('pricesTableSub').textContent =
            `${st.symbol} • Primary analysis column: ${st.priceColumnUsed}${st.synthetic ? ' • Synthetic Demo Data' : ''}`;
        try {
            const rows = await API.get(`/api/stocks/${st.id}/prices` + API.buildQuery({ startDate, endDate }));
            if (!rows || rows.length === 0) {
                tbody.innerHTML = '<tr><td colspan="8" class="text-center text-muted py-4">No price records in the selected date range.</td></tr>';
                return;
            }
            const newestFirst = [...rows].reverse();
            tbody.innerHTML = newestFirst.map(r => `
                <tr>
                    <td class="tabular-nums">${r.date}</td>
                    <td class="text-end tabular-nums">${Fmt.num(r.open)}</td>
                    <td class="text-end tabular-nums">${Fmt.num(r.high)}</td>
                    <td class="text-end tabular-nums">${Fmt.num(r.low)}</td>
                    <td class="text-end tabular-nums">${Fmt.num(r.close)}</td>
                    <td class="text-end tabular-nums">${Fmt.num(r.adjClose)}</td>
                    <td class="text-end tabular-nums fw-semibold">${Fmt.num(r.analysisPrice)}</td>
                    <td class="text-end tabular-nums">${Fmt.int(r.volume)}</td>
                </tr>
            `).join('');
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    async function handleCsvImport(e) {
        e.preventDefault();
        const fileInput = document.getElementById('importFile');
        if (!fileInput.files || fileInput.files.length === 0) {
            showToast('Please select a CSV file.', 'warning');
            return;
        }
        const formData = new FormData();
        formData.append('file', fileInput.files[0]);
        formData.append('symbol', document.getElementById('importSymbol').value.trim());
        formData.append('companyName', document.getElementById('importCompany').value.trim());
        formData.append('synthetic', document.getElementById('importSynthetic').checked ? 'true' : 'false');

        try {
            const res = await API.post('/api/stocks/import', formData);
            state.selectedStockId = res.stock.id;
            const warns = (res.warnings || []).map(w => `<li>${Fmt.escapeHtml(w)}</li>`).join('');
            document.getElementById('importResultBox').innerHTML = `
                <div class="alert alert-success py-2 px-3 small mb-0">
                    <strong>Imported ${Fmt.escapeHtml(res.stock.symbol)}:</strong>
                    ${res.insertedRows} inserted, ${res.updatedRows} updated, ${res.skippedInvalidRows} skipped, ${res.duplicateDateRows} duplicate dates handled.
                    ${warns ? `<ul class="mb-0 mt-1">${warns}</ul>` : ''}
                </div>`;
            showToast(`Imported ${res.stock.symbol} (${res.totalParsedRows} valid rows).`, 'success');
            document.getElementById('csvImportForm').reset();
            await loadStocksAndPortfolio();
            await loadStocksPage();
        } catch (err) {
            document.getElementById('importResultBox').innerHTML =
                `<div class="alert alert-danger py-2 px-3 small mb-0">${Fmt.escapeHtml(err.message)}</div>`;
            showToast(err.message, 'error');
        }
    }

    // ---------- 3. TRADING SIGNALS ----------
    async function loadSignalsPage(persist = false) {
        const st = selectedStock();
        if (!st) {
            document.getElementById('signalsTableBody').innerHTML =
                '<tr><td colspan="10" class="text-center text-muted py-4">Import or select a stock first.</td></tr>';
            Charts.destroy('signalsChart');
            return;
        }
        const shortP = Number(document.getElementById('sigShortSma').value) || 5;
        const longP = Number(document.getElementById('sigLongSma').value) || 20;
        const typeFilter = document.getElementById('sigTypeFilter').value;

        try {
            const url = persist
                ? `/api/signals/${st.id}/refresh?shortPeriod=${shortP}&longPeriod=${longP}`
                : `/api/signals/${st.id}?shortPeriod=${shortP}&longPeriod=${longP}&persist=true`;
            const [sigSeries, indSeries] = await Promise.all([
                persist ? API.post(url) : API.get(url),
                API.get(`/api/stocks/${st.id}/indicators?shortPeriod=${shortP}&longPeriod=${longP}`)
            ]);

            document.getElementById('sigBuyCount').textContent = Fmt.int(sigSeries.buyCount);
            document.getElementById('sigSellCount').textContent = Fmt.int(sigSeries.sellCount);
            document.getElementById('sigHoldCount').textContent = Fmt.int(sigSeries.holdCount);
            document.getElementById('sigModelBadge').textContent = sigSeries.modelStatus;

            Charts.renderPriceAndSignals('signalsChart', indSeries.points || [], sigSeries.signals || [], shortP, longP);

            const filtered = (sigSeries.signals || [])
                .filter(s => !typeFilter || s.finalSignal === typeFilter)
                .reverse();

            const tbody = document.getElementById('signalsTableBody');
            if (filtered.length === 0) {
                tbody.innerHTML = '<tr><td colspan="10" class="text-center text-muted py-4">No matching signals found.</td></tr>';
            } else {
                tbody.innerHTML = filtered.slice(0, 250).map(s => `
                    <tr>
                        <td class="tabular-nums text-nowrap">${s.date}</td>
                        <td class="text-end tabular-nums">${Fmt.num(s.analysisPrice)}</td>
                        <td class="text-end tabular-nums">${Fmt.num(s.shortSma)}</td>
                        <td class="text-end tabular-nums">${Fmt.num(s.longSma)}</td>
                        <td class="text-end tabular-nums ${Fmt.pnlClass(s.smaDifference)}">${Fmt.num(s.smaDifference)}</td>
                        <td>${Fmt.signalBadge(s.maTrend)}</td>
                        <td>${Fmt.signalBadge(s.mlPrediction)}${s.mlConfidence !== null && s.mlConfidence !== undefined ? ` <span class="small text-muted">${Math.round(s.mlConfidence * 100)}%</span>` : ''}</td>
                        <td>${Fmt.signalBadge(s.finalSignal)}</td>
                        <td>${s.outOfSample ? '<span class="badge bg-info-subtle text-info-emphasis">OOS</span>' : '<span class="badge bg-light text-muted">Train/All</span>'}</td>
                        <td class="small text-secondary" style="min-width:240px;">${Fmt.escapeHtml(s.explanation)}</td>
                    </tr>
                `).join('');
            }
            if (persist) showToast(`Refreshed ${sigSeries.signals.length} signals for ${st.symbol}.`, 'success');
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    // ---------- 4. DECISION TREE MODEL ----------
    async function loadModelPage() {
        const st = selectedStock();
        const cmBox = document.getElementById('confusionMatrixContainer');
        const predBody = document.getElementById('mlPredictionsBody');
        const treeOut = document.getElementById('decisionTreeOutput');

        if (!st) {
            document.getElementById('mlStatusVal').textContent = 'No Stock';
            cmBox.innerHTML = '<div class="text-muted small">Select a stock first.</div>';
            predBody.innerHTML = '';
            return;
        }

        try {
            const status = await API.get(`/api/models/${st.id}/status`);
            if (!status || status.trained === false) {
                document.getElementById('mlStatusVal').textContent = 'NOT TRAINED';
                document.getElementById('mlDatesVal').textContent = 'Click Train Model to start';
                document.getElementById('mlSplitVal').textContent = '0 / 0';
                document.getElementById('mlUsableVal').textContent = 'Usable rows: 0';
                document.getElementById('mlAccuracyVal').textContent = '—';
                document.getElementById('mlCorrectVal').textContent = '—';
                document.getElementById('mlTreeSizeVal').textContent = '—';
                document.getElementById('mlF1Val').textContent = 'Weighted F1: —';
                treeOut.textContent = 'No J48 Decision Tree trained yet for ' + st.symbol + '. Click "Train Model" above.';
                cmBox.innerHTML = '<div class="text-muted small">No evaluation yet.</div>';
                predBody.innerHTML = '';
                document.getElementById('mlNotesBanner').classList.add('d-none');
                return;
            }

            document.getElementById('mlStatusVal').textContent = status.status;
            document.getElementById('mlDatesVal').textContent = `Trained: ${Fmt.dateTime(status.trainedAt)}`;
            document.getElementById('mlSplitVal').textContent = `${status.trainingCount} / ${status.testingCount}`;
            document.getElementById('mlUsableVal').textContent = `Usable rows: ${status.totalUsableCount}`;
            document.getElementById('mlTreeSizeVal').textContent =
                status.treeNodes !== null ? `${status.treeNodes} nodes / ${status.treeLeaves} leaves` : '—';
            document.getElementById('mlFeaturesSub').textContent = `Features: ${status.featuresUsed || '—'}`;
            treeOut.textContent = status.treeText || 'No tree output available.';

            const banner = document.getElementById('mlNotesBanner');
            banner.textContent = status.notes || '';
            banner.classList.toggle('d-none', !status.notes);

            if (status.status !== 'TRAINED') {
                document.getElementById('mlAccuracyVal').textContent = '—';
                cmBox.innerHTML = `<div class="alert alert-warning small mb-0">${Fmt.escapeHtml(status.notes || 'Insufficient data for evaluation.')}</div>`;
                predBody.innerHTML = '';
                return;
            }

            const [evalDto, predDto] = await Promise.all([
                API.get(`/api/models/${st.id}/evaluation`),
                API.get(`/api/models/${st.id}/predictions`)
            ]);

            document.getElementById('mlAccuracyVal').textContent = Fmt.pct(evalDto.accuracyPercent);
            document.getElementById('mlCorrectVal').textContent =
                `${evalDto.correctlyClassified}/${evalDto.totalEvaluated} correct`;
            document.getElementById('mlF1Val').textContent =
                `Weighted F1: ${Number(evalDto.f1Weighted).toFixed(3)} • P: ${Number(evalDto.precisionWeighted).toFixed(3)}`;

            // Confusion matrix
            const labels = evalDto.classLabels || [];
            const mat = evalDto.confusionMatrix || [];
            cmBox.innerHTML = `
                <table class="table cm-table mb-0 small">
                    <thead><tr><th>Actual \\ Pred</th>${labels.map(l => `<th>${Fmt.escapeHtml(l)}</th>`).join('')}</tr></thead>
                    <tbody>
                        ${labels.map((rowLabel, r) => `
                            <tr>
                                <th class="bg-light">${Fmt.escapeHtml(rowLabel)}</th>
                                ${labels.map((_, c) => {
                                    const v = (mat[r] && mat[r][c] !== undefined) ? mat[r][c] : 0;
                                    const cls = r === c ? 'cm-diag' : (v > 0 ? 'cm-off' : 'cm-zero');
                                    return `<td class="${cls} tabular-nums">${v}</td>`;
                                }).join('')}
                            </tr>
                        `).join('')}
                    </tbody>
                </table>
            `;
            document.getElementById('evalMetricsDetail').innerHTML =
                `Weighted Precision: <strong>${Number(evalDto.precisionWeighted).toFixed(3)}</strong> &middot; Recall: <strong>${Number(evalDto.recallWeighted).toFixed(3)}</strong> &middot; F1: <strong>${Number(evalDto.f1Weighted).toFixed(3)}</strong>`;

            const preds = predDto.predictions || [];
            predBody.innerHTML = [...preds].reverse().map(p => `
                <tr>
                    <td class="tabular-nums">${p.date}</td>
                    <td class="text-end tabular-nums">${Fmt.num(p.closePrice)}</td>
                    <td class="text-end tabular-nums ${Fmt.pnlClass(p.nextReturnPercent)}">${Fmt.pct(p.nextReturnPercent, true)}</td>
                    <td>${Fmt.signalBadge(p.actualDirection)}</td>
                    <td>${Fmt.signalBadge(p.predictedDirection)}</td>
                    <td class="text-end tabular-nums">${Math.round(p.confidence * 100)}%</td>
                    <td>${p.correct ? '<span class="text-profit fw-bold">✓ Hit</span>' : '<span class="text-loss fw-semibold">✗ Miss</span>'}</td>
                </tr>
            `).join('');
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    async function handleTrainModel() {
        const st = selectedStock();
        if (!st) return showToast('Please select or import a stock first.', 'warning');
        try {
            const payload = {
                shortSmaPeriod: Number(document.getElementById('mlShortSma').value) || 5,
                longSmaPeriod: Number(document.getElementById('mlLongSma').value) || 20,
                returnThresholdPercent: Number(document.getElementById('mlThreshold').value) || 0.30,
                trainRatio: Number(document.getElementById('mlTrainRatio').value) || 0.70,
                confidenceFactor: Number(document.getElementById('mlConfidence').value) || 0.25,
                minNumObj: Number(document.getElementById('mlMinNumObj').value) || 3
            };
            const res = await API.post(`/api/models/train/${st.id}`, payload);
            if (res.status === 'TRAINED') {
                showToast(`Trained Weka J48 on ${res.trainingCount} rows. Out-of-sample accuracy: ${Fmt.pct(res.accuracy)}`, 'success');
            } else {
                showToast(res.notes || 'Model training could not complete due to insufficient data.', 'warning', 6000);
            }
            await loadModelPage();
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    // ---------- 5. TRADING SIMULATOR ----------
    async function loadSimulatorPage() {
        await loadStocksAndPortfolio();
        const st = selectedStock();
        const p = state.portfolio;
        document.getElementById('simCashDisplay').textContent = Fmt.inr(p ? p.cashBalance : 0);
        document.getElementById('simSymbolLabel').textContent = st ? st.symbol : '—';
        document.getElementById('simPriceDisplay').textContent = st ? Fmt.inr(st.latestPrice) : '₹0.00';

        const hBody = document.getElementById('simHoldingsBody');
        const holdings = (p && p.holdings) ? p.holdings : [];
        hBody.innerHTML = holdings.length === 0
            ? '<tr><td colspan="5" class="text-center text-muted py-3">No open virtual holdings.</td></tr>'
            : holdings.map(h => `
                <tr>
                    <td><strong>${Fmt.escapeHtml(h.symbol)}</strong></td>
                    <td class="text-end tabular-nums">${Fmt.int(h.quantity)}</td>
                    <td class="text-end tabular-nums">${Fmt.inr(h.averageCost)}</td>
                    <td class="text-end tabular-nums">${Fmt.inr(h.marketValue)}</td>
                    <td class="text-end tabular-nums ${Fmt.pnlClass(h.unrealizedPnl)}">${Fmt.inr(h.unrealizedPnl)}</td>
                </tr>
            `).join('');

        updateOrderEstimate();

        if (!st) {
            document.getElementById('simSignalCard').textContent = 'Select a stock dataset to load signals.';
            document.getElementById('btnExecLatestSignal').disabled = true;
            return;
        }
        try {
            const shortP = p ? p.defaultShortSma : 5;
            const longP = p ? p.defaultLongSma : 20;
            const ls = await API.get(`/api/signals/${st.id}/latest?shortPeriod=${shortP}&longPeriod=${longP}`);
            if (ls && ls.finalSignal) {
                state.latestSignal = ls;
                document.getElementById('simSignalCard').innerHTML = `
                    <div class="d-flex align-items-center gap-2 mb-1">
                        ${Fmt.signalBadge(ls.finalSignal)}
                        <strong>${Fmt.escapeHtml(ls.symbol)}</strong>
                        <span class="text-muted">on ${ls.date} @ ${Fmt.inr(ls.analysisPrice)}</span>
                    </div>
                    <div>${Fmt.escapeHtml(ls.explanation)}</div>`;
                document.getElementById('btnExecLatestSignal').disabled = ls.finalSignal === 'HOLD';
            } else {
                state.latestSignal = null;
                document.getElementById('simSignalCard').textContent = 'No signal available.';
                document.getElementById('btnExecLatestSignal').disabled = true;
            }
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    function updateOrderEstimate() {
        const st = selectedStock();
        const box = document.getElementById('simOrderEstimate');
        if (!st || !st.latestPrice) {
            box.textContent = 'Select a stock to calculate estimated cost/proceeds.';
            return;
        }
        const qty = Math.max(0, parseInt(document.getElementById('simQty').value, 10) || 0);
        const feePct = parseFloat(document.getElementById('simFeePct').value) || 0;
        const slipPct = parseFloat(document.getElementById('simSlipPct').value) || 0;
        const price = Number(st.latestPrice);
        const gross = price * qty;
        const buyExec = price * (1 + slipPct / 100);
        const buyFee = buyExec * qty * (feePct / 100);
        const buyTotal = buyExec * qty + buyFee;
        const sellExec = price * (1 - slipPct / 100);
        const sellFee = sellExec * qty * (feePct / 100);
        const sellTotal = sellExec * qty - sellFee;
        box.innerHTML = `Gross @ latest: <strong>${Fmt.inr(gross)}</strong> &middot; Est. BUY cost (w/ slip &amp; fee): <strong>${Fmt.inr(buyTotal)}</strong> &middot; Est. SELL proceeds: <strong>${Fmt.inr(sellTotal)}</strong>`;
    }

    async function executeOrder(side, fromSignal = false) {
        const st = selectedStock();
        if (!st) return showToast('Please select a stock first.', 'warning');
        const qty = parseInt(document.getElementById('simQty').value, 10);
        if (!qty || qty <= 0) return showToast('Quantity must be at least 1 share.', 'warning');

        const payload = {
            stockId: st.id,
            quantity: qty,
            tradeDate: fromSignal && state.latestSignal ? state.latestSignal.date : (document.getElementById('simTradeDate').value || null),
            feePercent: Number(document.getElementById('simFeePct').value) || 0,
            slippagePercent: Number(document.getElementById('simSlipPct').value) || 0,
            signalDate: fromSignal && state.latestSignal ? state.latestSignal.date : null,
            fromSignal: fromSignal,
            notes: document.getElementById('simNotes').value.trim() || (fromSignal ? `Executed from ${side} signal` : '')
        };

        try {
            const trade = await API.post(`/api/trades/${side.toLowerCase()}`, payload);
            showToast(`Virtual ${trade.side} executed: ${trade.quantity} ${trade.symbol} @ ${Fmt.inr(trade.executionPrice)} (Total: ${Fmt.inr(trade.totalAmount)})`, 'success');
            document.getElementById('simNotes').value = '';
            await loadSimulatorPage();
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    // ---------- 6. PORTFOLIO ----------
    async function loadPortfolioPage() {
        await loadStocksAndPortfolio();
        const p = state.portfolio;
        if (!p) return;

        document.getElementById('portTotalVal').textContent = Fmt.inr(p.totalPortfolioValue);
        const retEl = document.getElementById('portTotalRet');
        retEl.textContent = `${Fmt.pct(p.totalReturnPercent, true)} total return`;
        retEl.className = `kpi-meta tabular-nums fw-semibold ${Fmt.pnlClass(p.totalReturnPercent)}`;
        document.getElementById('portCashVal').textContent = Fmt.inr(p.cashBalance);
        document.getElementById('portHoldingsVal').textContent = `Holdings: ${Fmt.inr(p.holdingsValue)}`;
        const rp = document.getElementById('portRealizedPnl');
        rp.textContent = Fmt.inr(p.realizedPnl);
        rp.className = `kpi-value tabular-nums ${Fmt.pnlClass(p.realizedPnl)}`;
        const up = document.getElementById('portUnrealizedPnl');
        up.textContent = Fmt.inr(p.unrealizedPnl);
        up.className = `kpi-value tabular-nums ${Fmt.pnlClass(p.unrealizedPnl)}`;

        const tbody = document.getElementById('portfolioHoldingsBody');
        const holdings = p.holdings || [];
        tbody.innerHTML = holdings.length === 0
            ? '<tr><td colspan="7" class="text-center text-muted py-4">No holdings yet. Execute a virtual BUY in the Trading Simulator.</td></tr>'
            : holdings.map(h => `
                <tr>
                    <td><strong>${Fmt.escapeHtml(h.symbol)}</strong><div class="small text-muted">${Fmt.escapeHtml(h.companyName)}</div></td>
                    <td class="text-end tabular-nums">${Fmt.int(h.quantity)}</td>
                    <td class="text-end tabular-nums">${Fmt.inr(h.averageCost)}</td>
                    <td class="text-end tabular-nums">${Fmt.inr(h.latestPrice)}<div class="small text-muted">${h.latestPriceDate || ''}</div></td>
                    <td class="text-end tabular-nums fw-semibold">${Fmt.inr(h.marketValue)}</td>
                    <td class="text-end tabular-nums ${Fmt.pnlClass(h.unrealizedPnl)}">${Fmt.inr(h.unrealizedPnl)} (${Fmt.pct(h.unrealizedPnlPercent, true)})</td>
                    <td class="text-end tabular-nums ${Fmt.pnlClass(h.realizedPnl)}">${Fmt.inr(h.realizedPnl)}</td>
                </tr>
            `).join('');

        Charts.renderAllocationDoughnut('portfolioAllocChart', p.cashBalance, holdings);
    }

    // ---------- 7. TRADE HISTORY ----------
    async function loadHistoryPage() {
        const sortVal = (document.getElementById('histSortSelect').value || 'tradeDate,desc').split(',');
        const q = API.buildQuery({
            search: document.getElementById('histSearch').value.trim(),
            stockId: document.getElementById('histStockFilter').value,
            side: document.getElementById('histSideFilter').value,
            startDate: document.getElementById('histStartDate').value,
            endDate: document.getElementById('histEndDate').value,
            page: state.histPage,
            size: state.histPageSize,
            sortBy: sortVal[0],
            sortDir: sortVal[1]
        });

        try {
            const res = await API.get('/api/trades' + q);
            document.getElementById('histTotalLabel').textContent = `${Fmt.int(res.totalElements)} trade(s) found`;
            document.getElementById('histPageInfo').textContent =
                `Page ${res.totalPages === 0 ? 0 : res.page + 1} of ${res.totalPages}`;
            document.getElementById('histPrevBtn').disabled = res.page <= 0;
            document.getElementById('histNextBtn').disabled = res.page + 1 >= res.totalPages;

            const tbody = document.getElementById('histTableBody');
            if (!res.content || res.content.length === 0) {
                tbody.innerHTML = '<tr><td colspan="10" class="text-center text-muted py-4">No virtual trades match your filter.</td></tr>';
            } else {
                tbody.innerHTML = res.content.map(t => `
                    <tr>
                        <td class="tabular-nums text-muted">#${t.id}</td>
                        <td class="tabular-nums">${t.tradeDate}</td>
                        <td><strong>${Fmt.escapeHtml(t.symbol)}</strong></td>
                        <td>${Fmt.signalBadge(t.side)}</td>
                        <td class="text-end tabular-nums">${Fmt.int(t.quantity)}</td>
                        <td class="text-end tabular-nums">${Fmt.inr(t.executionPrice)}</td>
                        <td class="text-end tabular-nums">${Fmt.inr(t.feeAmount)}</td>
                        <td class="text-end tabular-nums fw-semibold">${Fmt.inr(t.totalAmount)}</td>
                        <td class="text-end tabular-nums ${t.realizedPnl !== null ? Fmt.pnlClass(t.realizedPnl) : 'text-muted'}">${t.realizedPnl !== null ? Fmt.inr(t.realizedPnl) : '—'}</td>
                        <td><span class="badge bg-light text-dark border">${Fmt.escapeHtml(t.source)}</span></td>
                    </tr>
                `).join('');
            }
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    // ---------- 8. REPORTS & BACKTESTING ----------
    async function loadReportsPage() {
        const st = selectedStock();
        try {
            const runs = await API.get('/api/simulations' + API.buildQuery({ stockId: st ? st.id : null }));
            const tbody = document.getElementById('btHistoryBody');
            if (!runs || runs.length === 0) {
                tbody.innerHTML = '<tr><td colspan="4" class="text-center text-muted py-3">No simulations run yet.</td></tr>';
                document.getElementById('btMetricsArea').innerHTML = '';
                document.getElementById('btTradesBody').innerHTML = '';
                Charts.destroy('btEquityChart');
                return;
            }
            tbody.innerHTML = runs.map(r => `
                <tr>
                    <td class="tabular-nums small">#${r.id}<div class="text-muted">${Fmt.escapeHtml(r.symbol)}</div></td>
                    <td class="small">${r.strategyType === 'SMA_AND_DECISION_TREE' ? 'SMA+J48' : 'SMA'}<div class="text-muted">${r.shortSmaPeriod}/${r.longSmaPeriod}</div></td>
                    <td class="text-end tabular-nums fw-semibold ${Fmt.pnlClass(r.totalReturnPercent)}">${Fmt.pct(r.totalReturnPercent, true)}</td>
                    <td class="text-end"><button class="btn btn-outline-primary btn-sm py-0 px-2" onclick="App.viewSimulation(${r.id})">Open</button></td>
                </tr>
            `).join('');
            await viewSimulation(runs[0].id);
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    async function viewSimulation(id) {
        try {
            const r = await API.get(`/api/simulations/${id}`);
            document.getElementById('btBasisSub').textContent =
                `Run #${r.id} (${r.symbol}) • ${r.startDate} to ${r.endDate} • Fill: ${r.executionPriceBasis}`;

            document.getElementById('btMetricsArea').innerHTML = `
                <div class="row g-2">
                    <div class="col-6 col-md-3 col-xl-2"><div class="kpi-card py-2"><div class="kpi-label">Start Balance</div><div class="fw-bold tabular-nums">${Fmt.inr(r.initialBalance)}</div></div></div>
                    <div class="col-6 col-md-3 col-xl-2"><div class="kpi-card py-2"><div class="kpi-label">Ending Value</div><div class="fw-bold tabular-nums">${Fmt.inr(r.endingValue)}</div></div></div>
                    <div class="col-6 col-md-3 col-xl-2"><div class="kpi-card py-2"><div class="kpi-label">Total Return</div><div class="fw-bold tabular-nums ${Fmt.pnlClass(r.totalReturnPercent)}">${Fmt.pct(r.totalReturnPercent, true)}</div><div class="kpi-meta">${Fmt.inr(r.totalPnl)}</div></div></div>
                    <div class="col-6 col-md-3 col-xl-2"><div class="kpi-card py-2"><div class="kpi-label">Buy &amp; Hold</div><div class="fw-bold tabular-nums ${Fmt.pnlClass(r.buyAndHoldReturnPercent)}">${Fmt.pct(r.buyAndHoldReturnPercent, true)}</div><div class="kpi-meta">Benchmark</div></div></div>
                    <div class="col-6 col-md-3 col-xl-2"><div class="kpi-card py-2"><div class="kpi-label">Win Rate</div><div class="fw-bold tabular-nums">${Fmt.pct(r.winRatePercent)}</div><div class="kpi-meta">${r.winningTrades}W / ${r.losingTrades}L (${r.buyCount}B/${r.sellCount}S)</div></div></div>
                    <div class="col-6 col-md-3 col-xl-2"><div class="kpi-card py-2"><div class="kpi-label">Max Drawdown</div><div class="fw-bold tabular-nums text-loss">${Fmt.pct(r.maxDrawdownPercent)}</div><div class="kpi-meta">Avg trade: ${Fmt.pct(r.avgTradeReturnPercent, true)}</div></div></div>
                </div>
                <div class="small text-muted mt-2">${Fmt.escapeHtml(r.notes || '')} &middot; Final Cash: <strong>${Fmt.inr(r.finalCash)}</strong> &middot; Holdings: <strong>${r.finalHoldingsQty} sh (${Fmt.inr(r.finalHoldingsValue)})</strong> &middot; Realized: <strong>${Fmt.inr(r.realizedPnl)}</strong> &middot; Unrealized: <strong>${Fmt.inr(r.unrealizedPnl)}</strong></div>
            `;

            Charts.renderEquityCurve('btEquityChart', r.equityCurve || [], true);

            const tBody = document.getElementById('btTradesBody');
            const trades = r.trades || [];
            tBody.innerHTML = trades.length === 0
                ? '<tr><td colspan="8" class="text-center text-muted py-3">No trades were triggered in this simulation window.</td></tr>'
                : trades.map(t => `
                    <tr>
                        <td class="tabular-nums">${t.tradeDate}</td>
                        <td>${Fmt.signalBadge(t.side)}</td>
                        <td class="text-end tabular-nums">${Fmt.int(t.quantity)}</td>
                        <td class="text-end tabular-nums">${Fmt.inr(t.executionPrice)}</td>
                        <td class="text-end tabular-nums">${Fmt.inr(t.feeAmount)}</td>
                        <td class="text-end tabular-nums fw-semibold">${Fmt.inr(t.totalAmount)}</td>
                        <td class="text-end tabular-nums ${t.realizedPnl !== null ? Fmt.pnlClass(t.realizedPnl) : 'text-muted'}">${t.realizedPnl !== null ? Fmt.inr(t.realizedPnl) : '—'}</td>
                        <td class="small text-secondary">${Fmt.escapeHtml(t.notes || '')}</td>
                    </tr>
                `).join('');
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    async function handleRunBacktest(e) {
        e.preventDefault();
        const st = selectedStock();
        if (!st) return showToast('Please select a stock dataset first.', 'warning');

        const payload = {
            stockId: st.id,
            strategyType: document.getElementById('btStrategy').value,
            startDate: document.getElementById('btStartDate').value || null,
            endDate: document.getElementById('btEndDate').value || null,
            shortSmaPeriod: Number(document.getElementById('btShortSma').value) || 5,
            longSmaPeriod: Number(document.getElementById('btLongSma').value) || 20,
            initialBalance: Number(document.getElementById('btInitialCash').value) || 100000,
            feePercent: Number(document.getElementById('btFee').value) || 0,
            slippagePercent: Number(document.getElementById('btSlip').value) || 0,
            allocationPercent: Number(document.getElementById('btAlloc').value) || 100,
            returnThresholdPercent: Number(document.getElementById('btThreshold').value) || 0.30
        };
        try {
            const run = await API.post('/api/simulations', payload);
            showToast(`Simulation #${run.id} completed: ${Fmt.pct(run.totalReturnPercent, true)} return (Buy & Hold: ${Fmt.pct(run.buyAndHoldReturnPercent, true)})`, 'success');
            await loadReportsPage();
            await viewSimulation(run.id);
        } catch (err) {
            showToast(err.message, 'error');
        }
    }

    // ---------- EVENT BINDING ----------
    function bindEvents() {
        document.querySelectorAll('.sidebar-link').forEach(btn => {
            btn.addEventListener('click', () => navigate(btn.dataset.page));
        });
        document.querySelectorAll('[data-nav]').forEach(btn => {
            btn.addEventListener('click', () => navigate(btn.dataset.nav));
        });

        document.getElementById('mobileMenuBtn').addEventListener('click', () => {
            document.getElementById('sidebar').classList.toggle('open');
            document.getElementById('sidebarBackdrop').classList.toggle('open');
        });
        document.getElementById('sidebarBackdrop').addEventListener('click', closeMobileSidebar);

        document.getElementById('globalStockSelect').addEventListener('change', (e) => {
            state.selectedStockId = e.target.value ? Number(e.target.value) : null;
            updateTopbarBadge();
            loadCurrentPage();
        });

        document.getElementById('dashRefreshBtn').addEventListener('click', () => loadDashboard());
        document.getElementById('csvImportForm').addEventListener('submit', handleCsvImport);
        document.getElementById('loadDemoBtn').addEventListener('click', async () => {
            try {
                const res = await API.post('/api/stocks/load-demo');
                state.selectedStockId = res.stock.id;
                showToast(`Loaded synthetic demo dataset (${res.totalParsedRows} rows).`, 'success');
                await loadStocksAndPortfolio();
                await loadStocksPage();
            } catch (err) { showToast(err.message, 'error'); }
        });
        document.getElementById('stockSearchInput').addEventListener('input', () => loadStocksPage());
        document.getElementById('priceFilterBtn').addEventListener('click', () => loadPricesTable());
        document.getElementById('priceResetFilterBtn').addEventListener('click', () => {
            document.getElementById('priceStartDate').value = '';
            document.getElementById('priceEndDate').value = '';
            loadPricesTable();
        });

        document.getElementById('sigRefreshBtn').addEventListener('click', () => loadSignalsPage(true));
        document.getElementById('sigTypeFilter').addEventListener('change', () => loadSignalsPage(false));

        document.getElementById('btnTrainModel').addEventListener('click', handleTrainModel);
        document.getElementById('btnRefreshModel').addEventListener('click', handleTrainModel);
        document.getElementById('btnEvalModel').addEventListener('click', async () => {
            await loadModelPage();
            showToast('Loaded latest out-of-sample evaluation.', 'info');
        });
        document.getElementById('btnViewTree').addEventListener('click', () => {
            document.getElementById('treeCardPanel').scrollIntoView({ behavior: 'smooth', block: 'center' });
        });

        document.querySelectorAll('.sim-alloc-btn').forEach(btn => {
            btn.addEventListener('click', () => {
                const st = selectedStock();
                if (!st || !st.latestPrice || !state.portfolio) return;
                const pct = Number(btn.dataset.pct) / 100;
                const feePct = (Number(document.getElementById('simFeePct').value) || 0) / 100;
                const slipPct = (Number(document.getElementById('simSlipPct').value) || 0) / 100;
                const budget = Number(state.portfolio.cashBalance) * pct;
                const unitCost = Number(st.latestPrice) * (1 + slipPct) * (1 + feePct);
                const qty = Math.max(1, Math.floor(budget / unitCost));
                document.getElementById('simQty').value = qty;
                updateOrderEstimate();
            });
        });
        ['simQty', 'simFeePct', 'simSlipPct'].forEach(id => {
            document.getElementById(id).addEventListener('input', updateOrderEstimate);
        });
        document.getElementById('btnExecBuy').addEventListener('click', () => executeOrder('BUY', false));
        document.getElementById('btnExecSell').addEventListener('click', () => executeOrder('SELL', false));
        document.getElementById('btnExecLatestSignal').addEventListener('click', () => {
            if (!state.latestSignal || state.latestSignal.finalSignal === 'HOLD') return;
            executeOrder(state.latestSignal.finalSignal, true);
        });

        document.getElementById('btnOpenResetModal').addEventListener('click', () => state.resetModal.show());
        document.getElementById('btnSettingsResetModal').addEventListener('click', () => state.resetModal.show());
        document.getElementById('confirmResetPortfolioBtn').addEventListener('click', async () => {
            const initialCash = Number(document.getElementById('resetCashInput').value);
            if (!initialCash || initialCash < 100) return showToast('Enter at least ₹100.00.', 'warning');
            try {
                await API.post('/api/portfolio/reset', { initialCash });
                state.resetModal.hide();
                showToast(`Virtual portfolio reset to ${Fmt.inr(initialCash)}.`, 'success');
                await loadStocksAndPortfolio();
                await loadCurrentPage();
            } catch (err) { showToast(err.message, 'error'); }
        });

        document.getElementById('confirmDeleteStockBtn').addEventListener('click', async () => {
            if (!state.pendingDeleteStockId) return;
            try {
                await API.del(`/api/stocks/${state.pendingDeleteStockId}`);
                state.deleteModal.hide();
                showToast('Stock dataset deleted.', 'success');
                state.pendingDeleteStockId = null;
                await loadStocksAndPortfolio();
                await loadStocksPage();
            } catch (err) { showToast(err.message, 'error'); }
        });

        document.getElementById('histFilterBtn').addEventListener('click', () => { state.histPage = 0; loadHistoryPage(); });
        document.getElementById('histSortSelect').addEventListener('change', () => { state.histPage = 0; loadHistoryPage(); });
        document.getElementById('histPrevBtn').addEventListener('click', () => { if (state.histPage > 0) { state.histPage--; loadHistoryPage(); } });
        document.getElementById('histNextBtn').addEventListener('click', () => { state.histPage++; loadHistoryPage(); });
        document.getElementById('histExportBtn').addEventListener('click', () => {
            const q = API.buildQuery({
                stockId: document.getElementById('histStockFilter').value,
                side: document.getElementById('histSideFilter').value,
                startDate: document.getElementById('histStartDate').value,
                endDate: document.getElementById('histEndDate').value
            });
            window.location.href = '/api/trades/export' + q;
        });

        document.getElementById('backtestForm').addEventListener('submit', handleRunBacktest);

        document.getElementById('settingsForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            try {
                const payload = {
                    defaultShortSma: Number(document.getElementById('setShortSma').value),
                    defaultLongSma: Number(document.getElementById('setLongSma').value),
                    defaultFeePercent: Number(document.getElementById('setFeePct').value),
                    defaultSlippagePercent: Number(document.getElementById('setSlipPct').value),
                    defaultReturnThreshold: Number(document.getElementById('setThreshold').value)
                };
                state.portfolio = await API.put('/api/portfolio/settings', payload);
                syncDefaultInputsFromPortfolio();
                showToast('Default simulator settings saved to database.', 'success');
            } catch (err) { showToast(err.message, 'error'); }
        });
    }

    return {
        init,
        navigate,
        selectStock(id) {
            state.selectedStockId = id;
            syncStockSelectors();
            updateTopbarBadge();
            loadStocksPage();
        },
        askDeleteStock(id, symbol) {
            state.pendingDeleteStockId = id;
            document.getElementById('deleteStockName').textContent = symbol;
            state.deleteModal.show();
        },
        viewSimulation
    };
})();

document.addEventListener('DOMContentLoaded', () => App.init());
