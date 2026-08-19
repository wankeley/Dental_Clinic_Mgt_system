/**
 * DentaFlow — Staff Scheduling Module
 */
const scheduling = (() => {
    let dentists = [];
    let selectedDentistId = 'all';
    let currentWeekStart = getMonday(new Date());
    let shifts = [];
    let availability = [];
    let timeOffs = [];
    let currentUser = null;
    let userRole = null;

    function getMonday(d) {
        const date = new Date(d);
        const day = date.getDay();
        const diff = date.getDate() - day + (day === 0 ? -6 : 1);
        date.setDate(diff);
        date.setHours(0, 0, 0, 0);
        return date;
    }

    function formatDate(d) {
        return d.toISOString().split('T')[0];
    }

    function formatDateDisplay(d) {
        return d.toLocaleDateString('en-US', { month: 'short', day: 'numeric' });
    }

    async function init() {
        // Ensure auth is initialized
        if (window.authService && !window.authService.initialized) {
            await window.authService.init();
        }
        
        currentUser = window.authService.getCurrentUser();
        userRole = window.authService.getHighestRole();
        
        await loadDentists();
        setupRoleBasedUI();
        initViewToggle();
        renderCalendar();
        loadWeekData();
        loadTimeOff();
    }

    function setupRoleBasedUI() {
        const welcomeTitle = document.getElementById('welcomeTitle');
        const welcomeText = document.getElementById('welcomeText');
        const welcomeIcon = document.getElementById('welcomeIcon');
        const headerActions = document.getElementById('headerActions');
        const viewToggle = document.getElementById('viewToggle');
        const dentistFilterSection = document.getElementById('dentistFilterSection');
        const adminToolsCard = document.getElementById('adminToolsCard');
        const requestTimeOffBtn = document.getElementById('requestTimeOffBtn');
        const thStaffMember = document.getElementById('thStaffMember');
        const thActions = document.getElementById('thActions');
        const availDentistGroup = document.getElementById('availDentistGroup');
        const timeOffDentistGroup = document.getElementById('timeOffDentistGroup');

        if (userRole === 'DENTIST' && dentistFilterSection) {
            dentistFilterSection.style.display = 'none';
            selectedDentistId = currentUser.id;
            if (availDentistGroup) availDentistGroup.style.display = 'none';
            if (timeOffDentistGroup) timeOffDentistGroup.style.display = 'none';
        }

        if (userRole === 'DENTIST') {
            if (welcomeTitle) welcomeTitle.textContent = 'My Schedule';
            if (welcomeText) welcomeText.textContent = 'Manage your weekly availability, view assigned shifts, and request time off.';
            if (welcomeIcon) welcomeIcon.innerHTML = '<i class="fas fa-user-clock"></i>';
            if (headerActions) {
                headerActions.innerHTML = `
                <button class="btn btn-primary" onclick="Modal.open('timeOffModal')">
                    <i class="fas fa-calendar-minus"></i> Request Time Off
                </button>`;
            }
            if (viewToggle) {
                viewToggle.innerHTML = `
                <button class="active" data-view="calendar" title="View your shifts"><i class="fas fa-calendar-alt" style="margin-right:4px;"></i> My Shifts</button>
                <button data-view="myAvailability" title="Set your weekly availability"><i class="fas fa-clock" style="margin-right:4px;"></i> My Availability</button>
                <button data-view="timeoff" title="View your time-off requests"><i class="fas fa-calendar-minus" style="margin-right:4px;"></i> Time Off</button>`;
            }
            if (adminToolsCard) adminToolsCard.style.display = 'none';
            if (requestTimeOffBtn) requestTimeOffBtn.style.display = 'block';
            if (thStaffMember) thStaffMember.style.display = 'none';
            if (thActions) thActions.style.display = 'none';
        } else if (userRole === 'RECEPTIONIST') {
            if (welcomeTitle) welcomeTitle.textContent = 'Team Schedule';
            if (welcomeText) welcomeText.textContent = 'View the team\'s schedule to help with patient bookings and appointments.';
            if (welcomeIcon) welcomeIcon.innerHTML = '<i class="fas fa-users"></i>';
            if (headerActions) headerActions.innerHTML = '';
            if (viewToggle) {
                viewToggle.innerHTML = `
                <button class="active" data-view="calendar" title="View team calendar"><i class="fas fa-calendar-alt" style="margin-right:4px;"></i> Calendar</button>
                <button data-view="timeoff" title="View time-off requests"><i class="fas fa-calendar-minus" style="margin-right:4px;"></i> Time Off</button>`;
            }
            if (adminToolsCard) adminToolsCard.style.display = 'none';
            if (requestTimeOffBtn) requestTimeOffBtn.style.display = 'none';
            if (thStaffMember) thStaffMember.style.display = 'table-cell';
            if (thActions) thActions.style.display = 'none';
        } else {
            if (welcomeTitle) welcomeTitle.textContent = 'Staff Scheduling';
            if (welcomeText) welcomeText.textContent = 'Manage dentist availability, generate shifts, and approve time-off requests.';
            if (welcomeIcon) welcomeIcon.innerHTML = '<i class="fas fa-calendar-alt"></i>';
            if (headerActions) {
                headerActions.innerHTML = `
                <button class="btn btn-secondary" onclick="Modal.open('availabilityModal')">
                    <i class="fas fa-clock"></i> Set Availability
                </button>`;
            }
            if (viewToggle) {
                viewToggle.innerHTML = `
                <button class="active" data-view="calendar" title="View shifts calendar"><i class="fas fa-calendar-alt" style="margin-right:4px;"></i> Calendar</button>
                <button data-view="availability" title="Manage weekly availability templates"><i class="fas fa-clock" style="margin-right:4px;"></i> Availability</button>
                <button data-view="timeoff" title="View and manage time-off requests"><i class="fas fa-calendar-minus" style="margin-right:4px;"></i> Time Off</button>`;
            }
            if (adminToolsCard) adminToolsCard.style.display = 'flex';
            if (requestTimeOffBtn) requestTimeOffBtn.style.display = 'none';
            if (thStaffMember) thStaffMember.style.display = 'table-cell';
            if (thActions) thActions.style.display = 'table-cell';
        }
    }

    async function loadDentists() {
        try {
            const allDentists = await API.staff.getDentists();
            
            if (userRole === 'DENTIST') {
                dentists = allDentists.filter(d => d.id === currentUser.id);
                selectedDentistId = currentUser.id;
            } else {
                dentists = allDentists;
                selectedDentistId = 'all';
            }

            renderDentistSelector();
            populateDentistDropdowns();
        } catch (e) {
            console.error('Failed to load dentists:', e);
        }
    }

    function renderDentistSelector() {
        const container = document.getElementById('dentistSelector');
        container.innerHTML = `<div class="dentist-chip active" data-id="all" onclick="scheduling.selectDentist('all')">All Dentists</div>`;
        dentists.forEach(d => {
            const initials = ((d.firstName || '')[0] + (d.lastName || '')[0]).toUpperCase();
            container.innerHTML += `
                <div class="dentist-chip" data-id="${d.id}" onclick="scheduling.selectDentist('${d.id}')">
                    <div class="chip-avatar">${initials}</div>
                    Dr. ${d.lastName || d.firstName}
                </div>`;
        });
    }

    function selectDentist(id) {
        selectedDentistId = id;
        document.querySelectorAll('.dentist-chip').forEach(c => {
            c.classList.toggle('active', c.dataset.id === id);
        });
        loadWeekData();
        loadAvailability();
    }

    function populateDentistDropdowns() {
        ['shiftDentist', 'availDentist', 'timeOffDentist'].forEach(selectId => {
            const el = document.getElementById(selectId);
            if (!el) return;
            
            // For dentists, auto-select themselves and hide the dropdown (handled in setupRoleBasedUI)
            if (userRole === 'DENTIST' && (selectId === 'availDentist' || selectId === 'timeOffDentist')) {
                el.innerHTML = `<option value="${currentUser.id}">Dr. ${currentUser.firstName} ${currentUser.lastName}</option>`;
                el.value = currentUser.id;
            } else {
                el.innerHTML = dentists.map(d =>
                    `<option value="${d.id}">Dr. ${d.firstName} ${d.lastName}</option>`
                ).join('');
            }
        });
    }

    function initViewToggle() {
        document.querySelectorAll('#viewToggle button').forEach(btn => {
            btn.addEventListener('click', () => {
                document.querySelectorAll('#viewToggle button').forEach(b => b.classList.remove('active'));
                btn.classList.add('active');
                const view = btn.dataset.view;
                
                // Hide all views first
                document.getElementById('calendarView').style.display = 'none';
                const myAvailabilityView = document.getElementById('myAvailabilityView');
                if (myAvailabilityView) myAvailabilityView.style.display = 'none';
                const availabilityView = document.getElementById('availabilityView');
                if (availabilityView) availabilityView.style.display = 'none';
                document.getElementById('timeOffView').style.display = 'none';
                
                // Show selected view
                if (view === 'calendar') {
                    document.getElementById('calendarView').style.display = '';
                } else if (view === 'myAvailability') {
                    document.getElementById('myAvailabilityView').style.display = '';
                    loadMyAvailability();
                } else if (view === 'availability') {
                    document.getElementById('availabilityView').style.display = '';
                    loadAvailability();
                } else if (view === 'timeoff') {
                    document.getElementById('timeOffView').style.display = '';
                    loadTimeOff();
                }
            });
        });
    }

    function renderCalendar() {
        const grid = document.getElementById('calendarGrid');
        const days = ['', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
        const today = new Date();
        today.setHours(0, 0, 0, 0);

        // Update week label
        const weekEnd = new Date(currentWeekStart);
        weekEnd.setDate(weekEnd.getDate() + 6);
        document.getElementById('weekLabel').textContent =
            `${formatDateDisplay(currentWeekStart)} - ${formatDateDisplay(weekEnd)}, ${weekEnd.getFullYear()}`;

        // Headers with dates
        let html = '';
        for (let i = 0; i < 8; i++) {
            if (i === 0) {
                html += `<div class="cal-header"></div>`;
            } else {
                const d = new Date(currentWeekStart);
                d.setDate(d.getDate() + i - 1);
                const isToday = d.getTime() === today.getTime();
                html += `<div class="cal-header ${isToday ? 'today' : ''}">
                    ${days[i]}<br><span style="font-size:1.1rem;font-weight:800;">${d.getDate()}</span>
                </div>`;
            }
        }

        // Time rows (8AM - 6PM)
        for (let hour = 8; hour <= 18; hour++) {
            const label = hour <= 12 ? `${hour}:00 AM` : `${hour - 12}:00 PM`;
            if (hour === 12) {
                html += `<div class="cal-time">12:00 PM</div>`;
            } else {
                html += `<div class="cal-time">${label}</div>`;
            }
            for (let day = 0; day < 7; day++) {
                const d = new Date(currentWeekStart);
                d.setDate(d.getDate() + day);
                const dateStr = formatDate(d);
                html += `<div class="cal-cell" data-date="${dateStr}" data-hour="${hour}" id="cell-${dateStr}-${hour}"></div>`;
            }
        }

        grid.innerHTML = html;
        renderCalendarBlocks();
    }

    function renderCalendarBlocks() {
        // Clear existing blocks
        document.querySelectorAll('.cal-block').forEach(b => b.remove());

        // Render shifts
        const filteredShifts = selectedDentistId === 'all'
            ? shifts
            : shifts.filter(s => s.userId === selectedDentistId);

        filteredShifts.forEach(shift => {
            const startHour = parseInt(shift.startTime.split(':')[0]);
            const endHour = parseInt(shift.endTime.split(':')[0]);
            const cell = document.getElementById(`cell-${shift.shiftDate}-${startHour}`);
            if (!cell) return;

            const dentist = dentists.find(d => d.id === shift.userId);
            const name = dentist ? `Dr. ${dentist.lastName}` : 'Unknown';
            const height = (endHour - startHour) * 49 - 4;

            const block = document.createElement('div');
            block.className = 'cal-block shift';
            block.style.top = '2px';
            block.style.height = height + 'px';
            block.innerHTML = `<strong>${name}</strong><br>${shift.startTime} - ${shift.endTime}`;
            block.title = `${name}: ${shift.startTime} - ${shift.endTime}${shift.status ? ' (' + shift.status + ')' : ''}`;
            cell.appendChild(block);
        });

        // Render time-off overlays
        const filteredTimeOff = selectedDentistId === 'all'
            ? timeOffs.filter(t => t.status === 'APPROVED')
            : timeOffs.filter(t => t.status === 'APPROVED' && t.userId === selectedDentistId);

        filteredTimeOff.forEach(to => {
            const start = new Date(to.startDate);
            const end = new Date(to.endDate);
            const weekEnd = new Date(currentWeekStart);
            weekEnd.setDate(weekEnd.getDate() + 6);

            for (let d = new Date(Math.max(start, currentWeekStart)); d <= Math.min(end, weekEnd); d.setDate(d.getDate() + 1)) {
                const dateStr = formatDate(d);
                const cell = document.getElementById(`cell-${dateStr}-8`);
                if (!cell) continue;

                const dentist = dentists.find(dt => dt.id === to.userId);
                const name = dentist ? `Dr. ${dentist.lastName}` : '';
                const block = document.createElement('div');
                block.className = 'cal-block timeoff';
                block.style.top = '2px';
                block.style.height = ((18 - 8) * 49 - 4) + 'px';
                block.innerHTML = `<i class="fas fa-plane-departure"></i> ${name} - ${to.reason}`;
                block.style.opacity = '0.6';
                cell.appendChild(block);
            }
        });
    }

    async function loadWeekData() {
        const from = formatDate(currentWeekStart);
        const to = formatDate(new Date(currentWeekStart.getTime() + 6 * 86400000));
        try {
            const params = selectedDentistId === 'all'
                ? { from, to }
                : { userId: selectedDentistId, from, to };
            const qs = new URLSearchParams(params).toString();
            shifts = await API.get(`/scheduling/shifts?${qs}`);
            renderCalendarBlocks();
        } catch (e) {
            console.error('Failed to load shifts:', e);
        }
    }

    async function loadAvailability() {
        const container = document.getElementById('availabilityTable');
        if (!container) return;
        
        try {
            const avail = await API.get('/scheduling/availability');
            container.innerHTML = avail.map(a => {
                const statusClass = a.approvalStatus || 'APPROVED';
                const statusBadge = `<span class="timeoff-status ${statusClass}">${statusClass}</span>`;
                const canApprove = userRole === 'SUPER_ADMIN' || userRole === 'CLINIC_ADMIN';
                const actions = (a.approvalStatus === 'PENDING' && canApprove)
                    ? `<button onclick="scheduling.approveAvailability('${a.id}')" class="btn btn-success" style="padding: 4px 10px; font-size: 0.75rem; margin-right: 4px;">Approve</button>
                       <button onclick="scheduling.rejectAvailability('${a.id}')" class="btn btn-danger" style="padding: 4px 10px; font-size: 0.75rem;">Reject</button>`
                    : '';

                const dentist = dentists.find(d => d.id === a.userId);
                const dentistName = dentist ? `Dr. ${dentist.lastName}` : 'Unknown';

                return `<div style="border: 1px solid rgba(0,0,0,0.08); border-radius: 8px; padding: 12px; margin-bottom: 8px; background: white;">
                    <div style="display: flex; justify-content: space-between; align-items: center;">
                        <div>
                            <div style="font-weight: 600; font-size: 0.9rem; margin-bottom: 4px;">${dentistName}</div>
                            <div style="font-size: 0.8rem; color: var(--text-secondary);">${a.dayOfWeek}: ${a.startTime} - ${a.endTime}</div>
                        </div>
                        <div style="display: flex; align-items: center; gap: 8px;">
                            ${statusBadge}
                            ${actions}
                        </div>
                    </div>
                </div>`;
            }).join('');
        } catch (e) {
            console.error('Failed to load availability:', e);
            container.innerHTML = '<div style="padding: 20px; text-align: center; color: var(--text-tertiary);">Failed to load availability</div>';
        }
    }

    async function loadMyAvailability() {
        const container = document.getElementById('myAvailabilityTable');
        if (!container) return;

        try {
            const avail = await API.get(`/scheduling/availability/${currentUser.id}`);

            if (avail.length === 0) {
                container.innerHTML = '<div style="padding: 20px; text-align: center; color: var(--text-tertiary);">No availability set yet. Set your weekly availability to receive shifts.</div>';
                return;
            }

            container.innerHTML = avail.map(a => {
                const statusClass = a.approvalStatus || 'APPROVED';
                const statusBadge = `<span class="timeoff-status ${statusClass}">${statusClass}</span>`;

                return `<div style="border: 1px solid rgba(0,0,0,0.08); border-radius: 8px; padding: 12px; margin-bottom: 8px; background: white;">
                    <div style="display: flex; justify-content: space-between; align-items: center;">
                        <div>
                            <div style="font-weight: 600; font-size: 0.9rem; margin-bottom: 4px;">${a.dayOfWeek}</div>
                            <div style="font-size: 0.8rem; color: var(--text-secondary);">${a.startTime} - ${a.endTime}</div>
                        </div>
                        <div>${statusBadge}</div>
                    </div>
                </div>`;
            }).join('');
        } catch (e) {
            console.error('Failed to load my availability:', e);
            container.innerHTML = '<div style="padding: 20px; text-align: center; color: var(--text-tertiary);">Failed to load availability</div>';
        }
    }

    async function loadTimeOff() {
        try {
            const params = selectedDentistId === 'all' ? {} : { userId: selectedDentistId };
            const qs = new URLSearchParams(params).toString();
            timeOffs = await API.get(`/scheduling/timeoff${qs ? '?' + qs : ''}`);
            renderTimeOffList();
        } catch (e) {
            console.error('Failed to load time off:', e);
        }
    }

    function renderTimeOffList() {
        const tbody = document.getElementById('timeOffTableBody');
        if (!tbody) return;

        if (timeOffs.length === 0) {
            tbody.innerHTML = '<tr><td colspan="5" style="text-align: center; padding: 20px; color: var(--text-tertiary);">No time-off requests found</td></tr>';
            return;
        }

        tbody.innerHTML = timeOffs.map(to => {
            const dentist = dentists.find(d => d.id === to.userId);
            const dentistName = dentist ? `Dr. ${dentist.lastName}` : 'Unknown';
            const statusClass = to.status || 'PENDING';
            const statusBadge = `<span class="timeoff-status ${statusClass}">${statusClass}</span>`;

            const canApprove = (userRole === 'SUPER_ADMIN' || userRole === 'CLINIC_ADMIN') && to.status === 'PENDING';
            const actions = canApprove
                ? `<button onclick="scheduling.approveTimeOff('${to.id}')" class="btn btn-success btn-sm" style="padding: 4px 8px; font-size: 0.75rem; margin-right: 4px;">Approve</button>
                   <button onclick="scheduling.rejectTimeOff('${to.id}')" class="btn btn-danger btn-sm" style="padding: 4px 8px; font-size: 0.75rem;">Reject</button>`
                : '';

            return `<tr>
                <td>${dentistName}</td>
                <td>${formatDate(new Date(to.startDate))}</td>
                <td>${formatDate(new Date(to.endDate))}</td>
                <td>${Utils.escapeHtml(to.reason || '—')}</td>
                <td>${statusBadge}</td>
                ${userRole !== 'DENTIST' ? `<td>${actions}</td>` : ''}
            </tr>`;
        }).join('');
    }

    function prevWeek() {
        currentWeekStart.setDate(currentWeekStart.getDate() - 7);
        renderCalendar();
        loadWeekData();
    }

    function nextWeek() {
        currentWeekStart.setDate(currentWeekStart.getDate() + 7);
        renderCalendar();
        loadWeekData();
    }

    function today() {
        currentWeekStart = getMonday(new Date());
        renderCalendar();
        loadWeekData();
    }

    async function generateShiftsForWeek() {
        if (!confirm('Generate shifts for this week based on availability templates?')) return;

        try {
            const from = formatDate(currentWeekStart);
            await API.post('/scheduling/shifts/generate', { weekStartDate: from });
            Toast.show('Shifts generated successfully!', 'success');
            loadWeekData();
        } catch (e) {
            // Error handled by API
        }
    }

    async function saveAvailability(e) {
        e.preventDefault();

        const dentistId = document.getElementById('availDentist').value;
        const dayOfWeek = document.getElementById('availDay').value;
        const startTime = document.getElementById('availStartTime').value;
        const endTime = document.getElementById('availEndTime').value;

        if (!dentistId || !dayOfWeek || !startTime || !endTime) {
            Toast.show('Please fill in all fields', 'error');
            return;
        }

        try {
            await API.post('/scheduling/availability', { userId: dentistId, dayOfWeek, startTime, endTime });
            Toast.show('Availability saved successfully!', 'success');
            Modal.close('availabilityModal');
            document.getElementById('availabilityForm').reset();
            loadAvailability();
        } catch (e) {
            // Error handled by API
        }
    }

    async function saveTimeOff(e) {
        e.preventDefault();

        const dentistId = userRole === 'DENTIST' ? currentUser.id : document.getElementById('timeOffDentist').value;
        const startDate = document.getElementById('timeOffStart').value;
        const endDate = document.getElementById('timeOffEnd').value;
        const reason = document.getElementById('timeOffReason').value;

        if (!dentistId || !startDate || !endDate || !reason) {
            Toast.show('Please fill in all fields', 'error');
            return;
        }

        try {
            await API.post('/scheduling/timeoff', { userId: dentistId, startDate, endDate, reason });
            Toast.show('Time-off request submitted successfully!', 'success');
            Modal.close('timeOffModal');
            document.getElementById('timeOffForm').reset();
            loadTimeOff();
        } catch (e) {
            // Error handled by API
        }
    }

    async function approveTimeOff(id) {
        try {
            await API.put(`/scheduling/timeoff/${id}/approve`);
            Toast.show('Time-off approved', 'success');
            loadTimeOff();
            loadWeekData();
        } catch (e) {
            // Error handled by API
        }
    }

    async function rejectTimeOff(id) {
        if (!confirm('Reject this time-off request?')) return;

        try {
            await API.put(`/scheduling/timeoff/${id}/reject`);
            Toast.show('Time-off rejected', 'success');
            loadTimeOff();
        } catch (e) {
            // Error handled by API
        }
    }

    async function approveAvailability(id) {
        try {
            await API.post(`/scheduling/availability/${id}/approve`);
            Toast.show('Availability approved', 'success');
            loadAvailability();
        } catch (e) {
            // Error handled by API
        }
    }

    async function rejectAvailability(id) {
        if (!confirm('Reject this availability change?')) return;

        try {
            await API.post(`/scheduling/availability/${id}/reject`);
            Toast.show('Availability rejected', 'success');
            loadAvailability();
        } catch (e) {
            // Error handled by API
        }
    }

    // Public API
    return {
        init,
        selectDentist,
        prevWeek,
        nextWeek,
        today,
        generateShiftsForWeek,
        generateShifts: generateShiftsForWeek,
        saveAvailability,
        saveTimeOff,
        approveTimeOff,
        rejectTimeOff,
        approveAvailability,
        rejectAvailability
    };
})();

// Initialize on page load
document.addEventListener('DOMContentLoaded', () => {
    scheduling.init();
});

// Expose to global scope
window.scheduling = scheduling;