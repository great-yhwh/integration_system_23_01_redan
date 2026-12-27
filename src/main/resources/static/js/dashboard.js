let charts = {
    cbr: null,
    gauge: null,
    type: null,
    status: null
};

let PALETTE = {};

document.addEventListener('DOMContentLoaded', () => {
    PALETTE = {
        cbr: {
            insert: getCssVar('--cbr-insert'),
            update: getCssVar('--cbr-update'),
            skip:   getCssVar('--cbr-skip'),
            delete: getCssVar('--cbr-delete')
        },
        gauge: {
            active:    getCssVar('--gauge-active'),
            bg:        getCssVar('--gauge-bg'),
            textMuted: getCssVar('--text-muted')
        },
        types: getCssVar('--chart-type-bar'),
        statuses: [
            getCssVar('--status-1'),
            getCssVar('--status-2'),
            getCssVar('--status-3'),
            getCssVar('--status-4'),
            getCssVar('--status-5'),
            getCssVar('--status-6'),
            getCssVar('--status-7'),
            getCssVar('--status-8')
        ]
    };

    const dataContainer = document.getElementById('dashData');
    if (dataContainer && dataContainer.dataset.json) {
        updateDashboardView(JSON.parse(dataContainer.dataset.json), true);
    }

    setInterval(pollFreshData, 10000);
});

async function pollFreshData() {
    try {
        const response = await fetch('/api/dashboard');
        if (!response.ok) throw new Error('API offline');
        const data = await response.json();
        updateDashboardView(data, false);
        setLiveStatus(true);
    } catch (e) {
        setLiveStatus(false);
    }
}

function updateDashboardView(data, isInitial) {
    setText('kpiTotal', data.totalParts);
    setText('kpiActive', data.activeParts);
    setText('kpiDeleted', `Удалено в CMS: ${data.deletedParts}`);

    if (data.lastReport && data.lastReport.success) {
        setText('kpiGrade', `${data.lastReport.grade}`);
        setText('kpiReportMeta', `${data.lastReport.sentAt}  ${data.lastReport.rows} строк`);
    } else {
        setText('kpiGrade', '—');
        setText('kpiReportMeta', 'отчёт не отправлялся');
    }

    const formattedMoney = Number(data.totalValue).toLocaleString('ru-RU', {
        minimumFractionDigits: 0,
        maximumFractionDigits: 0
    });
    setText('kpiValue', formattedMoney);

    if (data.lastSync) {
        setText('syncMeta', `Обновлено: ${data.lastSync.finishedAt}`);
    }

    showAlert('syncErrorAlert', data.lastSync?.error ? `⚠ Ошибка CMS: ${data.lastSync.error}` : null);
    showAlert('reportErrorAlert', data.lastReport?.error ? `⚠ Ошибка Report API: ${data.lastReport.error}` : null);

    if (isInitial) {
        createCbrChart(data.lastSync);
        createGaugeChart(data.activityRate);
        createTypeChart(data.byType);
        createStatusChart(data.byStatus);
    } else {
        updateCbrChart(data.lastSync);
        updateGaugeChart(data.activityRate);
        updateTypeChart(data.byType);
        updateStatusChart(data.byStatus);
    }
}

