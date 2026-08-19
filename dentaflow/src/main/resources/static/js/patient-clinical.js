/**
 * DentaFlow — Patient Clinical Workspace
 * Handles Visit Summaries within the patient-detail.html page.
 */
const PatientClinical = (() => {
    let patientId = null;
    let cachedSummaries = [];

    function init(pid) {
        patientId = pid;
        if (!patientId) return;
        loadVisitSummaries();
    }

    // ═══════════════════════════════════════════════════════════════
    //  VISIT SUMMARIES
    // ═══════════════════════════════════════════════════════════════

    async function loadVisitSummaries() {
        const container = document.getElementById('visitSummariesContainer');
        if (!container) return;
        if (!patientId || patientId === 'null' || patientId === 'undefined') {
            console.warn('PatientClinical: No patientId provided, skipping visit summaries load');
            return;
        }

        try {
            const response = await API.get('/visit-summary/patient/' + patientId);
            cachedSummaries = Array.isArray(response) ? response : [];
            // Sanitize and validate each summary to prevent crashes from malformed data
            cachedSummaries = cachedSummaries.map(s => ({
                id: s.id || '',
                createdAt: s.createdAt || s.appointmentDate || null,
                dentistName: s.dentistName || '—',
                signedByDentist: !!s.signedByDentist,
                presentingComplaint: s.presentingComplaint || null,
                examination: s.examination || null,
                diagnosisSummary: s.diagnosisSummary || null,
                followUpInstructions: s.followUpInstructions || null,
                proceduresPerformed: s.proceduresPerformed || null,
                additionalNotes: s.additionalNotes || null
            }));
            renderVisitSummaries();
        } catch (err) {
            console.error('Failed to load visit summaries:', err);
            container.innerHTML = '<div class="empty-state" style="padding:var(--space-lg);"><div class="empty-state__icon"><i class="fa-solid fa-triangle-exclamation"></i></div><div class="empty-state__title">Unable to load visit summaries</div></div>';
        }
    }

    function renderVisitSummaries() {
        const canSignSummary = window.authService && (window.authService.hasRole("SUPER_ADMIN") || window.authService.hasRole("CLINIC_ADMIN") || window.authService.hasRole("DENTIST"));
        const container = document.getElementById('visitSummariesContainer');
        if (!container) return;

        if (cachedSummaries.length === 0) {
            container.innerHTML = '<div class="empty-state" style="padding:var(--space-lg);"><div class="empty-state__icon"><i class="fa-solid fa-file-medical"></i></div><div class="empty-state__title">No visit summaries</div><p class="empty-state__desc">Generate a summary from a completed appointment.</p></div>';
            return;
        }

        container.innerHTML = cachedSummaries.map(s => {
            const signedBadge = s.signedByDentist
                ? '<span class="badge badge-success"><i class="fas fa-check"></i> Signed</span>'
                : '<span class="badge badge-warning">Unsigned</span>';

            let sections = '';
            // Render HTML content without escaping - preserve formatting
            // Only render sections that have content, skip empty/null sections
            if (s.presentingComplaint && s.presentingComplaint.trim() !== '') sections += '<div style="margin-bottom:8px;"><strong style="color:var(--text-tertiary);font-size:0.78rem;text-transform:uppercase;">Presenting Complaint</strong><div style="background:var(--bg-input);border-radius:var(--radius-sm);padding:8px 12px;font-size:0.85rem;white-space:pre-wrap;margin-top:4px;">' + s.presentingComplaint + '</div></div>';
            if (s.examination && s.examination.trim() !== '') sections += '<div style="margin-bottom:8px;"><strong style="color:var(--text-tertiary);font-size:0.78rem;text-transform:uppercase;">Examination</strong><div style="background:var(--bg-input);border-radius:var(--radius-sm);padding:8px 12px;font-size:0.85rem;white-space:pre-wrap;margin-top:4px;">' + s.examination + '</div></div>';
            if (s.diagnosisSummary && s.diagnosisSummary.trim() !== '') sections += '<div style="margin-bottom:8px;"><strong style="color:var(--text-tertiary);font-size:0.78rem;text-transform:uppercase;">Impression / Diagnosis</strong><div style="background:var(--bg-input);border-radius:var(--radius-sm);padding:8px 12px;font-size:0.85rem;white-space:pre-wrap;margin-top:4px;">' + s.diagnosisSummary + '</div></div>';
            if (s.followUpInstructions && s.followUpInstructions.trim() !== '') sections += '<div style="margin-bottom:8px;"><strong style="color:var(--text-tertiary);font-size:0.78rem;text-transform:uppercase;">Treatment Plan</strong><div style="background:var(--bg-input);border-radius:var(--radius-sm);padding:8px 12px;font-size:0.85rem;white-space:pre-wrap;margin-top:4px;">' + s.followUpInstructions + '</div></div>';
            if (s.proceduresPerformed && s.proceduresPerformed.trim() !== '') sections += '<div style="margin-bottom:8px;"><strong style="color:var(--text-tertiary);font-size:0.78rem;text-transform:uppercase;">Treatment Done</strong><div style="background:var(--bg-input);border-radius:var(--radius-sm);padding:8px 12px;font-size:0.85rem;white-space:pre-wrap;margin-top:4px;">' + s.proceduresPerformed + '</div></div>';
            if (s.additionalNotes && s.additionalNotes.trim() !== '') sections += '<div style="margin-bottom:8px;"><strong style="color:var(--text-tertiary);font-size:0.78rem;text-transform:uppercase;">Additional Notes</strong><div style="background:var(--bg-input);border-radius:var(--radius-sm);padding:8px 12px;font-size:0.85rem;white-space:pre-wrap;margin-top:4px;">' + s.additionalNotes + '</div></div>';

            return '<div class="card" style="margin-bottom:var(--space-md);">' +
                '<div class="card__header">' +
                    '<div>' +
                        '<h4 style="margin:0;">Visit: ' + Utils.formatDate(s.createdAt || s.appointmentDate) + '</h4>' +
                        '<small style="color:var(--text-tertiary);">Dr. ' + Utils.escapeHtml(s.dentistName || '—') + '</small>' +
                    '</div>' +
                    '<div style="display:flex;gap:8px;align-items:center;">' +
                        signedBadge +
                        (!s.signedByDentist && canSignSummary ? '<button class="btn btn-secondary btn-sm" onclick="PatientClinical.signSummary(\'' + s.id + '\')"><i class="fas fa-signature"></i> Sign</button>' : '') +
                        '<button class="btn btn-primary btn-sm" onclick="PatientClinical.downloadSummaryPdf(\'' + s.id + '\')"><i class="fas fa-file-pdf"></i> PDF</button>' +
                    '</div>' +
                '</div>' +
                '<div class="card__body">' + sections + '</div>' +
            '</div>';
        }).join('');
    }

    async function openGenerateSummaryModal() {
        if (!patientId || patientId === 'null' || patientId === 'undefined') {
            Toast.show('No patient selected or patient ID is invalid.', 'error');
            return;
        }
        try {
            // Fetch completed appointments for this patient
            const apptResp = await API.get(`/appointments?patientId=${patientId}&status=COMPLETED&size=100`);
            
            // Handle both paged (.content) and flat array results
            let appts = apptResp.content || (Array.isArray(apptResp) ? apptResp : []);
            
            // For Dentists, we still want to favor their own appointments, 
            // but we SHOULD allow them to summary-generate for ANY past completed appointment for this patient if they are charting retrospectively.
            const currentUser = window.authService ? window.authService.getCurrentUser() : null;
            const isDentist = window.authService && window.authService.hasRole('DENTIST');
            
            if (isDentist && currentUser) {
                // We'll prioritize the current dentist's appointments at the top of the list
                const myId = currentUser.id || currentUser.username; // Fallback to username if id is missing
                appts.sort((a, b) => {
                    const aIsMine = (a.dentistId === myId || a.dentistUsername === myId);
                    const bIsMine = (b.dentistId === myId || b.dentistUsername === myId);
                    if (aIsMine && !bIsMine) return -1;
                    if (!aIsMine && bIsMine) return 1;
                    return 0;
                });
            }

            const select = document.getElementById('pcGenSummaryAppt');
            if (select) {
                if (appts.length === 0) {
                    select.innerHTML = '<option value="">No completed appointments available</option>';
                    Toast.show('No completed appointments found for this patient.', 'info');
                } else {
                    select.innerHTML = '<option value="">Select completed appointment...</option>' +
                        appts.map(a => `<option value="${a.id}">Dr. ${Utils.escapeHtml(a.dentistName || 'Unknown')} — ${Utils.formatDateTime(a.startTime)}</option>`).join('');
                }
            }
            Modal.open('pcGenSummaryModal');
        } catch (err) {
            console.error('Failed to load completed appointments:', err);
            Toast.show('Failed to load completed appointments', 'error');
        }
    }

    async function generateSummary() {
        const appointmentId = (document.getElementById('pcGenSummaryAppt').value || '').trim();
        if (!appointmentId) { Toast.show('Select an appointment', 'error'); return; }

        try {
            await API.post('/visit-summary/generate/' + appointmentId);
            Toast.show('Visit summary generated!', 'success');
            Modal.close('pcGenSummaryModal');
            loadVisitSummaries();
        } catch (err) {
            const errorMsg = err.message || err.error || 'Cannot generate Visit Summary until the dentist has started treatment and saved clinical notes.';
            Toast.show(errorMsg, 'error');
        }
    }

    async function signSummary(id) {
        try {
            await API.put('/visit-summary/' + id + '/sign');
            Toast.show('Summary signed!', 'success');
            loadVisitSummaries();
        } catch (err) {}
    }

    async function downloadSummaryPdf(id) {
        try {
            await API.downloadBlob('/visit-summary/' + id + '/pdf', 'visit-summary-' + id + '.pdf');
        } catch (err) {}
    }

    // ═══════════════════════════════════════════════════════════════
    //  PUBLIC API
    // ═══════════════════════════════════════════════════════════════

    return {
        init,
        openGenerateSummaryModal,
        generateSummary,
        signSummary,
        downloadSummaryPdf,
        loadVisitSummaries
    };
})();

// Expose to global scope for inline event handlers
window.PatientClinical = PatientClinical;
