/**
 * DentaFlow — Dashboard Logic
 * Loads metric cards (patients, no-shows, pending invoices, completion rate)
 * and today's appointment schedule table.
 */

const Dashboard = (() => {

    document.addEventListener('DOMContentLoaded', async () => {
        if (window.authService && !window.authService.initialized) {
            await window.authService.init();
        }
        loadMetrics();
        loadSchedule();
    });

    // ─── Metrics ─────────────────────────────────────────────────────────────

    async function loadMetrics() {
        try {
            const stats = await API.get('/dashboard/stats');
            _setMetric('totalPatientsMetric', stats.totalPatients ?? 0);
            _setMetric('newPatients',          stats.newPatientsThisMonth ?? 0);
            _setMetric('noShowMetric',         stats.noShowsLast30Days ?? 0);
            _setText ('noShowRate',            (stats.noShowRate ?? 0) + '%');
            _setMetric('pendingMetric',        stats.pendingApprovalCount ?? 0);
            _setMetric('completionMetric',     (stats.completionRate ?? 0) + '%');
            _setMetric('completedAppts',       stats.completedToday ?? 0);
        } catch (err) {
            console.warn('Dashboard stats unavailable, falling back to individual calls:', err);
            _loadMetricsFallback();
        }
    }

    async function _loadMetricsFallback() {
        // Total patients
        try {
            const patients = await API.get('/patients?size=1&page=0');
            _setMetric('totalPatientsMetric', patients.totalElements ?? 0);
        } catch (e) { _setMetric('totalPatientsMetric', '—'); }

        // Billing pending approval
        try {
            const billingStats = await API.get('/billing/invoices/stats');
            _setMetric('pendingMetric', billingStats.pendingApprovalCount ?? billingStats.pendingCount ?? 0);
        } catch (e) { _setMetric('pendingMetric', '—'); }

        // Today's completion rate + no-shows
        try {
            const range = _getTodayRange();
            const res = await API.get(`/appointments?from=${encodeURIComponent(range.from)}&to=${encodeURIComponent(range.to)}&size=200`);
            const list = res.content || res || [];
            const total     = list.length;
            const completed = list.filter(a => a.status === 'COMPLETED').length;
            const noShows   = list.filter(a => a.status === 'NO_SHOW').length;
            const rate      = total > 0 ? Math.round((completed / total) * 100) : 0;
            const noShowRate = total > 0 ? Math.round((noShows / total) * 100) : 0;
            _setMetric('completionMetric', rate + '%');
            _setMetric('completedAppts',  completed);
            _setMetric('noShowMetric',    noShows);
            _setText ('noShowRate',       noShowRate + '%');
        } catch (e) {
            _setMetric('completionMetric', '—');
            _setMetric('noShowMetric',     '—');
        }
    }

    // ─── Today's Schedule ─────────────────────────────────────────────────────

    async function loadSchedule() {
        const tbody = document.getElementById('scheduleTableBody');
        if (!tbody) return;

        try {
            const range = _getTodayRange();

            const isDentist = window.authService &&
                window.authService.isDentist() &&
                !window.authService.isSuperAdmin() &&
                !window.authService.isClinicAdmin();

            const res = await API.get(`/appointments?from=${encodeURIComponent(range.from)}&to=${encodeURIComponent(range.to)}&size=200`);
            let appointments = res.content || res || [];

            if (isDentist) {
                const me = window.authService.getCurrentUser();
                if (me) {
                    appointments = appointments.filter(a =>
                        a.dentistUsername === me.username || a.dentistId === me.id
                    );
                }
            }

            appointments.sort((a, b) => new Date(a.startTime) - new Date(b.startTime));

            if (appointments.length === 0) {
                tbody.innerHTML = `
                    <tr>
                        <td colspan="7">
                            <div class="empty-state">
                                <div class="empty-icon">📅</div>
                                <p style="color:#64748b;font-weight:600;">No appointments scheduled for today</p>
                            </div>
                        </td>
                    </tr>`;
                return;
            }

            tbody.innerHTML = appointments.map(appt => _renderRow(appt)).join('');

        } catch (err) {
            console.error('Failed to load schedule:', err);
            tbody.innerHTML = `<tr class="loader-row"><td colspan="8">Failed to load schedule. Please refresh.</td></tr>`;
        }
    }

    function _renderRow(appt) {
        const initials   = _initials(appt.patientName);
        const timeStr    = _formatTime(appt.startTime);
        const statusClass = `status-${appt.status || 'SCHEDULED'}`;
        const statusLabel = (appt.status || 'SCHEDULED').replace(/_/g, ' ');

        const canCheckIn = window.authService &&
            window.authService.hasAnyRole('SUPER_ADMIN', 'CLINIC_ADMIN', 'RECEPTIONIST');
        const canTreat   = window.authService &&
            window.authService.hasAnyRole('SUPER_ADMIN', 'CLINIC_ADMIN', 'DENTIST');

        const awaitingArrival = ['SCHEDULED', 'CONFIRMED'].includes(appt.status);
        const awaitingTreatment = ['WAITING'].includes(appt.status);
        const inTreatment = ['IN_TREATMENT', 'IN_PROGRESS'].includes(appt.status);

        let actionHtml = `<a href="/appointments.html" class="view-link">View →</a>`;

        if (canCheckIn && awaitingArrival) {
            actionHtml = `
                <button class="btn-patient-arrived" onclick="Dashboard.markArrived('${appt.id}')">
                    <i class="fas fa-user-check"></i> Arrived
                </button>`;
        } else if (canTreat && awaitingTreatment) {
            actionHtml = `
                <button class="btn-start-treatment" onclick="Dashboard.startTreatment('${appt.id}')">
                    <i class="fas fa-play"></i> Start Treatment
                </button>`;
        } else if (canTreat && inTreatment) {
            actionHtml = `
                <button class="btn-end-treatment" onclick="Dashboard.endTreatment('${appt.id}')">
                    <i class="fas fa-stop"></i> End Treatment
                </button>`;
        }

        let treatmentTimeHtml = "—";
        if (appt.treatmentStartTime) {
            const start = new Date(appt.treatmentStartTime);
            const startFormatted = start.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
            if (appt.treatmentEndTime) {
                const end = new Date(appt.treatmentEndTime);
                const endFormatted = end.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
                const durationMinutes = Math.round((end - start) / 60000);
                treatmentTimeHtml = `${startFormatted} - ${endFormatted} (${durationMinutes} mins)`;
            } else {
                treatmentTimeHtml = `${startFormatted} - In Progress`;
            }
        }

        return `
            <tr>
                <td>
                    <div class="patient-cell">
                        <div class="appointment-avatar">${_escapeHtml(initials)}</div>
                        <div>
                            <div class="patient-name">${_escapeHtml(appt.patientName || '—')}</div>
                            <div class="patient-sub">${_escapeHtml(appt.reason || '')}</div>
                        </div>
                    </div>
                </td>
                <td><div class="time-cell">🕐 ${_escapeHtml(timeStr)}</div></td>
                <td>${_escapeHtml(appt.dentistName || '—')}</td>
                <td>${_escapeHtml(appt.roomName || '—')}</td>
                <td>${_escapeHtml(appt.reason || '—')}</td>
                <td style="font-weight: 500; font-size: 0.85rem; color: var(--text-secondary);">${treatmentTimeHtml}</td>
                <td><span class="status-badge ${statusClass}">${_escapeHtml(statusLabel)}</span></td>
                <td>${actionHtml}</td>
            </tr>`;
    }

    // ─── Actions ──────────────────────────────────────────────────────────────

    async function markArrived(appointmentId) {
        try {
            await API.put(`/appointments/${appointmentId}/status`, { status: 'WAITING' });
            if (window.Toast) Toast.show('Patient marked as arrived', 'success');
            loadSchedule();
        } catch (err) {
            console.error('Failed to mark arrived:', err);
            if (window.Toast) Toast.show('Failed to update status', 'error');
        }
    }

    async function startTreatment(appointmentId) {
        try {
            await API.put(`/appointments/${appointmentId}/status`, { status: 'IN_TREATMENT' });
            if (window.Toast) Toast.show('Treatment started', 'success');
            window.location.href = `/clinical-notes.html?appointmentId=${appointmentId}`;
        } catch (err) {
            console.error('Failed to start treatment:', err);
            if (window.Toast) Toast.show('Failed to start treatment', 'error');
        }
    }

    async function endTreatment(appointmentId) {
        if (!confirm("Are you sure you want to end treatment for this patient?")) return;
        try {
            await API.put(`/appointments/${appointmentId}/status`, { status: 'COMPLETED' });
            if (window.Toast) Toast.show('Treatment completed successfully', 'success');
            refreshSchedule();
        } catch (err) {
            console.error('Failed to end treatment:', err);
            if (window.Toast) Toast.show('Failed to end treatment', 'error');
        }
    }

    function refreshSchedule() {
        loadSchedule();
        loadMetrics();
    }

    // ─── Internal Helpers ─────────────────────────────────────────────────────

    function _setMetric(id, value) {
        const el = document.getElementById(id);
        if (!el) return;
        el.classList.remove('loading');
        el.textContent = value;
    }

    function _setText(id, value) {
        const el = document.getElementById(id);
        if (el) el.textContent = value;
    }

    function _initials(name) {
        if (!name) return '?';
        const parts = name.trim().split(' ');
        return (parts[0][0] + (parts[1] ? parts[1][0] : '')).toUpperCase();
    }

    function _formatTime(dateStr) {
        if (!dateStr) return '—';
        try {
            return new Date(dateStr).toLocaleTimeString('en-US', {
                hour: 'numeric', minute: '2-digit', hour12: true
            });
        } catch (e) { return dateStr; }
    }

    function _escapeHtml(str) {
        if (!str) return '';
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function _getTodayRange() {
        const now = new Date();
        const yyyy = now.getFullYear();
        const mm = String(now.getMonth() + 1).padStart(2, '0');
        const dd = String(now.getDate()).padStart(2, '0');
        return {
            from: `${yyyy}-${mm}-${dd}T00:00:00`,
            to: `${yyyy}-${mm}-${dd}T23:59:59`
        };
    }

    return { loadMetrics, loadSchedule, refreshSchedule, markArrived, startTreatment, endTreatment };

})();

// filterScheduleTable is called inline from index.html: onkeyup="filterScheduleTable()"
function filterScheduleTable() {
    const query = (document.getElementById('globalSearch')?.value || '').toLowerCase();
    document.querySelectorAll('#scheduleTableBody tr').forEach(row => {
        row.style.display = row.textContent.toLowerCase().includes(query) ? '' : 'none';
    });
}
