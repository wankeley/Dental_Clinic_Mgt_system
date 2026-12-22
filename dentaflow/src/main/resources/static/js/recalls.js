/**
 * DentaFlow — Recall & Follow-Up List
 * Lists patients overdue for routine check-ups and lets the front desk send
 * one-click WhatsApp reminders or open the patient profile to book.
 */
const RecallsPage = (() => {
    let recalls = [];

    document.addEventListener("DOMContentLoaded", async () => {
        if (window.authService && !window.authService.initialized) {
            await window.authService.init();
        }
        document.getElementById("recallMonths")?.addEventListener("change", load);
        document.getElementById("recallSearch")?.addEventListener("input", Utils.debounce(load, 250));
        load();
    });

    async function load() {
        const months = document.getElementById("recallMonths")?.value || 6;
        const search = document.getElementById("recallSearch")?.value?.trim() || "";
        const tbody = document.getElementById("recallsTableBody");
        if (tbody) {
            tbody.innerHTML = `<tr><td colspan="7" style="padding:24px;"><div class="skeleton" style="height:18px;width:60%;margin-bottom:10px;"></div><div class="skeleton" style="height:18px;width:40%;"></div></td></tr>`;
        }
        try {
            const params = new URLSearchParams({ months });
            if (search) params.append("search", search);
            recalls = (await API.get(`/recalls?${params.toString()}`)) || [];
        } catch (_) {
            recalls = [];
        }
        renderStats();
        renderTable();
    }

    function renderStats() {
        const set = (id, v) => { const el = document.getElementById(id); if (el) el.textContent = v; };
        set("recallStatTotal", recalls.length);
        set("recallStatUnreminded", recalls.filter((r) => !r.lastReminderAt).length);
        set("recallStatLongOverdue", recalls.filter((r) => (r.monthsSinceVisit || 0) >= 12).length);
    }

    function renderTable() {
        const tbody = document.getElementById("recallsTableBody");
        if (!tbody) return;
        if (!recalls.length) {
            tbody.innerHTML = `
            <tr><td colspan="7">
                <div class="empty-state">
                    <div class="empty-state__icon"><i class="fa-solid fa-circle-check" style="color:var(--success);"></i></div>
                    <div class="empty-state__title">All caught up!</div>
                    <p class="empty-state__desc">No patients match this recall window without an upcoming appointment.</p>
                </div>
            </td></tr>`;
            return;
        }

        tbody.innerHTML = recalls.map((r) => {
            const badgeClass = r.monthsSinceVisit >= 12 ? "danger" : r.monthsSinceVisit >= 6 ? "warning" : "info";
            return `
            <tr>
                <td>
                    <a href="/patient-detail.html?id=${r.patientId}" style="font-weight:600;">${Utils.escapeHtml(r.patientName)}</a>
                    <div style="font-size:0.75rem;color:var(--text-tertiary);font-family:monospace;">${Utils.escapeHtml(r.mrn || "—")}</div>
                </td>
                <td>${Utils.escapeHtml(r.phone || "—")}</td>
                <td>${Utils.formatDate(r.lastVisit)}</td>
                <td>${Utils.escapeHtml(r.lastReason || "—")}</td>
                <td><span class="badge badge-${badgeClass}">${r.monthsSinceVisit} mo ago</span></td>
                <td>${r.lastReminderAt ? `<span class="badge badge-success" title="${Utils.formatDateTime(r.lastReminderAt)}">${Utils.formatDate(r.lastReminderAt)}</span>` : `<span class="badge badge-neutral">Not yet</span>`}</td>
                <td style="text-align:right;white-space:nowrap;">
                    <button class="btn btn-sm" style="background:#16a34a;color:#fff;border:none;margin-right:4px;" onclick="RecallsPage.sendWhatsApp('${r.patientId}')" title="Send WhatsApp check-up reminder">
                        <i class="fa-brands fa-whatsapp"></i> Remind
                    </button>
                    <a href="/appointments.html" class="btn btn-secondary btn-sm" title="Book appointment">Book</a>
                </td>
            </tr>`;
        }).join("");
    }

    async function sendWhatsApp(patientId) {
        const r = recalls.find((x) => x.patientId === patientId);
        if (!r) return;
        const digits = (r.phone || "").replace(/\D/g, "");
        if (!digits) {
            Toast.show("This patient has no phone number on file.", "warning");
            return;
        }
        // Convert Ghana local 0XX numbers to 233XX
        const intl = digits.startsWith("0") && digits.length === 10 ? "233" + digits.slice(1) : digits;
        const text = `Hello ${r.patientName}, it's been about ${r.monthsSinceVisit} months since your last visit at Michigan Dental Clinic. We recommend a routine dental check-up and cleaning every 6 months. Reply to this message or call us to book a convenient time!`;
        window.open(`https://wa.me/${intl}?text=${encodeURIComponent(text)}`, "_blank");
        try {
            await API.post(`/recalls/${patientId}/reminded`, {});
            Toast.show("Reminder recorded.", "success");
            load();
        } catch (_) { /* non-critical */ }
    }

    return { load, sendWhatsApp };
})();

window.RecallsPage = RecallsPage;
