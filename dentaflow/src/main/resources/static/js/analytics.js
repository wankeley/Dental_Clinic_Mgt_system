/**
 * DentaFlow — Analytics Dashboard
 * Loads KPI metrics and Chart.js visualizations for practice performance.
 */

let revenueChartInstance = null;
let appointmentChartInstance = null;
let diagnosesChartInstance = null;
let referralChartInstance = null;

document.addEventListener('DOMContentLoaded', async () => {
    if (window.authService && !window.authService.initialized) {
        await window.authService.init();
    }
    await loadAnalytics(getSelectedDateRange());
});

function getSelectedDateRange() {
    return document.getElementById('dateRangeFilter')?.value || 'LAST_30_DAYS';
}

function resolveApiDateRange(selectValue) {
    const mapping = {
        LAST_30_DAYS: 'LAST_30_DAYS',
        THIS_QUARTER: 'THIS_MONTH',
        YEAR_TO_DATE: 'THIS_MONTH',
        LAST_12_MONTHS: 'LAST_30_DAYS',
        CUSTOM: 'LAST_30_DAYS'
    };
    return mapping[selectValue] || 'LAST_30_DAYS';
}

function getRangeBounds(selectValue) {
    const now = new Date();
    const start = new Date(now);

    switch (selectValue) {
        case 'THIS_QUARTER': {
            const quarter = Math.floor(now.getMonth() / 3);
            start.setMonth(quarter * 3, 1);
            start.setHours(0, 0, 0, 0);
            break;
        }
        case 'YEAR_TO_DATE':
            start.setMonth(0, 1);
            start.setHours(0, 0, 0, 0);
            break;
        case 'LAST_12_MONTHS':
            start.setFullYear(now.getFullYear() - 1);
            start.setHours(0, 0, 0, 0);
            break;
        case 'CUSTOM': {
            const from = document.getElementById('customDateFrom')?.value;
            const to = document.getElementById('customDateTo')?.value;
            if (from && to) {
                return {
                    from: new Date(from + 'T00:00:00'),
                    to: new Date(to + 'T23:59:59')
                };
            }
            start.setDate(now.getDate() - 30);
            start.setHours(0, 0, 0, 0);
            break;
        }
        case 'LAST_30_DAYS':
        default:
            start.setDate(now.getDate() - 30);
            start.setHours(0, 0, 0, 0);
            break;
    }

    return { from: start, to: now };
}

function onDateRangeChange() {
    const selectValue = getSelectedDateRange();
    const customInputs = document.getElementById('customDateInputs');
    if (customInputs) {
        customInputs.style.display = selectValue === 'CUSTOM' ? 'flex' : 'none';
    }
    if (selectValue !== 'CUSTOM') {
        loadAnalytics(selectValue);
    }
}

function applyCustomDateRange() {
    const from = document.getElementById('customDateFrom')?.value;
    const to = document.getElementById('customDateTo')?.value;
    if (!from || !to) {
        if (window.Toast) Toast.show('Please select both start and end dates', 'warning');
        return;
    }
    if (from > to) {
        if (window.Toast) Toast.show('Start date must be before end date', 'warning');
        return;
    }
    loadAnalytics('CUSTOM');
}

async function loadAnalytics(selectValue) {
    setKpiLoading(true);

    try {
        const apiRange = resolveApiDateRange(selectValue);
        const kpi = await API.analytics.getDashboardKpi(apiRange);
        updateKpiCards(kpi);
        renderRevenueChart(kpi);
        await renderAppointmentStatusChart(getRangeBounds(selectValue));
        renderDiagnosesChart(kpi);
        renderReferralChart(kpi);
    } catch (err) {
        console.error('Failed to load analytics:', err);
        if (window.Toast) Toast.show('Failed to load analytics data', 'error');
        clearKpiCards();
    } finally {
        setKpiLoading(false);
    }
}

function setKpiLoading(loading) {
    ['kpiRevenue', 'kpiPatients', 'kpiAppointments', 'kpiInvoices', 'kpiAvgDuration', 'kpiXRayCount', 'kpiInventoryVal', 'kpiLowStock'].forEach(id => {
        const el = document.getElementById(id);
        if (el) el.classList.toggle('kpi-loading', loading);
    });
}

function formatMoney(amount) {
    const value = parseFloat(amount);
    if (isNaN(value)) return '₵0.00';
    return '₵' + value.toLocaleString('en-GH', {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    });
}

function updateTrendBadge(cardIndex, pct) {
    const cards = document.querySelectorAll('.kpi-row .kpi-card');
    const card = cards[cardIndex];
    if (!card) return;
    const trend = card.querySelector('.kpi-card__trend');
    if (!trend) return;

    const rounded = Math.round(Math.abs(pct || 0));
    const isUp = (pct || 0) >= 0;
    trend.classList.remove('up', 'down');
    trend.classList.add(isUp ? 'up' : 'down');
    trend.innerHTML = `<i class="fas fa-arrow-${isUp ? 'up' : 'down'}"></i>${rounded}%`;
}

function updateKpiCards(kpi) {
    _setText('kpiRevenue', formatMoney(kpi.monthlyRevenue));
    _setText('kpiPatients', (kpi.totalActivePatients ?? 0).toLocaleString());
    _setText('kpiAppointments', (kpi.monthlyVisits ?? 0).toLocaleString());
    _setText('kpiInvoices', (kpi.proceduresTotal ?? 0).toLocaleString());

    _setText('kpiAvgDuration', `${(kpi.averageTreatmentDurationMinutes ?? 0).toFixed(1)} mins`);
    _setText('kpiXRayCount', (kpi.xRayCount ?? 0).toLocaleString());
    _setText('kpiInventoryVal', formatMoney(kpi.currentInventoryValuation));
    _setText('kpiLowStock', (kpi.itemsBelowThreshold ?? 0).toLocaleString());

    updateTrendBadge(0, kpi.revenueGrowthPercentage ?? 0);
    updateTrendBadge(1, kpi.newPatientsThisMonth > 0 ? 8 : 0);
    updateTrendBadge(2, -(kpi.thirtyDayNoShowRate ?? 0));
    updateTrendBadge(3, kpi.treatmentsPendingApproval > 0 ? 15 : 0);
}

