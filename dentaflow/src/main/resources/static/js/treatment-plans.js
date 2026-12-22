/**
 * DentaFlow — Phased Treatment Plans & Cost Estimates
 * Allows dentists/staff to build phased plans per tooth, track patient acceptance,
 * mark procedures complete, print/share estimates via WhatsApp, and convert
 * un-invoiced procedures into an invoice in one click.
 */
const TreatmentPlans = (() => {
    let patientId = null;
    let plans = [];
    let catalog = [];
    let editingPlanId = null;
    let draftItems = [];
    let loaded = false;
    let canEdit = false;
    let canBill = false;

    const STATUS_META = {
        DRAFT:       { label: "Draft",       badge: "neutral" },
        PRESENTED:   { label: "Presented",   badge: "info" },
        ACCEPTED:    { label: "Accepted",    badge: "success" },
        IN_PROGRESS: { label: "In Progress", badge: "warning" },
        COMPLETED:   { label: "Completed",   badge: "success" },
        DECLINED:    { label: "Declined",    badge: "danger" },
    };

    const esc = (s) => (window.Utils ? Utils.escapeHtml(s) : String(s ?? ""));
    const money = (v) => (window.Currency ? Currency.format(v || 0) : `₵${Number(v || 0).toFixed(2)}`);

    function init(id) {
        patientId = id;
        const auth = window.authService;
        canEdit = !!auth?.hasPermission?.("CLINICAL_EDIT") || !!auth?.isSuperAdmin?.();
        canBill = !!auth?.hasPermission?.("BILLING_EDIT") || !!auth?.isSuperAdmin?.() || !!auth?.isClinicAdmin?.();
    }

    async function load(force = false) {
        if (loaded && !force) return;
        loaded = true;
        const root = document.getElementById("treatmentPlansRoot");
        if (!root) return;
        root.innerHTML = `<div class="card"><div class="card__body"><div class="skeleton" style="height:20px;width:40%;margin-bottom:12px;"></div><div class="skeleton" style="height:60px;width:100%;"></div></div></div>`;
        try {
            const [planList, procList] = await Promise.all([
                API.get(`/patients/${patientId}/treatment-plans`),
                catalog.length ? Promise.resolve(catalog) : API.get("/settings/procedures?activeOnly=true").catch(() => []),
            ]);
            plans = planList || [];
            catalog = procList || [];
        } catch (e) {
            plans = [];
        }
        render();
    }

    function render() {
        const root = document.getElementById("treatmentPlansRoot");
        if (!root) return;

        const header = `
        <div class="card" style="margin-bottom:var(--space-md);">
            <div class="card__header" style="flex-wrap:wrap;gap:10px;">
                <div>
                    <h3 class="card__title"><i class="fa-solid fa-clipboard-list" style="color:var(--primary);margin-right:6px;"></i>Treatment Plans &amp; Cost Estimates</h3>
                    <div style="font-size:0.82rem;color:var(--text-secondary);">Group procedures into phases, share estimates with the patient, and convert to an invoice in one click.</div>
                </div>
                ${canEdit ? `<button class="btn btn-primary btn-sm" onclick="TreatmentPlans.openEditor()"><i class="fa-solid fa-plus" style="margin-right:4px;"></i>New Treatment Plan</button>` : ""}
            </div>
        </div>`;

        if (!plans.length) {
            root.innerHTML = header + `
            <div class="card"><div class="card__body">
                <div class="empty-state">
                    <div class="empty-state__icon"><i class="fa-solid fa-clipboard-list"></i></div>
                    <div class="empty-state__title">No treatment plans yet</div>
                    <p class="empty-state__desc">${canEdit ? "Create a treatment plan here or select teeth on the Tooth Chart and click Plan." : "No treatment plans have been created for this patient."}</p>
                    ${canEdit ? `<button class="btn btn-primary btn-sm" style="margin-top:12px;" onclick="TreatmentPlans.openEditor()"><i class="fa-solid fa-plus"></i> Create Treatment Plan</button>` : ""}
                </div>
            </div></div>`;
            return;
        }

        root.innerHTML = header + plans.map(renderPlanCard).join("");
    }

    function renderPlanCard(p) {
        const sm = STATUS_META[p.status] || { label: p.status, badge: "neutral" };
        const pct = p.itemCount > 0 ? Math.round((p.completedCount / p.itemCount) * 100) : 0;
        const uninvoiced = (p.items || []).filter((i) => i.status !== "CANCELLED" && !i.invoiced);

        // Group items by phase
        const phases = {};
        (p.items || []).forEach((i) => {
            const ph = i.phase || 1;
            if (!phases[ph]) phases[ph] = [];
            phases[ph].push(i);
        });

        const phasesHtml = Object.keys(phases).sort((a, b) => Number(a) - Number(b)).map((ph) => {
            const items = phases[ph];
            const phaseTotal = items.filter((i) => i.status !== "CANCELLED").reduce((s, i) => s + Number(i.lineTotal || 0), 0);
            return `
            <div class="tp-phase">
                <div class="tp-phase__head">
                    <span>Phase ${ph}</span>
                    <span>${money(phaseTotal)}</span>
                </div>
                <div class="data-table-wrapper">
                    <table class="data-table" style="margin:0;">
                        <thead>
                            <tr>
                                <th style="width:42px;">Done</th>
                                <th style="width:76px;">Tooth</th>
                                <th>Procedure</th>
                                <th style="width:60px;text-align:right;">Qty</th>
                                <th style="width:110px;text-align:right;">Unit Price</th>
                                <th style="width:110px;text-align:right;">Total</th>
                                <th style="width:120px;">Billing</th>
                            </tr>
                        </thead>
                        <tbody>
                        ${items.map((it) => {
                            const done = it.status === "COMPLETED";
                            const cancelled = it.status === "CANCELLED";
                            return `
                            <tr style="${cancelled ? "opacity:.45;text-decoration:line-through;" : ""}">
                                <td>
                                    <input type="checkbox" ${done ? "checked" : ""} ${!canEdit || cancelled ? "disabled" : ""}
                                           onchange="TreatmentPlans.toggleItem('${p.id}','${it.id}', this.checked)"
                                           title="Mark procedure completed" style="width:16px;height:16px;cursor:pointer;" />
                                </td>
                                <td>${it.toothNumber ? `<span class="badge badge-info">#${esc(it.toothNumber)}</span>` : "—"}</td>
                                <td>
                                    <div style="font-weight:500;">${esc(it.procedureName)}</div>
                                    ${it.notes ? `<div style="font-size:0.76rem;color:var(--text-secondary);">${esc(it.notes)}</div>` : ""}
                                </td>
                                <td style="text-align:right;">${it.quantity}</td>
                                <td style="text-align:right;">${money(it.unitPrice)}</td>
                                <td style="text-align:right;font-weight:600;">${money(it.lineTotal)}</td>
                                <td>
                                    ${it.invoiced
                                        ? `<span class="badge badge-success" title="${esc(it.invoiceNumber || "Invoiced")}"><i class="fa-solid fa-receipt"></i> ${esc(it.invoiceNumber || "Invoiced")}</span>`
                                        : `<span class="badge badge-neutral">Unbilled</span>`}
                                </td>
                            </tr>`;
                        }).join("")}
                        </tbody>
                    </table>
                </div>
            </div>`;
        }).join("");

        return `
        <div class="card tp-card" style="margin-bottom:var(--space-lg);">
            <div class="card__header" style="flex-wrap:wrap;gap:10px;">
                <div>
                    <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
                        <h3 class="card__title" style="margin:0;">${esc(p.title)}</h3>
                        <span class="badge badge-${sm.badge}">${sm.label}</span>
                    </div>
                    <div style="font-size:0.78rem;color:var(--text-secondary);margin-top:3px;">
                        Created ${p.createdAt ? Utils.formatDate(p.createdAt) : "—"} ${p.createdByName ? `by ${esc(p.createdByName)}` : ""}
                        · ${p.completedCount}/${p.itemCount} procedures completed (${pct}%)
                    </div>
                </div>
                <div style="display:flex;gap:6px;flex-wrap:wrap;align-items:center;">
                    ${p.status === "DRAFT" ? `<button class="btn btn-secondary btn-sm" onclick="TreatmentPlans.setStatus('${p.id}','PRESENTED')">Mark Presented</button>` : ""}
                    ${["DRAFT", "PRESENTED"].includes(p.status) ? `<button class="btn btn-success btn-sm" onclick="TreatmentPlans.setStatus('${p.id}','ACCEPTED')"><i class="fa-solid fa-check"></i> Patient Accepted</button>` : ""}
                    ${["DRAFT", "PRESENTED"].includes(p.status) ? `<button class="btn btn-secondary btn-sm" onclick="TreatmentPlans.setStatus('${p.id}','DECLINED')">Declined</button>` : ""}
                    <button class="btn btn-secondary btn-sm" onclick="TreatmentPlans.shareWhatsApp('${p.id}')" title="Send estimate via WhatsApp">
                        <i class="fa-brands fa-whatsapp" style="color:#16a34a;"></i> Share
                    </button>
                    ${canBill && uninvoiced.length > 0 && p.status !== "DECLINED"
                        ? `<button class="btn btn-primary btn-sm" onclick="TreatmentPlans.convertToInvoice('${p.id}')"><i class="fa-solid fa-file-invoice-dollar"></i> Invoice (${uninvoiced.length})</button>` : ""}
                    ${canEdit && p.status !== "COMPLETED"
                        ? `<button class="btn btn-secondary btn-sm" onclick="TreatmentPlans.openEditor('${p.id}')" title="Edit plan"><i class="fa-solid fa-pen"></i></button>` : ""}
                    ${canEdit
                        ? `<button class="btn btn-secondary btn-sm" onclick="TreatmentPlans.removePlan('${p.id}')" title="Delete plan"><i class="fa-solid fa-trash" style="color:var(--danger);"></i></button>` : ""}
                </div>
            </div>
            <div class="card__body">
                <div class="tp-summary-bar">
                    <div class="tp-metric"><span>Estimated Total</span><strong>${money(p.estimatedTotal)}</strong></div>
                    <div class="tp-metric"><span>Completed Work</span><strong>${money(p.completedTotal)}</strong></div>
                    <div class="tp-metric"><span>Invoiced</span><strong>${money(p.invoicedTotal)}</strong></div>
                    <div class="tp-progress-wrap">
                        <div class="tp-progress"><div class="tp-progress__fill" style="width:${pct}%"></div></div>
                    </div>
                </div>
                ${p.notes ? `<div style="font-size:0.84rem;color:var(--text-secondary);margin-bottom:12px;padding:8px 12px;background:var(--bg-input);border-radius:var(--radius-sm);">${esc(p.notes)}</div>` : ""}
                ${phasesHtml}
            </div>
        </div>`;
    }

    // ── Editor Modal ──────────────────────────────────────────────────────

    function ensureModal() {
        if (document.getElementById("treatmentPlanModal")) return;
        const div = document.createElement("div");
        div.className = "modal-overlay";
        div.id = "treatmentPlanModal";
        div.innerHTML = `
        <div class="modal" style="max-width:780px;">
            <div class="modal__header">
                <h3 class="modal__title" id="tpModalTitle">New Treatment Plan</h3>
                <button class="modal__close" type="button" onclick="Modal.close('treatmentPlanModal')">&times;</button>
            </div>
            <div class="modal__body">
                <div class="form-row">
                    <div class="form-group" style="flex:2;">
                        <label for="tpTitle">Plan Title *</label>
                        <input class="form-control" id="tpTitle" placeholder="e.g. Comprehensive Restorative Plan" />
                    </div>
                    <div class="form-group" style="flex:1;">
                        <label for="tpCatalogSelect">Quick-Add from Catalog</label>
                        <select class="form-control" id="tpCatalogSelect">
                            <option value="">-- Pick Procedure --</option>
                        </select>
                    </div>
                </div>
                <div style="display:flex;justify-content:space-between;align-items:center;margin:8px 0;">
                    <label style="font-weight:600;font-size:0.86rem;margin:0;">Planned Procedures</label>
                    <button type="button" class="btn btn-secondary btn-sm" onclick="TreatmentPlans.addBlankRow()"><i class="fa-solid fa-plus"></i> Add Custom Row</button>
                </div>
                <div style="border:1px solid var(--border-color, rgba(0,0,0,0.08));border-radius:var(--radius-md);overflow:auto;max-height:300px;">
                    <table class="data-table" style="margin:0;">
                        <thead>
                            <tr>
                                <th style="width:65px;">Phase</th>
                                <th style="width:76px;">Tooth</th>
                                <th>Procedure *</th>
                                <th style="width:64px;">Qty</th>
                                <th style="width:110px;">Unit Price (₵)</th>
                                <th style="width:36px;"></th>
                            </tr>
                        </thead>
                        <tbody id="tpItemsBody"></tbody>
                    </table>
                </div>
                <div style="display:flex;justify-content:flex-end;margin-top:10px;font-size:1rem;">
                    Estimated Total:&nbsp;<strong id="tpDraftTotal">₵0.00</strong>
                </div>
                <div class="form-group" style="margin-top:10px;">
                    <label for="tpNotes">Notes for Patient / Clinical Notes</label>
                    <textarea class="form-control" id="tpNotes" rows="2" placeholder="Optional explanation of phases or payment options"></textarea>
                </div>
            </div>
            <div class="modal__footer">
                <button class="btn btn-secondary" type="button" onclick="Modal.close('treatmentPlanModal')">Cancel</button>
                <button class="btn btn-primary" type="button" id="tpSaveBtn" onclick="TreatmentPlans.savePlan()">Save Plan</button>
            </div>
        </div>`;
        document.body.appendChild(div);

        document.getElementById("tpCatalogSelect").addEventListener("change", (e) => {
            const idx = e.target.value;
            if (idx === "") return;
            const proc = catalog[Number(idx)];
            if (proc) {
                draftItems.push({
                    phase: draftItems.length ? draftItems[draftItems.length - 1].phase : 1,
                    toothNumber: "",
                    procedureName: proc.name,
                    quantity: 1,
                    unitPrice: Number(proc.defaultPrice || 0),
                    notes: "",
                });
                renderDraftRows();
            }
            e.target.value = "";
        });
    }

    async function openEditor(planId = null, prefill = null) {
        ensureModal();
        if (!catalog.length) {
            try { catalog = (await API.get("/settings/procedures?activeOnly=true")) || []; } catch (_) { catalog = []; }
        }
        const sel = document.getElementById("tpCatalogSelect");
        if (sel) {
            sel.innerHTML = `<option value="">-- Pick Procedure --</option>` +
                catalog.map((c, i) => `<option value="${i}">${esc(c.name)} (${money(c.defaultPrice)})</option>`).join("");
        }

        editingPlanId = planId;
        if (planId) {
            const p = plans.find((x) => x.id === planId);
            if (!p) return;
            document.getElementById("tpModalTitle").textContent = "Edit Treatment Plan";
            document.getElementById("tpTitle").value = p.title || "";
            document.getElementById("tpNotes").value = p.notes || "";
            draftItems = (p.items || []).map((i) => ({
                id: i.id,
                phase: i.phase || 1,
                toothNumber: i.toothNumber || "",
                procedureName: i.procedureName || "",
                quantity: i.quantity || 1,
                unitPrice: Number(i.unitPrice || 0),
                notes: i.notes || "",
                invoiced: i.invoiced,
            }));
        } else {
            document.getElementById("tpModalTitle").textContent = "New Treatment Plan";
            document.getElementById("tpTitle").value = prefill?.title || `Treatment Plan — ${Utils.formatDate(new Date().toISOString())}`;
            document.getElementById("tpNotes").value = "";
            if (prefill?.items?.length) {
                draftItems = prefill.items.map((it) => {
                    const match = catalog.find((c) => it.procedureName && c.name.toLowerCase().includes(it.procedureName.toLowerCase()));
                    return {
                        phase: 1,
                        toothNumber: it.toothNumber || "",
                        procedureName: match ? match.name : (it.procedureName || ""),
                        quantity: 1,
                        unitPrice: match ? Number(match.defaultPrice || 0) : 0,
                        notes: it.notes || "",
                    };
                });
            } else {
                draftItems = [{ phase: 1, toothNumber: "", procedureName: "", quantity: 1, unitPrice: 0, notes: "" }];
            }
        }
        renderDraftRows();
        Modal.open("treatmentPlanModal");
    }

    function addBlankRow() {
        draftItems.push({ phase: 1, toothNumber: "", procedureName: "", quantity: 1, unitPrice: 0, notes: "" });
        renderDraftRows();
    }

    function renderDraftRows() {
        const tbody = document.getElementById("tpItemsBody");
        if (!tbody) return;
        if (!draftItems.length) {
            tbody.innerHTML = `<tr><td colspan="6" style="text-align:center;color:var(--text-secondary);padding:16px;">Pick a procedure above or click Add Custom Row.</td></tr>`;
        } else {
            tbody.innerHTML = draftItems.map((it, idx) => `
            <tr>
                <td><input type="number" class="form-control" min="1" max="10" value="${it.phase}" onchange="TreatmentPlans._setField(${idx},'phase',Number(this.value)||1)" style="padding:4px 6px;"/></td>
                <td><input type="text" class="form-control" value="${esc(it.toothNumber)}" placeholder="e.g. 16" ${it.invoiced ? "disabled" : ""} onchange="TreatmentPlans._setField(${idx},'toothNumber',this.value)" style="padding:4px 6px;"/></td>
                <td><input type="text" class="form-control" value="${esc(it.procedureName)}" placeholder="Procedure name" ${it.invoiced ? "disabled" : ""} oninput="TreatmentPlans._setField(${idx},'procedureName',this.value)" style="padding:4px 6px;"/></td>
                <td><input type="number" class="form-control" min="1" value="${it.quantity}" ${it.invoiced ? "disabled" : ""} oninput="TreatmentPlans._setField(${idx},'quantity',Number(this.value)||1,true)" style="padding:4px 6px;"/></td>
                <td><input type="number" class="form-control" min="0" step="0.01" value="${it.unitPrice}" ${it.invoiced ? "disabled" : ""} oninput="TreatmentPlans._setField(${idx},'unitPrice',Number(this.value)||0,true)" style="padding:4px 6px;"/></td>
                <td>${it.invoiced ? `<i class="fa-solid fa-lock" title="Already invoiced" style="color:var(--text-tertiary);"></i>` : `<button type="button" class="btn btn-secondary btn-sm" onclick="TreatmentPlans._removeRow(${idx})" title="Remove">&times;</button>`}</td>
            </tr>`).join("");
        }
        updateDraftTotal();
    }

    function _setField(idx, field, value, recalc = false) {
        if (!draftItems[idx]) return;
        draftItems[idx][field] = value;
        if (recalc) updateDraftTotal();
    }

    function _removeRow(idx) {
        draftItems.splice(idx, 1);
        renderDraftRows();
    }

    function updateDraftTotal() {
        const total = draftItems.reduce((s, i) => s + (Number(i.quantity) || 1) * (Number(i.unitPrice) || 0), 0);
        const el = document.getElementById("tpDraftTotal");
        if (el) el.textContent = money(total);
    }

    async function savePlan() {
        const title = document.getElementById("tpTitle")?.value?.trim();
        const notes = document.getElementById("tpNotes")?.value?.trim() || null;
        if (!title) return Toast.show("Please enter a plan title.", "warning");
        const cleanItems = draftItems.filter((i) => i.procedureName && i.procedureName.trim());
        if (!cleanItems.length) return Toast.show("Add at least one procedure.", "warning");

        const payload = {
            title,
            notes,
            items: cleanItems.map((i) => ({
                id: i.id || null,
                phase: i.phase || 1,
                toothNumber: i.toothNumber?.trim() || null,
                procedureName: i.procedureName.trim(),
                quantity: Math.max(1, Number(i.quantity) || 1),
                unitPrice: Math.max(0, Number(i.unitPrice) || 0),
                notes: i.notes || null,
            })),
        };
        const btn = document.getElementById("tpSaveBtn");
        try {
            if (btn) { btn.disabled = true; btn.textContent = "Saving..."; }
            if (editingPlanId) {
                await API.put(`/treatment-plans/${editingPlanId}`, payload);
                Toast.show("Treatment plan updated.", "success");
            } else {
                await API.post(`/patients/${patientId}/treatment-plans`, payload);
                Toast.show("Treatment plan created.", "success");
            }
            Modal.close("treatmentPlanModal");
            await load(true);
        } catch (_) { /* handled */ } finally {
            if (btn) { btn.disabled = false; btn.textContent = "Save Plan"; }
        }
    }

    async function setStatus(planId, status) {
        try {
            await API.put(`/treatment-plans/${planId}/status?status=${status}`);
            Toast.show(`Plan marked as ${STATUS_META[status]?.label || status}.`, "success");
            await load(true);
        } catch (_) { /* handled */ }
    }

    async function toggleItem(planId, itemId, checked) {
        try {
            await API.put(`/treatment-plans/${planId}/items/${itemId}/status?status=${checked ? "COMPLETED" : "PLANNED"}`);
            await load(true);
        } catch (_) {
            await load(true);
        }
    }

    async function convertToInvoice(planId) {
        const plan = plans.find((p) => p.id === planId);
        const count = (plan?.items || []).filter((i) => i.status !== "CANCELLED" && !i.invoiced).length;
        if (!confirm(`Generate an invoice for ${count} unbilled procedure(s) from "${plan?.title}"?`)) return;
        try {
            const inv = await API.post(`/treatment-plans/${planId}/invoice`, {});
            Toast.show(`Invoice ${inv?.invoiceNumber || ""} created!`, "success");
            await load(true);
            if (window.PatientBilling) PatientBilling.init(patientId);
        } catch (_) { /* handled */ }
    }

    async function removePlan(planId) {
        if (!confirm("Delete this treatment plan?")) return;
        try {
            await API.delete(`/treatment-plans/${planId}`);
            Toast.show("Treatment plan deleted.", "success");
            await load(true);
        } catch (_) { /* handled */ }
    }

    function shareWhatsApp(planId) {
        const plan = plans.find((p) => p.id === planId);
        if (!plan) return;
        const phoneText = document.querySelector("#profilePhone .meta-value")?.textContent || "";
        const digits = phoneText.replace(/\D/g, "");
        const lines = [
            `Hello ${plan.patientName},`,
            `Here is your dental treatment estimate from Michigan Dental Clinic:`,
            `*${plan.title}*`,
            "",
            ...(plan.items || []).filter((i) => i.status !== "CANCELLED").map((i) =>
                `• Phase ${i.phase}: ${i.procedureName}${i.toothNumber ? ` (Tooth #${i.toothNumber})` : ""} — ${money(i.lineTotal)}`),
            "",
            `*Estimated Total: ${money(plan.estimatedTotal)}*`,
            "Please reply to confirm or schedule your visit. Thank you!",
        ];
        const msg = encodeURIComponent(lines.join("\n"));
        if (!digits) {
            navigator.clipboard?.writeText(lines.join("\n"));
            Toast.show("No phone number on file — estimate copied to clipboard.", "info");
            return;
        }
        // Normalize Ghana local 0XX numbers to 233XX for wa.me
        const intl = digits.startsWith("0") && digits.length === 10 ? "233" + digits.slice(1) : digits;
        window.open(`https://wa.me/${intl}?text=${msg}`, "_blank");
    }

    return {
        init, load, openEditor, addBlankRow, savePlan, setStatus, toggleItem,
        convertToInvoice, removePlan, shareWhatsApp, _setField, _removeRow,
    };
})();

window.TreatmentPlans = TreatmentPlans;