// CBR
function createCbrChart(syncData) {
    const ctx = document.getElementById('cbrChart');
    if (!ctx) return;

    charts.cbr = new Chart(ctx, {
        type: 'doughnut',
        data: {
            labels: ['INSERT (новые)', 'UPDATE', 'SKIP', 'DELETE (soft)'],
            datasets: [{
                data: [
                    syncData?.inserted || 0,
                    syncData?.updated  || 0,
                    syncData?.skipped  || 0,
                    syncData?.deleted  || 0
                ],
                backgroundColor: [PALETTE.cbr.insert, PALETTE.cbr.update, PALETTE.cbr.skip, PALETTE.cbr.delete],
                borderWidth: 1.5
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            cutout: '62%',
            animation: { duration: 500 },
            plugins: {
                legend: {
                    position: 'bottom',
                    labels: { boxWidth: 10, font: { size: 11 }, padding: 6 }
                }
            }
        }
    });
}

function updateCbrChart(syncData) {
    if (!charts.cbr) return;
    charts.cbr.data.datasets[0].data = [
        syncData?.inserted || 0,
        syncData?.updated  || 0,
        syncData?.skipped  || 0,
        syncData?.deleted  || 0
    ];
    charts.cbr.update();
}

// Gauge
function createGaugeChart(activityRate) {
    const ctx = document.getElementById('gaugeChart');
    if (!ctx) return;

    const rate = Number(activityRate || 0);

    const gaugeTextPlugin = {
        id: 'gaugeTextPlugin',
        afterDatasetsDraw(chart) {
            const meta = chart.getDatasetMeta(0);
            if (!meta.data[0]) return;
            const { x, y } = meta.data[0];
            const context = chart.ctx;
            const currentRate = chart.currentRate ?? 0;

            context.save();
            context.textAlign = 'center';
            context.font = '700 22px system-ui';
            context.fillStyle = PALETTE.gauge.active;
            context.fillText(`${currentRate.toFixed(1)}%`, x, y - 4);
            context.font = '11px system-ui';
            context.fillStyle = PALETTE.gauge.textMuted;
            context.fillText('актуальных позиций', x, y + 14);
            context.restore();
        }
    };

    charts.gauge = new Chart(ctx, {
        type: 'doughnut',
        data: {
            labels: ['Актуальные', 'Архив'],
            datasets: [{
                data: [rate, Math.max(0, 100 - rate)],
                backgroundColor: [PALETTE.gauge.active, PALETTE.gauge.bg],
                borderWidth: 0,
                circumference: 180,
                rotation: 270,
                cutout: '72%'
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            animation: { duration: 500 },
            plugins: { legend: { display: false }, tooltip: { enabled: false } }
        },
        plugins: [gaugeTextPlugin]
    });
    charts.gauge.currentRate = rate;
}

function updateGaugeChart(activityRate) {
    if (!charts.gauge) return;
    const rate = Number(activityRate || 0);
    charts.gauge.currentRate = rate;
    charts.gauge.data.datasets[0].data = [rate, Math.max(0, 100 - rate)];
    charts.gauge.update();
}

// Типы деталей
function createTypeChart(byTypeData) {
    const ctx = document.getElementById('typeChart');
    if (!ctx) return;

    charts.type = new Chart(ctx, {
        type: 'bar',
        data: {
            labels: Object.keys(byTypeData || {}),
            datasets: [{
                data: Object.values(byTypeData || {}),
                backgroundColor: PALETTE.types,
                borderRadius: 3
            }]
        },
        options: {
            indexAxis: 'y',
            responsive: true,
            maintainAspectRatio: false,
            animation: { duration: 500 },
            plugins: { legend: { display: false } },
            scales: {
                x: { beginAtZero: true, ticks: { precision: 0, font: { size: 10 } } },
                y: { ticks: { font: { size: 10 } } }
            }
        }
    });
}

function updateTypeChart(byTypeData) {
    if (!charts.type) return;
    charts.type.data.labels = Object.keys(byTypeData || {});
    charts.type.data.datasets[0].data = Object.values(byTypeData || {});
    charts.type.update();
}

// Статусы склада
function createStatusChart(byStatusData) {
    const ctx = document.getElementById('statusChart');
    if (!ctx) return;

    const labels = Object.keys(byStatusData || {});
    charts.status = new Chart(ctx, {
        type: 'polarArea',
        data: {
            labels: labels,
            datasets: [{
                data: Object.values(byStatusData || {}),
                backgroundColor: PALETTE.statuses.slice(0, labels.length)
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            animation: { duration: 500 },
            plugins: {
                legend: {
                    position: 'bottom',
                    labels: { boxWidth: 10, font: { size: 10 }, padding: 4 }
                }
            }
        }
    });
}

function updateStatusChart(byStatusData) {
    if (!charts.status) return;
    const labels = Object.keys(byStatusData || {});
    charts.status.data.labels = labels;
    charts.status.data.datasets[0].data = Object.values(byStatusData || {});
    charts.status.data.datasets[0].backgroundColor = PALETTE.statuses.slice(0, labels.length);
    charts.status.update();
}

function getCssVar(name) {
    return getComputedStyle(document.documentElement).getPropertyValue(name).trim();
}

function setText(id, text) {
    const el = document.getElementById(id);
    if (el) el.textContent = text;
}

function showAlert(id, message) {
    const el = document.getElementById(id);
    if (!el) return;
    if (message) {
        el.textContent = message;
        el.classList.remove('d-none');
    } else {
        el.classList.add('d-none');
    }
}

function setLiveStatus(isOnline) {
    const dot = document.getElementById('liveDot');
    const text = document.getElementById('liveStatusText');
    if (!dot || !text) return;

    if (isOnline) {
        dot.classList.remove('offline');
        const now = new Date().toLocaleTimeString('ru-RU');
        text.textContent = `Активно ${now}`;
    } else {
        dot.classList.add('offline');
        text.textContent = 'Офлайн';
    }
}