// Chart.js manager with automatic cleanup and responsive financial styling
const Charts = (() => {
    const registry = {};

    function destroy(id) {
        if (registry[id]) {
            registry[id].destroy();
            delete registry[id];
        }
    }

    function create(id, config) {
        const canvas = document.getElementById(id);
        if (!canvas || typeof Chart === 'undefined') return null;
        destroy(id);
        registry[id] = new Chart(canvas.getContext('2d'), config);
        return registry[id];
    }

    function baseLineOptions(yPrefix = '₹') {
        return {
            responsive: true,
            maintainAspectRatio: false,
            interaction: { mode: 'index', intersect: false },
            plugins: {
                legend: {
                    position: 'top',
                    labels: { usePointStyle: true, boxWidth: 8, font: { size: 11 } }
                },
                tooltip: {
                    backgroundColor: '#0f172a',
                    titleColor: '#f8fafc',
                    bodyColor: '#e2e8f0',
                    padding: 10,
                    cornerRadius: 8,
                    callbacks: {
                        label(ctx) {
                            const v = ctx.parsed.y;
                            if (v === null || v === undefined) return '';
                            return `${ctx.dataset.label}: ${yPrefix}${Number(v).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
                        }
                    }
                }
            },
            scales: {
                x: {
                    grid: { display: false },
                    ticks: { maxTicksLimit: 10, font: { size: 11 }, color: '#64748b' }
                },
                y: {
                    grid: { color: '#f1f5f9' },
                    ticks: {
                        font: { size: 11 },
                        color: '#64748b',
                        callback: (v) => yPrefix + Number(v).toLocaleString('en-IN', { maximumFractionDigits: 0 })
                    }
                }
            }
        };
    }

    function renderPriceAndSignals(canvasId, points, signals, shortP, longP) {
        const labels = points.map(p => p.date);
        const closeData = points.map(p => Number(p.analysisPrice));
        const shortData = points.map(p => p.shortSma !== null ? Number(p.shortSma) : null);
        const longData = points.map(p => p.longSma !== null ? Number(p.longSma) : null);

        const signalByDate = {};
        (signals || []).forEach(s => { signalByDate[s.date] = s.finalSignal; });

        const buyMarkers = points.map(p => signalByDate[p.date] === 'BUY' ? Number(p.analysisPrice) : null);
        const sellMarkers = points.map(p => signalByDate[p.date] === 'SELL' ? Number(p.analysisPrice) : null);

        return create(canvasId, {
            type: 'line',
            data: {
                labels,
                datasets: [
                    {
                        label: 'Price',
                        data: closeData,
                        borderColor: '#0f172a',
                        backgroundColor: 'rgba(15, 23, 42, 0.05)',
                        borderWidth: 2,
                        pointRadius: 0,
                        tension: 0.15,
                        fill: true
                    },
                    {
                        label: `SMA(${shortP})`,
                        data: shortData,
                        borderColor: '#2563eb',
                        borderWidth: 1.8,
                        pointRadius: 0,
                        tension: 0.15,
                        spanGaps: true
                    },
                    {
                        label: `SMA(${longP})`,
                        data: longData,
                        borderColor: '#7c3aed',
                        borderWidth: 1.8,
                        borderDash: [5, 3],
                        pointRadius: 0,
                        tension: 0.15,
                        spanGaps: true
                    },
                    {
                        label: 'BUY Signal',
                        data: buyMarkers,
                        borderColor: '#059669',
                        backgroundColor: '#10b981',
                        pointRadius: 5,
                        pointHoverRadius: 7,
                        pointStyle: 'triangle',
                        showLine: false
                    },
                    {
                        label: 'SELL Signal',
                        data: sellMarkers,
                        borderColor: '#dc2626',
                        backgroundColor: '#ef4444',
                        pointRadius: 5,
                        pointHoverRadius: 7,
                        pointStyle: 'rectRot',
                        showLine: false
                    }
                ]
            },
            options: baseLineOptions('₹')
        });
    }

    function renderEquityCurve(canvasId, curve, showTradeMarkers = true) {
        const labels = curve.map(c => c.date);
        const eqData = curve.map(c => Number(c.portfolioValue));
        const bhData = curve.map(c => Number(c.buyAndHoldValue));

        const datasets = [
            {
                label: 'Strategy Equity',
                data: eqData,
                borderColor: '#2563eb',
                backgroundColor: 'rgba(37, 99, 235, 0.10)',
                borderWidth: 2.3,
                pointRadius: 0,
                fill: true,
                tension: 0.15
            },
            {
                label: 'Buy & Hold Benchmark',
                data: bhData,
                borderColor: '#64748b',
                borderWidth: 1.7,
                borderDash: [5, 4],
                pointRadius: 0,
                tension: 0.15
            }
        ];

        if (showTradeMarkers) {
            datasets.push({
                label: 'BUY Executed',
                data: curve.map(c => c.tradeSide === 'BUY' ? Number(c.portfolioValue) : null),
                backgroundColor: '#10b981',
                borderColor: '#065f46',
                pointRadius: 6,
                pointStyle: 'triangle',
                showLine: false
            });
            datasets.push({
                label: 'SELL Executed',
                data: curve.map(c => c.tradeSide === 'SELL' ? Number(c.portfolioValue) : null),
                backgroundColor: '#ef4444',
                borderColor: '#991b1b',
                pointRadius: 6,
                pointStyle: 'rectRot',
                showLine: false
            });
        }

        return create(canvasId, {
            type: 'line',
            data: { labels, datasets },
            options: baseLineOptions('₹')
        });
    }

    function renderPnlBar(canvasId, items) {
        const labels = items.map(i => i.label);
        const values = items.map(i => Number(i.value));
        const colors = values.map(v => v >= 0 ? 'rgba(16, 185, 129, 0.85)' : 'rgba(239, 68, 68, 0.85)');

        return create(canvasId, {
            type: 'bar',
            data: {
                labels,
                datasets: [{
                    label: 'P/L (₹)',
                    data: values,
                    backgroundColor: colors,
                    borderRadius: 6
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                plugins: {
                    legend: { display: false },
                    tooltip: {
                        backgroundColor: '#0f172a',
                        callbacks: {
                            label: (ctx) => `P/L: ₹${Number(ctx.parsed.y).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
                        }
                    }
                },
                scales: {
                    x: { grid: { display: false }, ticks: { color: '#64748b', font: { size: 11 } } },
                    y: {
                        grid: { color: '#f1f5f9' },
                        ticks: {
                            color: '#64748b',
                            font: { size: 11 },
                            callback: (v) => '₹' + Number(v).toLocaleString('en-IN', { maximumFractionDigits: 0 })
                        }
                    }
                }
            }
        });
    }

    function renderAllocationDoughnut(canvasId, cash, holdings) {
        const labels = ['Available Cash', ...holdings.map(h => h.symbol)];
        const data = [Number(cash), ...holdings.map(h => Number(h.marketValue))];
        const palette = ['#2563eb', '#10b981', '#7c3aed', '#f59e0b', '#06b6d4', '#ec4899', '#64748b'];

        return create(canvasId, {
            type: 'doughnut',
            data: {
                labels,
                datasets: [{
                    data,
                    backgroundColor: labels.map((_, i) => palette[i % palette.length]),
                    borderWidth: 2,
                    borderColor: '#ffffff'
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                cutout: '62%',
                plugins: {
                    legend: { position: 'bottom', labels: { usePointStyle: true, font: { size: 11 } } },
                    tooltip: {
                        callbacks: {
                            label: (ctx) => `${ctx.label}: ₹${Number(ctx.parsed).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
                        }
                    }
                }
            }
        });
    }

    return { renderPriceAndSignals, renderEquityCurve, renderPnlBar, renderAllocationDoughnut, destroy };
})();
