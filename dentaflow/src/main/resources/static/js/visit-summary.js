/**
 * DentaFlow — Visit Summary Module
 */
const visitSummary = (() => {
    let allSummaries = [];
    let selectedId = null;

    async function init() {
        await loadCompletedAppointments();
        await loadAllSummaries();
    }

    async function loadCompletedAppointments() {
        const select = document.getElementById('generateAppointment');
        try {
            const appts = await API.get('/appointments?status=COMPLETED');
            const list = Array.isArray(appts) ? appts : (appts.content || []);
            if (list.length === 0) {
                select.innerHTML = '<option value="">No completed appointments found</option>';
                return;
            }
            select.innerHTML = '<option value="">-- Select an appointment --</option>' +
                list.map(a => {
                    const name = a.patientName || `${a.patientFirstName || ''} ${a.patientLastName || ''}`;
                    const date = a.startTime ? Utils.formatDate(a.startTime) : 'Unknown';
                    return `<option value="${a.id}">${name} — ${date}</option>`;
                }).join('');
        } catch (e) {
            select.innerHTML = '<option value="">Failed to load appointments</option>';
        }
    }

    async function loadAllSummaries() {
        try {
            // Load summaries for all patients — we'll use a general approach
            // Since there's no "get all" endpoint, we search recent appointments
            const appts = await API.get('/appointments?status=COMPLETED');
            const list = Array.isArray(appts) ? appts : (appts.content || []);

            allSummaries = [];
            // Try to get summaries for each completed appointment
            for (const a of list.slice(0, 50)) {
                try {
                    const summary = await API.get(`/visit-summary/appointment/${a.id}`, { silent: true });
                    if (summary) {
                        // Sanitize and validate summary data
                        const sanitizedSummary = {
                            id: summary.id || '',
                            patientId: summary.patientId || null,
                            patientPhone: summary.patientPhone || null,
                            patientName: summary.patientName || 'Patient',
                            createdAt: summary.createdAt || summary.appointmentDate || null,
                            dentistName: summary.dentistName || 'N/A',
                            signedByDentist: !!summary.signedByDentist,
                            presentingComplaint: summary.presentingComplaint || null,
                            examination: summary.examination || null,
                            diagnosisSummary: summary.diagnosisSummary || null,
                            followUpInstructions: summary.followUpInstructions || null,
                            proceduresPerformed: summary.proceduresPerformed || null,
                            medicationInstructions: summary.medicationInstructions || null,
                            homeCareTips: summary.homeCareTips || null,
                            additionalNotes: summary.additionalNotes || null,
                            nextAppointmentDate: summary.nextAppointmentDate || null,
                            nextAppointmentReason: summary.nextAppointmentReason || null
                        };
                        allSummaries.push(sanitizedSummary);
                    }
                } catch (e) { /* No summary yet for this appointment */ }
            }
            renderSummaryList(allSummaries);
        } catch (e) {
            document.getElementById('summaryList').innerHTML =
                '<div style="padding:40px;text-align:center;color:var(--text-tertiary);">Failed to load summaries.</div>';
        }
    }

    function renderSummaryList(summaries) {
        const container = document.getElementById('summaryList');
        if (summaries.length === 0) {
            container.innerHTML = '<div style="padding:40px;text-align:center;color:var(--text-tertiary);font-size:0.85rem;"><i class="fas fa-file-alt" style="font-size:2rem;display:block;margin-bottom:12px;opacity:0.2;"></i>No visit summaries found.<br>Generate one from a completed appointment.</div>';
            return;
        }

        container.innerHTML = summaries.map(s => {
            const signedBadge = s.signedByDentist
                ? '<span class="summary-item-badge badge-signed"><i class="fas fa-check"></i> Signed</span>'
                : '<span class="summary-item-badge badge-unsigned">Unsigned</span>';
            const isActive = s.id === selectedId ? 'active' : '';

            return `<div class="summary-item ${isActive}" onclick="visitSummary.select('${s.id}')">
                <div style="display:flex;justify-content:space-between;align-items:center;">
                    <span class="summary-item-name">${Utils.escapeHtml(s.patientName || 'Patient')}</span>
                    ${signedBadge}
                </div>
                <div class="summary-item-meta">
                    <i class="fas fa-calendar-alt"></i> ${Utils.formatDate(s.createdAt || s.appointmentDate)}
                    &bull; <i class="fas fa-user-md"></i> ${Utils.escapeHtml(s.dentistName || 'N/A')}
                </div>
            </div>`;
        }).join('');
    }

    function handleSearch(query) {
        const q = query.toLowerCase();
        const filtered = allSummaries.filter(s =>
            (s.patientName || '').toLowerCase().includes(q)
        );
        renderSummaryList(filtered);
    }

    function select(id) {
        selectedId = id;
        const summary = allSummaries.find(s => s.id === id);
        if (!summary) return;

        // Update active state in list
        document.querySelectorAll('.summary-item').forEach(el => el.classList.remove('active'));
        event.currentTarget?.classList?.add('active');

        renderDetail(summary);
    }

    function renderDetail(s) {
        const detail = document.getElementById('summaryDetail');
        const canSignSummary = window.authService && (window.authService.hasRole("SUPER_ADMIN") || window.authService.hasRole("CLINIC_ADMIN") || window.authService.hasRole("DENTIST"));

        const signedInfo = s.signedByDentist
            ? `<span class="badge badge-success"><i class="fas fa-check-circle"></i> Signed ${s.dentistSignatureTimestamp ? Utils.formatDateTime(s.dentistSignatureTimestamp) : ''}</span>`
            : (canSignSummary ? `<button class="btn btn-secondary" style="padding:4px 14px;font-size:0.8rem;" onclick="visitSummary.sign('${s.id}')"><i class="fas fa-signature"></i> Sign</button>` : `<span class="badge badge-warning">Unsigned</span>`);

        detail.innerHTML = `
            <div class="detail-header">
                <div style="display: flex; align-items: center; gap: 16px;">
                    <div style="width: 54px; height: 54px; background: white; border-radius: 10px; overflow: hidden; padding: 3px; border: 1px solid rgba(0,0,0,0.05); flex-shrink: 0;">
                        <img src="/components/michigan logo.png" alt="Logo" style="width: 100%; height: 100%; object-fit: contain;">
                    </div>
                    <div>
                        <h3 style="margin:0;">${Utils.escapeHtml(s.patientName || 'Patient')}</h3>
                        <p style="font-size:0.82rem;color:var(--text-secondary);margin-top:2px;">
                            ${Utils.formatDate(s.createdAt || s.appointmentDate)} &bull; ${Utils.escapeHtml(s.dentistName || '')}
                        </p>
                    </div>
                </div>
                <div style="display:flex;gap:8px;align-items:center;">
                    ${signedInfo}
                    <button class="btn btn-success" style="padding:6px 14px;font-size:0.8rem;background:#25D366;border-color:#25D366;color:#fff;" onclick="visitSummary.sendWhatsApp('${s.id}')">
                        <i class="fab fa-whatsapp"></i> WhatsApp
                    </button>
                    <button class="btn btn-primary" style="padding:6px 14px;font-size:0.8rem;" onclick="visitSummary.downloadPdf('${s.id}')">
                        <i class="fas fa-file-pdf"></i> PDF
                    </button>
                </div>
            </div>
            <div class="detail-body">
                ${renderSection('Presenting Complaint', 'fa-comment-medical', s.presentingComplaint)}
                ${renderSection('Examination', 'fa-magnifying-glass', s.examination)}
                ${renderSection('Impression / Diagnosis', 'fa-stethoscope', s.diagnosisSummary)}
                ${renderSection('Treatment Plan', 'fa-clipboard-list', s.followUpInstructions)}
                ${renderSection('Treatment Done', 'fa-tooth', s.proceduresPerformed)}
                ${renderSection('Medication Instructions', 'fa-pills', s.medicationInstructions)}
                ${renderSection('Home Care Tips', 'fa-home', s.homeCareTips)}

                ${s.nextAppointmentDate ? `
                <div class="detail-section">
                    <div class="detail-section-title"><i class="fas fa-calendar-plus"></i> Next Appointment</div>
                    <div class="detail-section-content">
                        ${Utils.formatDateTime(s.nextAppointmentDate)}${s.nextAppointmentReason ? ' — ' + Utils.escapeHtml(s.nextAppointmentReason) : ''}
                    </div>
                </div>` : ''}

            </div>`;
    }

    function renderSection(title, icon, content) {
        if (!content || content.trim() === '') return '';
        // Render HTML content without escaping - preserve formatting
        return `<div class="detail-section">
            <div class="detail-section-title"><i class="fas ${icon}"></i> ${title}</div>
            <div class="detail-section-content">${content}</div>
        </div>`;
    }

    function fmt(val) {
        return parseFloat(val || 0).toFixed(2);
    }

    async function generate() {
        const appointmentId = document.getElementById('generateAppointment').value;
        if (!appointmentId) {
            Toast.show('Please select an appointment.', 'error');
            return;
        }
        try {
            const summary = await API.post(`/visit-summary/generate/${appointmentId}`);
            Toast.show('Visit summary generated!', 'success');
            allSummaries.unshift(summary);
            renderSummaryList(allSummaries);
            selectedId = summary.id;
            renderDetail(summary);
        } catch (e) { /* Toast handled by API */ }
    }

    async function sign(id) {
        try {
            const updated = await API.put(`/visit-summary/${id}/sign`);
            Toast.show('Visit summary signed!', 'success');
            const idx = allSummaries.findIndex(s => s.id === id);
            if (idx >= 0) allSummaries[idx] = updated;
            renderSummaryList(allSummaries);
            renderDetail(updated);
        } catch (e) { /* Toast handled by API */ }
    }

    async function downloadPdf(id) {
        try {
            await API.downloadBlob(`/visit-summary/${id}/pdf`, `visit-summary-${id}.pdf`);
        } catch (e) { /* Toast handled by API */ }
    }

    async function sendWhatsApp(id) {
        const summary = allSummaries.find(s => s.id === id);
        if (!summary) return;
        
        // Get patient phone number
        let phone = summary.patientPhone;
        if (!phone && summary.patientId) {
            try {
                const patient = await API.get(`/patients/${summary.patientId}`);
                phone = patient.phone;
            } catch (e) {
                console.error('Failed to fetch patient phone:', e);
            }
        }
        
        // Clean phone number - remove non-digits
        const digits = phone ? phone.replace(/\D/g, '') : '';
        
        let msg = `Hi ${summary.patientName || ''}, here is a quick summary of your visit today at Michigan Dental Clinic:\n\n`;
        
        if (summary.medicationInstructions && summary.medicationInstructions !== 'None') {
            msg += `*Medications:*\n${summary.medicationInstructions}\n\n`;
        }
        if (summary.followUpInstructions && summary.followUpInstructions !== 'None') {
            msg += `*Follow-Up:*\n${summary.followUpInstructions}\n\n`;
        }
        if (summary.homeCareTips && summary.homeCareTips !== 'None') {
            msg += `*Home Care Tips:*\n${summary.homeCareTips}\n\n`;
        }
        
        msg += `Please refer to your PDF Visit Summary for full details.\nTake care!`;
        
        if (digits) {
            window.open(`https://wa.me/${digits}?text=${encodeURIComponent(msg)}`, '_blank');
        } else {
            Toast.show('Patient phone number not available', 'warning');
        }
    }

    return {
        init, select, generate, sign, downloadPdf, sendWhatsApp, handleSearch
    };
})();
