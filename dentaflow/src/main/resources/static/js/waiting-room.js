/**
 * DentaFlow — Waiting Room Queue Management
 */
const queue = (() => {
    let queueData = [];
    let pollInterval = null;

    let stompClient = null;

    async function init() {
        if (window.authService && !window.authService.initialized) {
            await window.authService.init();
        }
        await loadQueue();
        await loadStats();
        await loadTodayAppointments();
        
        // Connect WebSocket for real-time queue syncing
        connectWebSocket();

        // Fallback polling
        pollInterval = setInterval(() => {
            loadQueue();
            loadStats();
        }, 15000);
    }

    function connectWebSocket() {
        if (typeof SockJS !== 'undefined' && typeof Stomp !== 'undefined') {
            const socket = new SockJS('/ws');
            stompClient = Stomp.over(socket);
            stompClient.debug = null; // disable debug logs

            stompClient.connect({}, function (frame) {
                console.log('Connected to Queue WebSocket');
                stompClient.subscribe('/topic/queue', function (message) {
                    // Queue changed, fetch updates
                    loadQueue();
                    loadStats();
                    loadTodayAppointments();
                });
            }, function (error) {
                console.log("WebSocket Disconnected. Reconnecting in 5s...");
                setTimeout(connectWebSocket, 5000);
            });
        }
    }

    async function loadQueue() {
        try {
            queueData = await API.get('/queue/current');
            renderQueue();
        } catch (e) {
            console.error('Failed to load queue:', e);
        }
    }

    async function loadStats() {
        try {
            const stats = await API.get('/queue/stats');
            document.getElementById('statWaiting').textContent = stats.patientsWaiting || 0;
            document.getElementById('statInProgress').textContent = stats.patientsInProgress || 0;
            document.getElementById('statCompleted').textContent = stats.patientsCompletedToday || 0;
            document.getElementById('statAvgWait').textContent = stats.averageWaitTimeMinutes != null
                ? Math.round(stats.averageWaitTimeMinutes) : '--';
        } catch (e) {
            console.error('Failed to load stats:', e);
        }
    }

    function renderQueue() {
        // Separate patients into different sections
        const waitingPatients = queueData.filter(q => q.status === 'CHECKED_IN' || q.status === 'CALLED');
        const inProgressPatients = queueData.filter(q => q.status === 'IN_PROGRESS');
        const completedPatients = queueData.filter(q => q.status === 'COMPLETED');

        // Update stats
        const statWaiting = document.getElementById('statWaiting');
        const statInProgress = document.getElementById('statInProgress');
        
        if (statWaiting) statWaiting.textContent = waitingPatients.length;
        if (statInProgress) statInProgress.textContent = inProgressPatients.length;

        // Render Currently Waiting list
        renderWaitingList(waitingPatients);
        
        // Render In Progress Treatment list
        renderInProgressList(inProgressPatients);
    }

    function renderWaitingList(waitingPatients) {
        const container = document.getElementById('simplifiedQueue');
        const waitingLabel = document.getElementById('waitingCountLabel');
        
        if (waitingLabel) waitingLabel.textContent = `${waitingPatients.length} patient${waitingPatients.length !== 1 ? 's' : ''}`;
        
        if (!container) return;

        if (waitingPatients.length === 0) {
            container.innerHTML = `<div class="empty-col"><i class="fas fa-couch"></i>No patients currently waiting</div>`;
            return;
        }

        container.innerHTML = waitingPatients.map(item => {
            const initials = getInitials(item.patientFirstName, item.patientLastName);
            const waitTime = item.checkInTime ? getMinutesSince(item.checkInTime) : '?';
            
            let statusBadge = '';
            if (item.status === 'CALLED') {
                statusBadge = `<span style="background: #fef3c7; color: #92400e; padding: 6px 12px; border-radius: 8px; font-size: 0.78rem; font-weight: 700;">Called</span>`;
            } else {
                statusBadge = `<span style="background: #f3f4f6; color: #4b5563; padding: 6px 12px; border-radius: 8px; font-size: 0.78rem; font-weight: 700;">Waiting ${waitTime} min</span>`;
            }

            return `<div class="waiting-item">
                <div class="waiting-item-info">
                    <div class="waiting-item-avatar">${initials}</div>
                    <div>
                        <div class="waiting-item-name">${item.patientFirstName || ''} ${item.patientLastName || ''}</div>
                        <div class="waiting-item-meta">
                            ${item.xRayOnly ? `<span style="background:#8b5cf6;color:white;padding:2px 6px;border-radius:4px;font-size:0.7rem;margin-right:6px;"><i class="fas fa-x-ray"></i> X-RAY</span>` : ''}
                            Position #${item.queuePosition || '?'} · ${item.dentistName ? 'Dr. ' + item.dentistName : ''}
                        </div>
                    </div>
                </div>
                <div style="display:flex;align-items:center;gap:12px;">
                    ${statusBadge}
                </div>
            </div>`;
        }).join('');
    }

    function renderInProgressList(inProgressPatients) {
        const container = document.getElementById('inProgressQueue');
        const inProgressLabel = document.getElementById('inProgressCountLabel');
        
        if (inProgressLabel) inProgressLabel.textContent = `${inProgressPatients.length} patient${inProgressPatients.length !== 1 ? 's' : ''}`;
        
        if (!container) return;

        if (inProgressPatients.length === 0) {
            container.innerHTML = `<div class="empty-col"><i class="fas fa-tooth"></i>No patients currently in treatment</div>`;
            return;
        }

        container.innerHTML = inProgressPatients.map(item => {
            const initials = getInitials(item.patientFirstName, item.patientLastName);
            const waitTime = item.checkInTime ? getMinutesSince(item.checkInTime) : '?';
            
            const statusBadge = `<span style="background: #15803d; color: #ffffff; padding: 6px 12px; border-radius: 8px; font-size: 0.78rem; font-weight: 700;"><i class="fas fa-tooth"></i> In Treatment</span>`;

            return `<div class="waiting-item" style="border-left: 4px solid #15803d;">
                <div class="waiting-item-info">
                    <div class="waiting-item-avatar" style="background: linear-gradient(135deg, #15803d, #16a34a);">${initials}</div>
                    <div>
                        <div class="waiting-item-name">${item.patientFirstName || ''} ${item.patientLastName || ''}</div>
                        <div class="waiting-item-meta">
                            ${item.xRayOnly ? `<span style="background:#8b5cf6;color:white;padding:2px 6px;border-radius:4px;font-size:0.7rem;margin-right:6px;"><i class="fas fa-x-ray"></i> X-RAY</span>` : ''}
                            ${item.dentistName ? 'Dr. ' + item.dentistName : ''} · Checked in ${waitTime} min ago
                        </div>
                    </div>
                </div>
                <div style="display:flex;align-items:center;gap:12px;">
                    ${statusBadge}
                </div>
            </div>`;
        }).join('');
    }

    function getInitials(first, last) {
        return ((first || '?')[0] + (last || '?')[0]).toUpperCase();
    }

    function getMinutesSince(isoStr) {
        if (!isoStr) return 0;
        const diff = Date.now() - new Date(isoStr).getTime();
        return Math.max(0, Math.round(diff / 60000));
    }

    async function loadTodayAppointments() {
        const container = document.getElementById('todayAppointments');
        const formatDateISO = (date) => {
            const y = date.getFullYear();
            const m = String(date.getMonth() + 1).padStart(2, '0');
            const d = String(date.getDate()).padStart(2, '0');
            return `${y}-${m}-${d}T00:00:00`;
        };

        try {
            const from = formatDateISO(new Date());
            const to = formatDateISO(new Date(Date.now() + 86400000));
            const appointments = await API.get(`/appointments?from=${from}&to=${to}`);
            const list = Array.isArray(appointments) ? appointments : (appointments.content || []);

            if (list.length === 0) {
                container.innerHTML = '<div class="empty-col"><i class="fas fa-calendar-check"></i>No appointments scheduled for today.</div>';
                return;
            }

            // Filter to SCHEDULED/CONFIRMED only AND not already in queue
            const checkedInPatientIds = new Set(queueData.map(q => q.patientId));
            const eligible = list.filter(a => {
                const isScheduled = ['SCHEDULED', 'CONFIRMED'].includes(a.status);
                const notInQueue = !checkedInPatientIds.has(a.patientId);
                return isScheduled && notInQueue;
            });
            
            if (eligible.length === 0) {
                container.innerHTML = '<div class="empty-col"><i class="fas fa-check-circle"></i>All today\'s appointments are checked in or completed.</div>';
                return;
            }

            container.innerHTML = eligible.map(a => {
                const initials = getInitials(a.patientFirstName || a.patientName, a.patientLastName || '');
                const name = a.patientName || `${a.patientFirstName || ''} ${a.patientLastName || ''}`;
                const time = a.startTime ? new Date(a.startTime).toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' }) : '—';
                const dentistName = a.dentistName || 'Unassigned';

                return `<div class="appt-checkin-item">
                    <div class="appt-info">
                        <div class="appt-avatar">${initials}</div>
                        <div>
                            <div style="font-weight:700;font-size:0.88rem;">${Utils.escapeHtml(name)}</div>
                            <div style="font-size:0.78rem;color:var(--text-secondary);">
                                <i class="fas fa-clock"></i> ${time} &bull; <i class="fas fa-user-md"></i> ${Utils.escapeHtml(dentistName)}
                                ${a.xRayOnly ? `<span class="badge" style="background:#8b5cf6;color:white;margin-left:4px;font-size:0.65rem;border-radius:4px;padding:2px 6px;"><i class="fas fa-x-ray"></i> X-RAY</span>` : ''}
                            </div>
                        </div>
                    </div>
                    <button class="btn-patient-arrived btn btn-primary btn-sm" onclick="queue.startProcedureFromWalkIn('${a.id}', '${Utils.escapeHtml(name)}')">
                        <i class="fas fa-play-circle"></i> Start Treatment
                    </button>
                </div>`;
            }).join('');
        } catch (e) {
            container.innerHTML = '<div class="empty-col"><i class="fas fa-exclamation-triangle"></i>Failed to load appointments.</div>';
            console.error('Failed to load today appointments:', e);
        }
    }

    // ── Actions ──

    async function checkIn(appointmentId, patientName) {
        try {
            await API.post('/queue/check-in', { appointmentId });
            Toast.show(`${patientName || 'Patient'} checked in successfully!`, 'success');
            loadQueue();
            loadStats();
            loadTodayAppointments();
        } catch (e) { /* Toast handled by API */ }
    }

    async function startProcedureFromWalkIn(appointmentId, patientName) {
        try {
            const checkInDto = await API.post('/queue/check-in', { appointmentId });
            await API.put(`/queue/${checkInDto.id}/start`);
            Toast.show(`${patientName || 'Patient'} treatment started!`, 'success');
            loadQueue();
            loadStats();
            loadTodayAppointments();
        } catch (e) { /* Toast handled by API */ }
    }


    async function callPatient(id) {
        try {
            await API.put(`/queue/${id}/call`);
            Toast.show('Patient called!', 'success');
            loadQueue();
        } catch (e) { /* Toast handled by API */ }
    }

    async function startVisit(id) {
        try {
            await API.put(`/queue/${id}/start`);
            Toast.show('Visit started.', 'success');
            loadQueue();
            loadStats();
        } catch (e) { /* Toast handled by API */ }
    }

    async function completeVisit(id) {
        try {
            await API.put(`/queue/${id}/complete`);
            Toast.show('Visit completed!', 'success');
            loadQueue();
            loadStats();
            loadTodayAppointments();
        } catch (e) { /* Toast handled by API */ }
    }

    async function markNoShow(id) {
        if (!confirm('Mark this patient as No Show?')) return;
        try {
            await API.put(`/queue/${id}/no-show`);
            Toast.show('Marked as no-show.', 'success');
            loadQueue();
            loadStats();
            loadTodayAppointments();
        } catch (e) { /* Toast handled by API */ }
    }

    function isOutsideWorkingHours() {
        const now = new Date();
        const hour = now.getHours();
        return hour < 8 || hour >= 16;
    }

    async function openQuickWalkInModal() {
        // Reset form
        const qwForm = document.getElementById('qwForm');
        if (qwForm) qwForm.reset();
        
        document.getElementById('qwIsEmergency').checked = false;
        document.getElementById('qwEmergencyGroup').style.display = 'none';
        document.getElementById('qwEmergencyReason').value = '';

        // Check working hours and show warning if outside
        const warningEl = document.getElementById('qwOutOfHoursWarning');
        const emergencyCheckbox = document.getElementById('qwIsEmergency');
        const emergencyGroup = document.getElementById('qwEmergencyGroup');

        if (isOutsideWorkingHours()) {
            if (warningEl) warningEl.style.display = 'block';
            if (emergencyCheckbox) emergencyCheckbox.checked = true;
            if (emergencyGroup) emergencyGroup.style.display = 'block';
        } else {
            if (warningEl) warningEl.style.display = 'none';
        }
        
        try {
            // Load dentists
            const dentists = await API.get('/admin/staff/dentists');
            const select = document.getElementById('qwDentistSelect');
            select.innerHTML = '<option value="">-- Choose Provider --</option>' + 
                dentists.map(d => `<option value="${d.id}">Dr. ${d.firstName} ${d.lastName}</option>`).join('');
            
            Modal.open('quickWalkInModal');
        } catch (e) {
            Toast.show('Failed to load dentists list', 'error');
        }
    }

    async function submitQuickWalkIn() {
        const walkInPayload = {
            firstName: document.getElementById('qwFirstName').value.trim(),
            lastName: document.getElementById('qwLastName').value.trim(),
            dateOfBirth: document.getElementById('qwDob').value || null,
            gender: document.getElementById('qwGender').value || null,
            phone: document.getElementById('qwPhone').value.trim(),
            email: document.getElementById('qwEmail').value.trim() || null,
            address: document.getElementById('qwAddress').value.trim() || null,
            nationality: document.getElementById('qwNationality').value.trim() || null,
            occupation: document.getElementById('qwOccupation').value.trim() || null,
            emergencyContact: document.getElementById('qwEmergencyContact').value.trim() || null,
            referralSource: document.getElementById('qwReferral').value.trim() || null,
            dentistId: document.getElementById('qwDentistSelect').value,
            xRayOnly: document.getElementById('qwXRayOnly').checked,
            isEmergency: document.getElementById('qwIsEmergency').checked,
            emergencyReason: document.getElementById('qwEmergencyReason').value.trim() || null,
            reasonForVisit: document.getElementById('qwReasonForVisit').value.trim(),
            notes: document.getElementById('qwNotes').value.trim() || null
        };

        if (!walkInPayload.firstName || !walkInPayload.lastName || !walkInPayload.phone || !walkInPayload.dentistId || !walkInPayload.reasonForVisit) {
            Toast.show('Please fill in required fields (Name, Phone, Dentist, Reason)', 'warning');
            return;
        }

        // Block submission outside working hours without emergency flag
        if (isOutsideWorkingHours() && !walkInPayload.isEmergency) {
            Toast.show('Walk-in is outside working hours (8 AM – 4 PM). Please mark as Emergency to proceed.', 'warning');
            return;
        }

        if (walkInPayload.isEmergency && !walkInPayload.emergencyReason) {
            Toast.show('Please provide a reason for the emergency override', 'warning');
            return;
        }

        // Check for duplicate email before submission
        if (walkInPayload.email) {
            try {
                const existingPatients = await API.get(`/patients?keyword=${encodeURIComponent(walkInPayload.email)}&size=5`);
                const patients = existingPatients.content || existingPatients || [];
                const emailExists = patients.some(p => p.email && p.email.toLowerCase() === walkInPayload.email.toLowerCase() && p.phone !== walkInPayload.phone);

                if (emailExists) {
                    Toast.show('A patient with this email already exists under a different phone number.', 'error');
                    return;
                }
            } catch (err) {
                console.error('Email validation check failed:', err);
                // Continue with submission if check fails
            }
        }

        const btn = document.getElementById('qwSubmitBtn');
        btn.disabled = true;
        btn.innerHTML = '<i class="fas fa-spinner fa-spin"></i> Processing...';

        try {
            const result = await API.post('/queue/walk-in', walkInPayload);
            Toast.show('Walk-in patient checked in successfully!', 'success');
            Modal.close('quickWalkInModal');
            document.getElementById('qwForm').reset();
            loadQueue();
            loadStats();
            loadTodayAppointments();
        } catch (e) {
            // Error handled by API
        } finally {
            btn.disabled = false;
            btn.innerHTML = '<i class="fas fa-check"></i> Check In';
        }
    }

    // Emergency checkbox handler
    document.addEventListener('DOMContentLoaded', () => {
        const emergencyCheckbox = document.getElementById('qwIsEmergency');
        const emergencyGroup = document.getElementById('qwEmergencyGroup');

        if (emergencyCheckbox && emergencyGroup) {
            emergencyCheckbox.addEventListener('change', () => {
                emergencyGroup.style.display = emergencyCheckbox.checked ? 'block' : 'none';
                if (!emergencyCheckbox.checked) {
                    document.getElementById('qwEmergencyReason').value = '';
                }
            });
        }
    });

    // Public API
    return {
        init,
        checkIn,
        startProcedureFromWalkIn,
        callPatient,
        startVisit,
        completeVisit,
        markNoShow,
        openQuickWalkInModal,
        submitQuickWalkIn,
        loadTodayAppointments,
        loadQueue,
    };
})();

// Initialize on page load
document.addEventListener('DOMContentLoaded', () => {
    queue.init();
});

// Expose to global scope
window.queue = queue;