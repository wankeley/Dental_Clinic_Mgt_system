/**
 * DentaFlow — Patient Medical Alert Banner & Editor
 * Displays high-visibility allergy, chronic condition, and medication alerts
 * at the top of the patient profile so clinicians never miss critical risks.
 */
const MedicalAlerts = (() => {
    const FLAG_LABELS = {
        HYPERTENSION:      "Hypertension",
        DIABETES:          "Diabetes",
        ASTHMA:            "Asthma",
        SICKLE_CELL:       "Sickle Cell",
        HEART_DISEASE:     "Heart Disease",
        BLEEDING_DISORDER: "Bleeding Disorder",
        ON_BLOOD_THINNERS: "Blood Thinners",
        PREGNANT:          "Pregnant",
        HEPATITIS:         "Hepatitis",
        HIV:               "HIV+",
        EPILEPSY:          "Epilepsy",
        KIDNEY_DISEASE:    "Kidney Disease",
    };

    let patientId = null;
    let data = null;
    let canEdit = false;
    const esc = (s) => (window.Utils ? Utils.escapeHtml(s) : String(s ?? ""));

    async function init(id) {
        patientId = id;
        const auth = window.authService;
        canEdit = !!auth?.hasAnyPermission?.("PATIENT_EDIT", "CLINICAL_EDIT") || !!auth?.isSuperAdmin?.();
        await refresh();
    }

    async function refresh() {
        const container = document.getElementById("medicalAlertBanner");
        if (!container || !patientId) return;
        try {
            data = await API.get(`/patients/${patientId}/medical-alerts`, { silent: true });
        } catch (_) {
            data = null;
        }
        render(container);
    }

    function render(container) {
        if (!data) {
            container.style.display = "none";
            return;
        }
        container.style.display = "block";
        const flags = data.flags || [];
        const hasRisk = data.hasAlerts;
        const hasMeds = !!(data.currentMedications && data.currentMedications.trim());

        if (!hasRisk && !hasMeds && !data.bloodGroup) {
            container.innerHTML = `
            <div class="med-alert med-alert--clear">
                <div class="med-alert__main">
                    <i class="fa-solid fa-shield-heart" style="color:var(--success);font-size:1.1rem;"></i>
                    <span>No medical alerts or allergies recorded.</span>
                </div>
                ${canEdit ? `<button class="btn btn-secondary btn-sm" onclick="MedicalAlerts.openModal()"><i class="fa-solid fa-plus"></i> Add Medical Alert</button>` : ""}
            </div>`;
            return;
        }

        const chips = flags.map((f) => `<span class="med-flag">${esc(FLAG_LABELS[f] || f)}</span>`).join("");
        const blood = data.bloodGroup ? `<span class="med-flag med-flag--blood">Blood: ${esc(data.bloodGroup)}</span>` : "";

        container.innerHTML = `
        <div class="med-alert ${hasRisk ? "med-alert--danger" : "med-alert--info"}">
            <div class="med-alert__body">
                <div class="med-alert__title">
                    <i class="fa-solid ${hasRisk ? "fa-triangle-exclamation" : "fa-notes-medical"}"></i>
                    <span>${hasRisk ? "MEDICAL ALERT" : "Medical Summary"}</span>
                    <div class="med-alert__flags">${chips}${blood}</div>
                </div>
                <div class="med-alert__details">
                    ${data.allergies ? `<div><strong>Allergies:</strong> ${esc(data.allergies)}</div>` : ""}
                    ${data.underlyingConditions ? `<div><strong>Conditions:</strong> ${esc(data.underlyingConditions)}</div>` : ""}
                    ${hasMeds ? `<div><strong>Medications:</strong> ${esc(data.currentMedications)}</div>` : ""}
                </div>
            </div>
            ${canEdit ? `<button class="btn btn-secondary btn-sm" onclick="MedicalAlerts.openModal()" style="flex-shrink:0;"><i class="fa-solid fa-pen"></i> Edit</button>` : ""}
        </div>`;
    }

    function ensureModal() {
        if (document.getElementById("medicalAlertModal")) return;
        const div = document.createElement("div");
        div.className = "modal-overlay";
        div.id = "medicalAlertModal";
        div.innerHTML = `
        <div class="modal" style="max-width:600px;">
            <div class="modal__header">
                <h3 class="modal__title"><i class="fa-solid fa-triangle-exclamation" style="color:var(--danger);margin-right:6px;"></i>Medical Alerts &amp; History</h3>
                <button class="modal__close" type="button" onclick="Modal.close('medicalAlertModal')">&times;</button>
            </div>
            <div class="modal__body">
                <div class="form-group">
                    <label>Quick Risk Flags (click to toggle)</label>
                    <div id="maFlagsGrid" class="ma-flags-grid">
                        ${Object.entries(FLAG_LABELS).map(([k, label]) => `
                            <label class="ma-flag-opt"><input type="checkbox" value="${k}" /> <span>${esc(label)}</span></label>`).join("")}
                    </div>
                </div>
                <div class="form-row">
                    <div class="form-group" style="flex:2;">
                        <label for="maAllergies">Allergies (Drugs, Latex, Anaesthesia)</label>
                        <input class="form-control" id="maAllergies" placeholder="e.g. Penicillin, Latex, Lidocaine" />
                    </div>
                    <div class="form-group" style="flex:1;">
                        <label for="maBloodGroup">Blood Group</label>
                        <select class="form-control" id="maBloodGroup">
                            <option value="">Unknown</option>
                            ${["A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"].map((b) => `<option value="${b}">${b}</option>`).join("")}
                        </select>
                    </div>
                </div>
                <div class="form-group">
                    <label for="maConditions">Other Conditions / Notes</label>
                    <textarea class="form-control" id="maConditions" rows="2" placeholder="e.g. Controlled hypertension, history of fainting"></textarea>
                </div>
                <div class="form-group">
                    <label for="maMeds">Current Medications</label>
                    <textarea class="form-control" id="maMeds" rows="2" placeholder="e.g. Amlodipine 5mg daily, Aspirin 75mg"></textarea>
                </div>
            </div>
            <div class="modal__footer">
                <button class="btn btn-secondary" type="button" onclick="Modal.close('medicalAlertModal')">Cancel</button>
                <button class="btn btn-primary" type="button" id="maSaveBtn" onclick="MedicalAlerts.save()">Save Alerts</button>
            </div>
        </div>`;
        document.body.appendChild(div);
    }

    function openModal() {
        ensureModal();
        const active = new Set(data?.flags || []);
        document.querySelectorAll("#maFlagsGrid input[type=checkbox]").forEach((cb) => {
            cb.checked = active.has(cb.value);
        });
        document.getElementById("maAllergies").value = data?.allergies || "";
        document.getElementById("maBloodGroup").value = data?.bloodGroup || "";
        document.getElementById("maConditions").value = data?.underlyingConditions || "";
        document.getElementById("maMeds").value = data?.currentMedications || "";
        Modal.open("medicalAlertModal");
    }

    async function save() {
        const flags = [...document.querySelectorAll("#maFlagsGrid input[type=checkbox]:checked")].map((cb) => cb.value);
        const payload = {
            flags,
            allergies: document.getElementById("maAllergies").value.trim() || null,
            bloodGroup: document.getElementById("maBloodGroup").value || null,
            underlyingConditions: document.getElementById("maConditions").value.trim() || null,
            currentMedications: document.getElementById("maMeds").value.trim() || null,
        };
        const btn = document.getElementById("maSaveBtn");
        try {
            if (btn) { btn.disabled = true; btn.textContent = "Saving..."; }
            data = await API.put(`/patients/${patientId}/medical-alerts`, payload);
            Toast.show("Medical alerts updated.", "success");
            Modal.close("medicalAlertModal");
            const container = document.getElementById("medicalAlertBanner");
            if (container) render(container);
        } catch (_) { /* handled */ } finally {
            if (btn) { btn.disabled = false; btn.textContent = "Save Alerts"; }
        }
    }

    return { init, refresh, openModal, save };
})();

window.MedicalAlerts = MedicalAlerts;
