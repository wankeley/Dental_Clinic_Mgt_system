/**
 * DentaFlow — Patient Detail Page
 * Profile header, tabs, appointments, clinical notes, documents, and edit flow.
 */
const PatientDetail = (() => {
    let patientId = null;
    let currentPatient = null;
    let activeTreatmentApptId = null;
    let clinicalNotesLoaded = false;
    let documentsLoaded = false;

    document.addEventListener("DOMContentLoaded", async () => {
        if (!localStorage.getItem("dentaflow_jwt")) {
            window.location.href = "/login.html";
            return;
        }

        if (window.authService && !window.authService.initialized) {
            await window.authService.init();
        }

        patientId = new URLSearchParams(window.location.search).get("id");
        if (!patientId) {
            Toast.show("No patient specified.", "error");
            window.location.href = "/patients.html";
            return;
        }

        initTabs();
        applyTabPermissions();
        bindHeaderActions();

        await loadPatient();
        loadPatientAppointments();
        checkActiveTreatment();

        if (window.MedicalAlerts) MedicalAlerts.init(patientId);
        if (window.DentalChart) DentalChart.init(patientId);
        if (window.TreatmentPlans) TreatmentPlans.init(patientId);
        if (window.PatientClinical) PatientClinical.init(patientId);
        if (window.PatientBilling) PatientBilling.init(patientId);

        const initialTab = new URLSearchParams(window.location.search).get("tab");
        if (initialTab && document.getElementById(initialTab)) {
            switchTab(initialTab);
        }
    });

    function initTabs() {
        document.querySelectorAll("#patientTabs .tab-btn").forEach((btn) => {
            btn.addEventListener("click", () => switchTab(btn.dataset.tab));
        });
    }

    function switchTab(tabId) {
        document.querySelectorAll("#patientTabs .tab-btn").forEach((btn) => {
            btn.classList.toggle("active", btn.dataset.tab === tabId);
        });
        document.querySelectorAll(".tab-content").forEach((pane) => {
            pane.classList.toggle("active", pane.id === tabId);
        });

        if (tabId === "tab-dental-chart" && window.DentalChart) {
            DentalChart.load();
        }
        if (tabId === "tab-treatment-plans" && window.TreatmentPlans) {
            TreatmentPlans.load();
        }
        if (tabId === "tab-clinical-notes" && !clinicalNotesLoaded) {
            clinicalNotesLoaded = true;
            loadClinicalNotes();
        }
        if (tabId === "tab-documents" && !documentsLoaded) {
            documentsLoaded = true;
            loadDocuments();
        }
        if (tabId === "tab-visit-summaries" && window.PatientClinical) {
            PatientClinical.loadVisitSummaries();
        }
        if (tabId === "tab-billing" && window.PatientBilling) {
            PatientBilling.init(patientId);
        }
    }

    function applyTabPermissions() {
        if (!window.authService || typeof window.authService.applyPermissionFilters !== "function") {
            return;
        }
        window.authService.applyPermissionFilters();
    }

    function bindHeaderActions() {
        const endBtn = document.getElementById("btnEndTreatmentHeader");
        if (endBtn) {
            endBtn.addEventListener("click", endActiveTreatment);
        }

        const editForm = document.getElementById("editPatientForm");
        if (editForm) {
            editForm.addEventListener("submit", savePatientEdits);
        }

        const noteForm = document.getElementById("clinicalNoteForm");
        if (noteForm) {
            noteForm.addEventListener("submit", saveClinicalNote);
        }
    }

    async function loadPatient() {
        try {
            currentPatient = await API.get(`/patients/${patientId}`);
            if (!currentPatient) return;
            renderProfile(currentPatient);
            renderOverview(currentPatient);
        } catch (err) {
            Toast.show("Failed to load patient profile.", "error");
            console.error(err);
        }
    }

    function renderProfile(p) {
        const fullName = `${p.firstName || ""} ${p.lastName || ""}`.trim() || "Unknown Patient";
        document.title = `${fullName} | Patient Profile`;

        const setText = (id, text) => {
            const el = document.getElementById(id);
            if (el) el.textContent = text;
        };

        setText("profileName", fullName);
        setText("breadcrumbName", fullName);
        setText("profileAvatar", Utils.getInitials(fullName));

        const mrnEl = document.getElementById("profileMrn");
        if (mrnEl) {
            mrnEl.innerHTML = p.mrn
                ? `<span style="background:#eff6ff;color:#1d4ed8;padding:2px 8px;border-radius:4px;font-size:0.75rem;font-weight:600;font-family:monospace;">${Utils.escapeHtml(p.mrn)}</span>`
                : `<span style="color:var(--text-tertiary);">No MRN</span>`;
        }

        const setMeta = (id, value) => {
            const el = document.getElementById(id);
            if (!el) return;
            let valSpan = el.querySelector(".meta-value");
            if (!valSpan) {
                valSpan = document.createElement("span");
                valSpan.className = "meta-value";
                el.appendChild(valSpan);
            }
            valSpan.textContent = value;
        };

        setMeta("profileAge", p.age != null ? `${p.age} yrs` : "—");
        setMeta("profilePhone", p.phone || "—");
        setMeta("profileEmail", p.email || "—");

        const insEl = document.getElementById("profileInsurance");
        if (insEl) {
            insEl.innerHTML = Utils.insuranceBadge
                ? Utils.insuranceBadge(p.insuranceStatus)
                : Utils.escapeHtml(p.insuranceStatus || "NONE");
        }
    }

    function infoRow(label, value) {
        return `<div style="display:flex;justify-content:space-between;padding:8px 0;border-bottom:1px solid rgba(0,0,0,0.04);">
            <span style="color:var(--text-tertiary);font-size:0.85rem;">${Utils.escapeHtml(label)}</span>
            <span style="font-weight:500;font-size:0.85rem;">${Utils.escapeHtml(value || "—")}</span>
        </div>`;
    }

    function renderOverview(p) {
        const personal = document.getElementById("personalInfoBody");
        if (personal) {
            personal.innerHTML =
                infoRow("Full Name", `${p.firstName || ""} ${p.lastName || ""}`.trim()) +
                infoRow("Date of Birth", p.dateOfBirth ? Utils.formatDate(p.dateOfBirth) : "—") +
                infoRow("Gender", p.gender || "—") +
                infoRow("Nationality", p.nationality || "—") +
                infoRow("Occupation", p.occupation || "—") +
                infoRow("Credit Balance", p.creditBalance != null ? String(p.creditBalance) : "0");
        }

        const contact = document.getElementById("consentBody");
        if (contact) {
            contact.innerHTML =
                infoRow("Phone", p.phone) +
                infoRow("Email", p.email) +
                infoRow("Address", p.address) +
                infoRow("Emergency Contact", p.emergencyContact) +
                infoRow("Referral Source", p.referralSource) +
                infoRow("Next Appointment", p.nextAppointmentDate ? Utils.formatDateTime(p.nextAppointmentDate) : "None scheduled");
        }
    }

    async function loadPatientAppointments() {
        const tbody = document.getElementById("patientApptBody");
        if (!tbody) return;

        try {
            const data = await API.get(`/appointments?patientId=${patientId}&size=50&sort=startTime,desc`);
            const appts = data.content || [];
            const canEdit = window.authService?.hasPermission?.("APPOINTMENT_EDIT");

            const actionHeader = document.getElementById("apptActionHeader");
            if (actionHeader) actionHeader.style.display = canEdit ? "" : "none";

            if (!appts.length) {
                tbody.innerHTML = `<tr><td colspan="${canEdit ? 7 : 6}"><div class="empty-state"><div class="empty-state__icon"><i class="fa-regular fa-calendar"></i></div><div class="empty-state__title">No appointments yet</div></div></td></tr>`;
                return;
            }

            tbody.innerHTML = appts
                .map((a) => {
                    const xRay = a.xRayOnly
                        ? ' <span class="badge" style="background:#8b5cf6;color:white;font-size:0.65rem;margin-left:4px;"><i class="fas fa-x-ray"></i> X-RAY</span>'
                        : "";
                    
                    let treatmentTimeHtml = "—";
                    if (a.treatmentStartTime) {
                        const start = new Date(a.treatmentStartTime);
                        const startFormatted = start.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
                        if (a.treatmentEndTime) {
                            const end = new Date(a.treatmentEndTime);
                            const endFormatted = end.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
                            const durationMinutes = Math.round((end - start) / 60000);
                            treatmentTimeHtml = `${startFormatted} - ${endFormatted} (${durationMinutes} mins)`;
                        } else {
                            treatmentTimeHtml = `${startFormatted} - In Progress`;
                        }
                    }

                    return `<tr>
                        <td>${Utils.formatDateTime(a.startTime)}${xRay}</td>
                        <td>${Utils.escapeHtml(a.dentistName || "—")}</td>
                        <td>${Utils.escapeHtml(a.reason || "—")}</td>
                        <td>${Utils.statusBadge(a.status)}</td>
                        <td>${Utils.priorityBadge(a.priority)}</td>
                        <td style="font-weight: 500; font-size: 0.85rem; color: var(--text-secondary);">${treatmentTimeHtml}</td>
                        ${
                            canEdit
                                ? `<td><a class="btn btn-secondary btn-sm" href="/appointments.html">Manage</a></td>`
                                : ""
                        }
                    </tr>`;
                })
                .join("");
        } catch (err) {
            console.error(err);
            tbody.innerHTML = `<tr><td colspan="5"><div class="empty-state"><div class="empty-state__title">Failed to load appointments</div></div></td></tr>`;
        }
    }

    async function checkActiveTreatment() {
        const banner = document.getElementById("activeTreatmentBanner");
        if (!banner) return;

        try {
            const data = await API.get(`/appointments?patientId=${patientId}&status=IN_TREATMENT&size=5`);
            const appts = data.content || [];
            const active = appts.find((a) => a.status === "IN_TREATMENT" || a.status === "IN_PROGRESS");

            if (active) {
                activeTreatmentApptId = active.id;
                banner.style.display = "flex";
            } else {
                activeTreatmentApptId = null;
                banner.style.display = "none";
            }
        } catch (err) {
            banner.style.display = "none";
        }
    }

    async function endActiveTreatment() {
        if (!activeTreatmentApptId) {
            Toast.show("No active treatment found.", "warning");
            return;
        }
        if (!confirm("Mark this treatment as completed?")) return;

        try {
            await API.put(`/appointments/${activeTreatmentApptId}/status`, { status: "COMPLETED" });
            Toast.show("Treatment ended successfully.", "success");
            activeTreatmentApptId = null;
            document.getElementById("activeTreatmentBanner").style.display = "none";
            loadPatientAppointments();
        } catch (err) {
            // API layer handles toast
        }
    }

    async function loadClinicalNotes() {
        const container = document.getElementById("clinicalNotesList");
        if (!container) return;

        container.innerHTML = `<div style="padding:2rem;text-align:center;color:var(--text-tertiary);">Loading clinical notes…</div>`;

        try {
            const notes = await API.get(`/clinical/notes/patient/${patientId}`);
            if (!notes || !notes.length) {
                container.innerHTML = `<div class="empty-state" style="padding:var(--space-lg);"><div class="empty-state__icon"><i class="fa-solid fa-notes-medical"></i></div><div class="empty-state__title">No clinical notes yet</div></div>`;
                return;
            }

            container.innerHTML = notes
                .map(
                    (n) => {
                        const encodedContent = encodeURIComponent(n.notesContent || '');
                        const canEdit = n.appointmentStatus !== 'COMPLETED_LOCKED' && window.authService?.hasPermission?.("CLINICAL_EDIT");
                        return `<div class="card" style="margin-bottom:var(--space-md);">
                            <div class="card__header">
                                <div>
                                    <h4 style="margin:0;">${Utils.formatDateTime(n.startTime || n.createdAt)}</h4>
                                    <small style="color:var(--text-tertiary);">Dr. ${Utils.escapeHtml(n.dentistName || "—")}</small>
                                </div>
                                <div style="display:flex; gap:8px; align-items:center;">
                                    ${canEdit ? `<button class="btn btn-ghost btn-sm" onclick="PatientDetail.openEditNote('${n.id}', '${n.appointmentId}', '${encodedContent}')"><i class="fas fa-edit"></i> Edit</button>` : ''}
                                    <button class="btn btn-secondary btn-sm" onclick="PatientDetail.downloadNotePdf('${n.id}')"><i class="fas fa-file-pdf"></i> PDF</button>
                                </div>
                            </div>
                            <div class="card__body" style="white-space:pre-wrap;font-size:0.9rem;">${Utils.formatClinicalNote(n.notesContent)}</div>
                        </div>`;
                    }
                )
                .join("");
        } catch (err) {
            container.innerHTML = `<div class="empty-state"><div class="empty-state__title">Unable to load clinical notes</div></div>`;
        }
    }

    async function loadDocuments() {
        const tbody = document.getElementById("patientDocumentsBody");
        if (!tbody) return;

        tbody.innerHTML = `<tr><td colspan="4" style="text-align:center;padding:2rem;color:var(--text-tertiary);">Loading documents…</td></tr>`;

        try {
            const docs = await API.get(`/documents/patient/${patientId}?archived=false`);
            if (!docs || !docs.length) {
                tbody.innerHTML = `<tr><td colspan="4"><div class="empty-state"><div class="empty-state__title">No documents uploaded</div></div></td></tr>`;
                return;
            }

            tbody.innerHTML = docs
                .map(
                    (d) => `<tr>
                    <td>${Utils.escapeHtml(d.originalFilename || d.filename || "Document")}</td>
                    <td>${Utils.escapeHtml(d.documentCategory || d.category || "—")}</td>
                    <td>${Utils.formatDateTime(d.createdAt)}</td>
                    <td style="text-align:right;">
                        <button class="btn btn-secondary btn-sm" onclick="PatientDetail.downloadDocument('${d.id}')">Download</button>
                    </td>
                </tr>`,
                )
                .join("");
        } catch (err) {
            tbody.innerHTML = `<tr><td colspan="4"><div class="empty-state"><div class="empty-state__title">Failed to load documents</div></div></td></tr>`;
        }
    }

    async function downloadNotePdf(noteId) {
        try {
            await API.downloadBlob(`/clinical/notes/${noteId}/pdf`, `clinical-note-${noteId}.pdf`);
        } catch (err) {
            Toast.show("Failed to download note PDF.", "error");
        }
    }

    async function downloadDocument(fileId) {
        try {
            await API.downloadBlob(`/clinical/files/${fileId}/download`, "document");
        } catch (err) {
            Toast.show("Failed to download document.", "error");
        }
    }

    function canEditPatient() {
        return window.authService?.hasPermission?.("PATIENT_EDIT");
    }

    function openEditPatientModal() {
        if (!canEditPatient()) {
            Toast.show("You do not have permission to edit patients.", "error");
            return;
        }
        if (!currentPatient) return;

        const setVal = (id, val) => {
            const el = document.getElementById(id);
            if (el) el.value = val ?? "";
        };

        setVal("epFirstName", currentPatient.firstName);
        setVal("epLastName", currentPatient.lastName);
        setVal("epDob", currentPatient.dateOfBirth || "");
        setVal("epGender", currentPatient.gender || "");
        setVal("epPhone", currentPatient.phone);
        setVal("epEmail", currentPatient.email);
        setVal("epAddress", currentPatient.address);
        setVal("epNationality", currentPatient.nationality);
        setVal("epOccupation", currentPatient.occupation);
        setVal("epEmergencyContact", currentPatient.emergencyContact);
        setVal("epReferralSource", currentPatient.referralSource);

        Modal.open("editPatientModal");
    }

    async function savePatientEdits(e) {
        e.preventDefault();
        if (!canEditPatient()) return;

        const body = {
            firstName: document.getElementById("epFirstName").value.trim(),
            lastName: document.getElementById("epLastName").value.trim(),
            dateOfBirth: document.getElementById("epDob").value || null,
            gender: document.getElementById("epGender").value || null,
            phone: document.getElementById("epPhone").value.trim(),
            email: document.getElementById("epEmail").value.trim() || null,
            address: document.getElementById("epAddress").value.trim() || null,
            nationality: document.getElementById("epNationality").value.trim() || null,
            occupation: document.getElementById("epOccupation").value.trim() || null,
            emergencyContact: document.getElementById("epEmergencyContact").value.trim() || null,
            referralSource: document.getElementById("epReferralSource").value.trim() || null,
        };

        try {
            currentPatient = await API.put(`/patients/${patientId}`, body);
            Toast.show("Patient updated successfully.", "success");
            Modal.close("editPatientModal");
            renderProfile(currentPatient);
            renderOverview(currentPatient);
        } catch (err) {
            // API handles toast
        }
    }

    async function exportPatientRecord() {
        try {
            await API.downloadBlob(`/patients/export/${patientId}/pdf`, `patient-record-${patientId}.pdf`);
            Toast.show("Patient record exported.", "success");
        } catch (err) {
            Toast.show("Failed to export patient record.", "error");
        }
    }

    async function openNewNoteModal() {
        const select = document.getElementById("cnAppointmentId");
        if (!select) return;

        select.innerHTML = `<option value="">Loading appointments…</option>`;
        Modal.open("clinicalNoteModal");

        try {
            const data = await API.get(`/appointments?patientId=${patientId}&size=50&sort=startTime,desc`);
            const appts = (data.content || []).filter(
                (a) => a.status !== "CANCELLED" && a.status !== "NO_SHOW",
            );

            if (!appts.length) {
                select.innerHTML = `<option value="">No eligible appointments</option>`;
                return;
            }

            select.innerHTML =
                `<option value="">Select appointment…</option>` +
                appts
                    .map(
                        (a) =>
                            `<option value="${a.id}">${Utils.formatDateTime(a.startTime)} — ${Utils.escapeHtml(a.reason || "Visit")} (${a.status})</option>`,
                    )
                    .join("");
        } catch (err) {
            select.innerHTML = `<option value="">Failed to load appointments</option>`;
        }

        const content = document.getElementById("cnContent");
        if (content) {
            content.innerText = "Presenting Complaint:\n\nExamination:\n\nImpression / Diagnosis:\n\nTreatment Plan:\n\nTreatment Done:\n";
        }
        const attachments = document.getElementById("cnAttachments");
        if (attachments) {
            attachments.value = "";
        }
    }

    async function saveClinicalNote(e) {
        e.preventDefault();
        const appointmentId = document.getElementById("cnAppointmentId")?.value;
        const cnEl = document.getElementById("cnContent");
        const notesContent = cnEl ? (cnEl.innerText || "").trim() : "";

        if (!appointmentId) {
            Toast.show("Please select an appointment.", "error");
            return;
        }

        if (notesContent.length < 10) {
            Toast.show("Please fill out the clinical notes.", "error");
            return;
        }

        try {
            const note = await API.post("/clinical/notes", { appointmentId, notesContent });
            
            const fileInput = document.getElementById('cnAttachments');
            if (fileInput && fileInput.files.length > 0) {
                const formData = new FormData();
                for (let i = 0; i < fileInput.files.length; i++) {
                    formData.append('files', fileInput.files[i]);
                }
                
                try {
                    await API.upload(`/clinical/notes/${note.id}/attachments`, formData);
                } catch (err) {
                    console.error('Failed to upload attachments', err);
                    Toast.show('Note saved, but failed to upload some attachments', 'warning');
                }
            }

            Toast.show("Clinical note saved successfully.", "success");
            Modal.close("clinicalNoteModal");
            clinicalNotesLoaded = false;
            loadClinicalNotes();
        } catch (err) {
            // API handles toast
        }
    }

    function isOutsideWorkingHours() {
        const now = new Date();
        const hour = now.getHours();
        return hour < 8 || hour >= 16;
    }

    async function openQuickWalkInFromPatient() {
        if (!currentPatient) {
            Toast.show("Patient data not loaded.", "error");
            return;
        }

        // Reset form
        const form = document.getElementById("pqwForm");
        if (form) form.reset();

        const emergencyCheckbox = document.getElementById("pqwIsEmergency");
        const emergencyGroup = document.getElementById("pqwEmergencyGroup");
        const warningEl = document.getElementById("pqwOutOfHoursWarning");

        if (emergencyCheckbox) emergencyCheckbox.checked = false;
        if (emergencyGroup) emergencyGroup.style.display = "none";

        // Check working hours
        if (isOutsideWorkingHours()) {
            if (warningEl) warningEl.style.display = "block";
            if (emergencyCheckbox) emergencyCheckbox.checked = true;
            if (emergencyGroup) emergencyGroup.style.display = "block";
        } else {
            if (warningEl) warningEl.style.display = "none";
        }

        // Emergency checkbox toggle
        if (emergencyCheckbox) {
            emergencyCheckbox.onchange = () => {
                if (emergencyGroup) {
                    emergencyGroup.style.display = emergencyCheckbox.checked ? "block" : "none";
                }
                if (!emergencyCheckbox.checked) {
                    const reasonEl = document.getElementById("pqwEmergencyReason");
                    if (reasonEl) reasonEl.value = "";
                }
            };
        }

        // Load dentists
        try {
            const dentists = await API.get("/admin/staff/dentists");
            const select = document.getElementById("pqwDentistSelect");
            if (select) {
                select.innerHTML =
                    '<option value="">-- Choose Provider --</option>' +
                    dentists
                        .map(
                            (d) =>
                                `<option value="${d.id}">Dr. ${d.firstName} ${d.lastName}</option>`,
                        )
                        .join("");
            }
            Modal.open("patientQuickWalkInModal");
        } catch (e) {
            Toast.show("Failed to load dentists list", "error");
        }
    }

    async function submitQuickWalkInFromPatient() {
        if (!currentPatient) return;

        const dentistId = document.getElementById("pqwDentistSelect")?.value;
        const reasonForVisit = document.getElementById("pqwReasonForVisit")?.value?.trim();
        const xRayOnly = document.getElementById("pqwXRayOnly")?.checked || false;
        const isEmergency = document.getElementById("pqwIsEmergency")?.checked || false;
        const emergencyReason = document.getElementById("pqwEmergencyReason")?.value?.trim() || null;
        const notes = document.getElementById("pqwNotes")?.value?.trim() || null;

        if (!dentistId || !reasonForVisit) {
            Toast.show("Please select a dentist and enter reason for visit.", "warning");
            return;
        }

        if (isOutsideWorkingHours() && !isEmergency) {
            Toast.show("Walk-in is outside working hours (8 AM – 4 PM). Please mark as Emergency to proceed.", "warning");
            return;
        }

        if (isEmergency && !emergencyReason) {
            Toast.show("Please provide a reason for the emergency override.", "warning");
            return;
        }

        const payload = {
            firstName: currentPatient.firstName,
            lastName: currentPatient.lastName,
            dateOfBirth: currentPatient.dateOfBirth || null,
            gender: currentPatient.gender || null,
            phone: currentPatient.phone,
            email: currentPatient.email || null,
            address: currentPatient.address || null,
            nationality: currentPatient.nationality || null,
            occupation: currentPatient.occupation || null,
            emergencyContact: currentPatient.emergencyContact || null,
            referralSource: currentPatient.referralSource || null,
            dentistId: dentistId,
            xRayOnly: xRayOnly,
            isEmergency: isEmergency,
            emergencyReason: emergencyReason,
            reasonForVisit: reasonForVisit,
            notes: notes,
        };

        const btn = document.getElementById("pqwSubmitBtn");
        if (btn) {
            btn.disabled = true;
            btn.innerHTML = '<i class="fas fa-spinner fa-spin"></i> Processing...';
        }

        try {
            await API.post("/queue/walk-in", payload);
            Toast.show("Patient checked in successfully!", "success");
            Modal.close("patientQuickWalkInModal");
            loadPatientAppointments();
            checkActiveTreatment();
        } catch (e) {
            // Error handled by API
        } finally {
            if (btn) {
                btn.disabled = false;
                btn.innerHTML = '<i class="fas fa-check"></i> Check In Now';
            }
        }
    }

    function openEditNote(noteId, appointmentId, encodedContent) {
        const editNoteId = document.getElementById('editNoteId');
        const editNoteAppointmentId = document.getElementById('editNoteAppointmentId');
        const patientName = currentPatient ? `${currentPatient.firstName} ${currentPatient.lastName}` : 'Patient';
        
        const infoEl = document.getElementById('editNotePatientInfo');
        if (infoEl) infoEl.textContent = `Patient: ${patientName}`;
        
        if (editNoteId) editNoteId.value = noteId;
        if (editNoteAppointmentId) editNoteAppointmentId.value = appointmentId;
        
        const rawText = decodeURIComponent(encodedContent || '');
        const enc = document.getElementById('editNoteContent');
        if (enc) enc.innerText = rawText;
        
        Modal.open('editNoteModal');
    }

    async function updateClinicalNote(e) {
        e.preventDefault();
        const noteId = document.getElementById('editNoteId').value;
        const appointmentId = document.getElementById('editNoteAppointmentId').value;
        const noteContentEl = document.getElementById('editNoteContent');
        const notesContent = noteContentEl ? noteContentEl.innerText.trim() : '';

        if (notesContent.length < 10) {
            Toast.show('Please fill out the clinical notes (min 10 characters)', 'error');
            return;
        }

        try {
            await API.put(`/clinical/notes/${noteId}`, { appointmentId, notesContent });
            Toast.show('Note updated successfully!', 'success');
            Modal.close('editNoteModal');
            clinicalNotesLoaded = false;
            loadClinicalNotes();
        } catch (err) {
            // Error handled by API
        }
    }

    return {
        downloadNotePdf,
        downloadDocument,
        openEditPatientModal,
        exportPatientRecord,
        openNewNoteModal,
        loadPatient,
        openQuickWalkInFromPatient,
        submitQuickWalkInFromPatient,
        openEditNote,
        updateClinicalNote,
        switchTab,
    };
})();

window.PatientDetail = PatientDetail;
window.openEditPatientModal = () => PatientDetail.openEditPatientModal();
window.exportPatientRecord = () => PatientDetail.exportPatientRecord();
window.openNewNoteModal = () => PatientDetail.openNewNoteModal();