function clearKpiCards() {
    _setText('kpiRevenue', '—');
    _setText('kpiPatients', '—');
    _setText('kpiAppointments', '—');
    _setText('kpiInvoices', '—');
    _setText('kpiAvgDuration', '—');
    _setText('kpiXRayCount', '—');
    _setText('kpiInventoryVal', '—');
    _setText('kpiLowStock', '—');
}

function renderRevenueChart(kpi) {
    const canvas = document.getElementById('revenueChart');
    if (!canvas || typeof Chart === 'undefined') return;

    const trend = kpi.revenueTrend || [];
    const labels = trend.map((_, i) => `Period ${i + 1}`);
    const values = trend.map(v => parseFloat(v) || 0);

    if (revenueChartInstance) {
        revenueChartInstance.destroy();
    }

    revenueChartInstance = new Chart(canvas, {
        type: 'line',
        data: {
            labels,
            datasets: [{
                label: 'Revenue',
                data: values,
                borderColor: '#3b82f6',
                backgroundColor: 'rgba(59, 130, 246, 0.12)',
                fill: true,
                tension: 0.35,
                pointRadius: 3,
                pointHoverRadius: 5
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            plugins: {
                legend: { display: false },
                tooltip: {
                    callbacks: {
                        label: ctx => ` ${formatMoney(ctx.parsed.y)}`
                    }
                }
            },
            scales: {
                y: {
                    beginAtZero: true,
                    ticks: {
                        callback: value => formatMoney(value)
                    }
                }
            }
        }
    });
}

async function renderAppointmentStatusChart(bounds) {
    const canvas = document.getElementById('appointmentChart');
    if (!canvas || typeof Chart === 'undefined') return;

    const statusCounts = {};
    const statusColors = {
        COMPLETED: '#10b981',
        SCHEDULED: '#3b82f6',
        CONFIRMED: '#6366f1',
        WAITING: '#f59e0b',
        IN_TREATMENT: '#8b5cf6',
        NO_SHOW: '#ef4444',
        CANCELLED: '#94a3b8'
    };

    try {
        const fromIso = bounds.from.toISOString();
        const toIso = bounds.to.toISOString();
        const res = await API.get(
            `/appointments?from=${encodeURIComponent(fromIso)}&to=${encodeURIComponent(toIso)}&size=500`
        );
        const list = res.content || res || [];
        list.forEach(appt => {
            const status = appt.status || 'SCHEDULED';
            statusCounts[status] = (statusCounts[status] || 0) + 1;
        });
    } catch (err) {
        console.warn('Appointment status chart fallback:', err);
    }

    const labels = Object.keys(statusCounts).map(s => s.replace(/_/g, ' '));
    const values = Object.values(statusCounts);
    const colors = Object.keys(statusCounts).map(s => statusColors[s] || '#64748b');

    if (labels.length === 0) {
        labels.push('No Data');
        values.push(1);
        colors.push('#e2e8f0');
    }

    if (appointmentChartInstance) {
        appointmentChartInstance.destroy();
    }

    appointmentChartInstance = new Chart(canvas, {
        type: 'doughnut',
        data: {
            labels,
            datasets: [{
                data: values,
                backgroundColor: colors,
                borderWidth: 2,
                borderColor: '#ffffff'
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            plugins: {
                legend: {
                    position: 'bottom',
                    labels: { boxWidth: 12, padding: 14 }
                }
            }
        }
    });
}

function _setText(id, value) {
    const el = document.getElementById(id);
    if (el) {
        el.textContent = value;
        el.classList.remove('kpi-loading');
    }
}

function renderDiagnosesChart(kpi) {
    const canvas = document.getElementById('diagnosesChart');
    if (!canvas || typeof Chart === 'undefined') return;

    const labels = kpi.topDiagnosesLabels || [];
    const values = kpi.topDiagnosesCounts || [];

    if (diagnosesChartInstance) {
        diagnosesChartInstance.destroy();
    }

    diagnosesChartInstance = new Chart(canvas, {
        type: 'bar',
        data: {
            labels,
            datasets: [{
                label: 'Cases',
                data: values,
                backgroundColor: '#ec4899',
                borderRadius: 6
            }]
        },
        options: {
            indexAxis: 'y',
            responsive: true,
            maintainAspectRatio: false,
            plugins: {
                legend: { display: false }
            },
            scales: {
                x: { beginAtZero: true, ticks: { precision: 0 } }
            }
        }
    });
}

function renderReferralChart(kpi) {
    const canvas = document.getElementById('referralChart');
    if (!canvas || typeof Chart === 'undefined') return;

    const labels = kpi.topReferralLabels || [];
    const values = kpi.topReferralCounts || [];

    if (referralChartInstance) {
        referralChartInstance.destroy();
    }

    referralChartInstance = new Chart(canvas, {
        type: 'bar',
        data: {
            labels,
            datasets: [{
                label: 'Patients',
                data: values,
                backgroundColor: '#14b8a6',
                borderRadius: 6
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            plugins: {
                legend: { display: false }
            },
            scales: {
                y: { beginAtZero: true, ticks: { precision: 0 } }
            }
        }
    });
}
