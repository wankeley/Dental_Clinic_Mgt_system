/**
 * DentaFlow — Interactive Tooth Chart (Odontogram)
 * FDI notation. Click teeth to select them, choose a condition (and surfaces),
 * then record. Findings can be resolved, and selected teeth can be sent
 * straight into a new treatment plan.
 */
const DentalChart = (() => {
    const CONDITIONS = {
        CARIES:            { label: "Caries / Decay",     short: "C",   color: "#ef4444", surface: true,  suggest: "Composite Filling" },
        FILLING:           { label: "Filling",            short: "F",   color: "#3b82f6", surface: true },
        SEALANT:           { label: "Fissure Sealant",    short: "S",   color: "#22c55e", surface: true },
        FRACTURE:          { label: "Fracture",           short: "Fx",  color: "#ec4899", surface: true,  suggest: "Restoration" },
        CROWN:             { label: "Crown",              short: "CR",  color: "#eab308", surface: false },
        ROOT_CANAL:        { label: "Root Canal Treated", short: "RCT", color: "#a855f7", surface: false },
        MISSING:           { label: "Missing",            short: "X",   color: "#6b7280", surface: false },
        EXTRACTION_NEEDED: { label: "Needs Extraction",   short: "EXT", color: "#b91c1c", surface: false, suggest: "Extraction" },
        IMPLANT:           { label: "Implant",            short: "IMP", color: "#14b8a6", surface: false },
        BRIDGE:            { label: "Bridge",             short: "BR",  color: "#f97316", surface: false },
        VENEER:            { label: "Veneer",             short: "V",   color: "#60a5fa", surface: false },
        IMPACTED:          { label: "Impacted",           short: "IMC", color: "#92400e", surface: false, suggest: "Surgical Extraction" },
        MOBILITY:          { label: "Mobile",             short: "MOB", color: "#f59e0b", surface: false },
        WATCH:             { label: "Watch / Monitor",    short: "W",   color: "#d97706", surface: false },
    };

    const PERMANENT = {
        upper: ["18", "17", "16", "15", "14", "13", "12", "11", "21", "22", "23", "24", "25", "26", "27", "28"],
        lower: ["48", "47", "46", "45", "44", "43", "42", "41", "31", "32", "33", "34", "35", "36", "37", "38"],
    };
    const PRIMARY = {
        upper: ["55", "54", "53", "52", "51", "61", "62", "63", "64", "65"],
        lower: ["85", "84", "83", "82", "81", "71", "72", "73", "74", "75"],
    };

    const TOOTH_NAMES = { 1: "Central Incisor", 2: "Lateral Incisor", 3: "Canine", 4: "1st Premolar", 5: "2nd Premolar", 6: "1st Molar", 7: "2nd Molar", 8: "3rd Molar (Wisdom)" };
    const PRIMARY_NAMES = { 1: "Central Incisor", 2: "Lateral Incisor", 3: "Canine", 4: "1st Molar", 5: "2nd Molar" };

    let patientId = null;
    let entries = [];
    let history = [];
    let showHistory = false;
    let dentition = "permanent";
    let selected = new Set();
    let selectedCondition = "CARIES";
    let selectedSurfaces = new Set();
    let canEdit = false;
    let loaded = false;

    const esc = (s) => (window.Utils ? Utils.escapeHtml(s) : String(s ?? ""));

    function init(id) {
        patientId = id;
        canEdit = !!window.authService?.hasPermission?.("CLINICAL_EDIT") || !!window.authService?.isSuperAdmin?.();
    }

    async function load(force = false) {
        if (loaded && !force) return;
        loaded = true;
        const root = document.getElementById("dentalChartRoot");
        if (!root) return;
        renderShell(root);
        try {
            entries = (await API.get(`/patients/${patientId}/dental-chart`)) || [];
            if (showHistory) history = (await API.get(`/patients/${patientId}/dental-chart?includeHistory=true`)) || [];
        } catch (e) {
            entries = [];
        }
        // Auto-switch to primary teeth for young children with no permanent records
        renderChart();
        renderFindings();
    }

    // ── Layout ────────────────────────────────────────────────────────────

    function renderShell(root) {
        root.innerHTML = `
        <div class="odo-layout">
            <div class="card odo-chart-card">
                <div class="card__header" style="flex-wrap:wrap;gap:8px;">
                    <div>
                        <h3 class="card__title"><i class="fa-solid fa-tooth" style="color:var(--primary);margin-right:6px;"></i>Tooth Chart</h3>
                        <div class="odo-hint">${canEdit ? "Click teeth to select them, then record a finding on the right." : "View-only chart."}</div>
                    </div>
                    <div class="odo-toolbar">
                        <div class="odo-seg" role="group" aria-label="Dentition">
                            <button type="button" data-dent="permanent" class="${dentition === "permanent" ? "active" : ""}">Adult</button>
                            <button type="button" data-dent="primary" class="${dentition === "primary" ? "active" : ""}">Child</button>
                        </div>
                        ${canEdit ? `<button type="button" class="btn btn-secondary btn-sm" id="odoClearSel" title="Clear selection (Esc)">Clear</button>` : ""}
                    </div>
                </div>
                <div class="card__body">
                    <div class="odo-jaw-label">Upper <span>Patient's right ◀ ▶ Patient's left</span></div>
                    <div class="odo-row" id="odoUpper"></div>
                    <div class="odo-divider"></div>
                    <div class="odo-row" id="odoLower"></div>
                    <div class="odo-jaw-label">Lower</div>
                    <div class="odo-legend">
                        ${Object.entries(CONDITIONS).map(([k, c]) => `<span class="odo-legend__item"><i style="background:${c.color}"></i>${esc(c.label)}</span>`).join("")}
                    </div>
                </div>
            </div>
            ${canEdit ? `
            <div class="card odo-panel">
                <div class="card__header"><h3 class="card__title">Record Finding</h3></div>
                <div class="card__body">
                    <div class="odo-panel__label">Selected teeth</div>
                    <div id="odoSelected" class="odo-selected"><span class="odo-muted">None — click a tooth</span></div>
                    <div class="odo-panel__label">Condition</div>
                    <div class="odo-conditions">
                        ${Object.entries(CONDITIONS).map(([k, c]) => `
                            <button type="button" class="odo-cond ${k === selectedCondition ? "active" : ""}" data-cond="${k}" style="--c:${c.color}">
                                <i></i>${esc(c.label)}
                            </button>`).join("")}
                    </div>
                    <div id="odoSurfacesWrap">
                        <div class="odo-panel__label">Surfaces <span class="odo-muted">(optional)</span></div>
                        <div class="odo-surfaces">
                            ${[["M", "Mesial"], ["O", "Occlusal"], ["D", "Distal"], ["B", "Buccal"], ["L", "Lingual"]].map(([s, n]) => `<button type="button" data-surface="${s}" title="${n}">${s}</button>`).join("")}
                        </div>
                    </div>
                    <div class="odo-panel__label">Notes <span class="odo-muted">(optional)</span></div>
                    <input class="form-control" id="odoNotes" placeholder="e.g. Deep lesion, sensitive to cold" />
                    <div style="display:flex;gap:8px;margin-top:14px;flex-wrap:wrap;">
                        <button type="button" class="btn btn-primary" id="odoSave" style="flex:1;"><i class="fa-solid fa-check"></i> Record</button>
                        <button type="button" class="btn btn-secondary" id="odoPlan" title="Create a treatment plan for the selected teeth"><i class="fa-solid fa-clipboard-list"></i> Plan</button>
                    </div>
                </div>
            </div>` : ""}
        </div>
        <div class="card" style="margin-top:var(--space-lg);">
            <div class="card__header">
                <h3 class="card__title">Findings</h3>
                <label class="odo-muted" style="display:flex;align-items:center;gap:6px;cursor:pointer;">
                    <input type="checkbox" id="odoHistoryToggle" ${showHistory ? "checked" : ""}/> Show resolved history
                </label>
            </div>
            <div class="card__body" style="padding:0;" id="odoFindings"></div>
        </div>`;

        root.querySelectorAll("[data-dent]").forEach((b) => b.addEventListener("click", () => {
            dentition = b.dataset.dent;
            selected.clear();
            root.querySelectorAll("[data-dent]").forEach((x) => x.classList.toggle("active", x === b));
            renderChart();
            renderSelected();
        }));
        root.querySelector("#odoClearSel")?.addEventListener("click", clearSelection);
        root.querySelectorAll("[data-cond]").forEach((b) => b.addEventListener("click", () => {
            selectedCondition = b.dataset.cond;
            root.querySelectorAll("[data-cond]").forEach((x) => x.classList.toggle("active", x === b));
            updateSurfaceVisibility();
        }));
        root.querySelectorAll("[data-surface]").forEach((b) => b.addEventListener("click", () => {
            const s = b.dataset.surface;
            selectedSurfaces.has(s) ? selectedSurfaces.delete(s) : selectedSurfaces.add(s);
            b.classList.toggle("active", selectedSurfaces.has(s));
        }));
        root.querySelector("#odoSave")?.addEventListener("click", saveFinding);
        root.querySelector("#odoPlan")?.addEventListener("click", planSelected);
        root.querySelector("#odoHistoryToggle")?.addEventListener("change", async (e) => {
            showHistory = e.target.checked;
            if (showHistory) {
                try { history = (await API.get(`/patients/${patientId}/dental-chart?includeHistory=true`)) || []; } catch (_) { history = []; }
            }
            renderFindings();
        });
        updateSurfaceVisibility();

        document.addEventListener("keydown", (e) => {
            if (e.key === "Escape" && selected.size && document.getElementById("tab-dental-chart")?.classList.contains("active")) {
                clearSelection();
            }
        });
    }

    function updateSurfaceVisibility() {
        const wrap = document.getElementById("odoSurfacesWrap");
        if (wrap) wrap.style.display = CONDITIONS[selectedCondition]?.surface ? "" : "none";
    }

    // ── Tooth rendering ───────────────────────────────────────────────────

    function entriesFor(tooth) {
        return entries.filter((e) => e.toothNumber === tooth);
    }

    function surfaceRegion(tooth, letter) {
        const q = parseInt(tooth[0], 10);
        const upper = [1, 2, 5, 6].includes(q);
        const patientRight = [1, 4, 5, 8].includes(q);
        switch (letter) {
            case "O": case "I": return "center";
            case "B": case "F": return upper ? "top" : "bottom";
            case "L": case "P": return upper ? "bottom" : "top";
            case "M": return patientRight ? "right" : "left";
            case "D": return patientRight ? "left" : "right";
            default: return null;
        }
    }

    function toothSvg(tooth) {
        const list = entriesFor(tooth);
        const fills = { top: null, bottom: null, left: null, right: null, center: null };
        let crown = null, missing = false, extract = false, implant = false, watch = false, whole = null;

        // Oldest first so the most recent finding wins on a surface
        [...list].reverse().forEach((e) => {
            const c = CONDITIONS[e.condition];
            if (!c) return;
            if (c.surface) {
                const letters = (e.surfaces || "").split("").filter(Boolean);
                if (!letters.length) Object.keys(fills).forEach((k) => (fills[k] = c.color));
                letters.forEach((l) => {
                    const r = surfaceRegion(tooth, l);
                    if (r) fills[r] = c.color;
                });
            } else if (e.condition === "MISSING") missing = true;
            else if (e.condition === "EXTRACTION_NEEDED") extract = true;
            else if (e.condition === "CROWN") crown = c.color;
            else if (e.condition === "IMPLANT") implant = true;
            else if (e.condition === "WATCH") watch = true;
            else whole = c.color;
        });

        const base = "var(--odo-surface, #ffffff)";
        const stroke = "var(--odo-stroke, #94a3b8)";
        const f = (k) => fills[k] || (whole ? whole + "55" : base);
        return `
        <svg viewBox="0 0 40 40" class="odo-svg ${missing ? "is-missing" : ""}" aria-hidden="true">
            <polygon points="2,2 38,2 27,13 13,13" fill="${f("top")}" stroke="${stroke}" stroke-width="1"/>
            <polygon points="2,38 38,38 27,27 13,27" fill="${f("bottom")}" stroke="${stroke}" stroke-width="1"/>
            <polygon points="2,2 13,13 13,27 2,38" fill="${f("left")}" stroke="${stroke}" stroke-width="1"/>
            <polygon points="38,2 27,13 27,27 38,38" fill="${f("right")}" stroke="${stroke}" stroke-width="1"/>
            <rect x="13" y="13" width="14" height="14" fill="${f("center")}" stroke="${stroke}" stroke-width="1"/>
            ${crown ? `<rect x="1" y="1" width="38" height="38" rx="6" fill="none" stroke="${crown}" stroke-width="3"/>` : ""}
            ${implant ? `<circle cx="20" cy="20" r="6" fill="#14b8a6"/><line x1="20" y1="26" x2="20" y2="38" stroke="#14b8a6" stroke-width="3"/>` : ""}
            ${watch ? `<rect x="1" y="1" width="38" height="38" rx="6" fill="none" stroke="#d97706" stroke-width="2" stroke-dasharray="4 3"/>` : ""}
            ${missing ? `<line x1="4" y1="4" x2="36" y2="36" stroke="#6b7280" stroke-width="3"/><line x1="36" y1="4" x2="4" y2="36" stroke="#6b7280" stroke-width="3"/>` : ""}
            ${extract ? `<line x1="36" y1="4" x2="4" y2="36" stroke="#b91c1c" stroke-width="4"/>` : ""}
        </svg>`;
    }

    function toothName(tooth) {
        const q = parseInt(tooth[0], 10);
        const n = parseInt(tooth[1], 10);
        const names = q >= 5 ? PRIMARY_NAMES : TOOTH_NAMES;
        const side = [1, 4, 5, 8].includes(q) ? "Right" : "Left";
        const jaw = [1, 2, 5, 6].includes(q) ? "Upper" : "Lower";
        return `${jaw} ${side} ${names[n] || ""}`.trim();
    }

    function toothHtml(tooth, isUpper) {
        const list = entriesFor(tooth);
        const chips = [...new Set(list.map((e) => e.condition))].slice(0, 3)
            .map((c) => `<span class="odo-chip" style="background:${CONDITIONS[c]?.color || "#999"}">${CONDITIONS[c]?.short || "?"}</span>`).join("");
        const title = `${tooth} · ${toothName(tooth)}${list.length ? "\n" + list.map((e) => `• ${CONDITIONS[e.condition]?.label || e.condition}${e.surfaces ? " (" + e.surfaces + ")" : ""}`).join("\n") : ""}`;
        const number = `<span class="odo-num">${tooth}</span>`;
        return `
        <button type="button" class="odo-tooth ${selected.has(tooth) ? "selected" : ""} ${list.length ? "has-findings" : ""}"
                data-tooth="${tooth}" title="${esc(title)}" aria-label="Tooth ${tooth}" ${canEdit ? "" : "tabindex='-1'"}>
            ${isUpper ? number : ""}
            ${toothSvg(tooth)}
            <span class="odo-chips">${chips}</span>
            ${isUpper ? "" : number}
        </button>`;
    }

    function renderChart() {
        const set = dentition === "primary" ? PRIMARY : PERMANENT;
        const up = document.getElementById("odoUpper");
        const low = document.getElementById("odoLower");
        if (!up || !low) return;
        const half = set.upper.length / 2;
        const row = (teeth, isUpper) =>
            `<div class="odo-half">${teeth.slice(0, half).map((t) => toothHtml(t, isUpper)).join("")}</div>
             <div class="odo-midline"></div>
             <div class="odo-half">${teeth.slice(half).map((t) => toothHtml(t, isUpper)).join("")}</div>`;
        up.innerHTML = row(set.upper, true);
        low.innerHTML = row(set.lower, false);

        document.querySelectorAll(".odo-tooth").forEach((btn) => {
            btn.addEventListener("click", () => {
                if (!canEdit) {
                    highlightFindings(btn.dataset.tooth);
                    return;
                }
                const t = btn.dataset.tooth;
                selected.has(t) ? selected.delete(t) : selected.add(t);
                btn.classList.toggle("selected", selected.has(t));
                renderSelected();
            });
        });
    }

    function renderSelected() {
        const el = document.getElementById("odoSelected");
        if (!el) return;
        if (!selected.size) {
            el.innerHTML = `<span class="odo-muted">None — click a tooth</span>`;
            return;
        }
        el.innerHTML = [...selected].map((t) => `<span class="odo-sel-tag" title="${esc(toothName(t))}">${t}<button type="button" data-unsel="${t}" aria-label="Remove">×</button></span>`).join("");
        el.querySelectorAll("[data-unsel]").forEach((b) => b.addEventListener("click", () => {
            selected.delete(b.dataset.unsel);
            renderChart();
            renderSelected();
        }));
    }

    function clearSelection() {
        selected.clear();
        selectedSurfaces.clear();
        document.querySelectorAll("[data-surface]").forEach((b) => b.classList.remove("active"));
        renderChart();
        renderSelected();
    }

    function highlightFindings(tooth) {
        document.querySelectorAll("#odoFindings tr[data-tooth]").forEach((tr) => {
            tr.classList.toggle("odo-row-hl", tr.dataset.tooth === tooth);
        });
        document.querySelector(`#odoFindings tr[data-tooth="${tooth}"]`)?.scrollIntoView({ behavior: "smooth", block: "center" });
    }

    // ── Findings table ────────────────────────────────────────────────────

    function renderFindings() {
        const el = document.getElementById("odoFindings");
        if (!el) return;
        const list = showHistory ? history : entries;
        if (!list.length) {
            el.innerHTML = `<div class="empty-state"><div class="empty-state__icon"><i class="fa-solid fa-tooth"></i></div>
                <div class="empty-state__title">No findings recorded</div>
                <p class="empty-state__desc">${canEdit ? "Select teeth on the chart above to record caries, fillings, missing teeth and more." : "Nothing has been charted for this patient yet."}</p></div>`;
            return;
        }
        const sorted = [...list].sort((a, b) => a.toothNumber.localeCompare(b.toothNumber) || (b.recordedAt || "").localeCompare(a.recordedAt || ""));
        el.innerHTML = `
        <div class="data-table-wrapper"><table class="data-table">
            <thead><tr><th>Tooth</th><th>Finding</th><th>Surfaces</th><th>Notes</th><th>Recorded</th>${canEdit && !showHistory ? `<th style="text-align:right;">Action</th>` : showHistory ? "<th>Status</th>" : ""}</tr></thead>
            <tbody>
            ${sorted.map((e) => {
                const c = CONDITIONS[e.condition] || { label: e.condition, color: "#999" };
                return `<tr data-tooth="${esc(e.toothNumber)}" style="${e.resolvedAt ? "opacity:.55;" : ""}">
                    <td><strong>${esc(e.toothNumber)}</strong><div class="odo-muted" style="font-size:.72rem;">${esc(toothName(e.toothNumber))}</div></td>
                    <td><span class="odo-dot" style="background:${c.color}"></span>${esc(c.label)}</td>
                    <td>${esc(e.surfaces || "—")}</td>
                    <td style="max-width:260px;">${esc(e.notes || "—")}</td>
                    <td><div style="font-size:.82rem;">${e.recordedAt ? Utils.formatDate(e.recordedAt) : "—"}</div><div class="odo-muted" style="font-size:.72rem;">${esc(e.recordedByName || "")}</div></td>
                    ${canEdit && !showHistory ? `<td style="text-align:right;white-space:nowrap;">
                        ${c.suggest ? `<button class="btn btn-secondary btn-sm" data-plan-entry="${e.id}" title="Add to a treatment plan">Plan</button>` : ""}
                        <button class="btn btn-secondary btn-sm" data-resolve="${e.id}" title="Mark as resolved / remove">Resolve</button></td>` : ""}
                    ${showHistory ? `<td>${e.resolvedAt ? `<span class="badge badge-neutral">Resolved ${Utils.formatDate(e.resolvedAt)}</span>` : `<span class="badge badge-success">Active</span>`}</td>` : ""}
                </tr>`;
            }).join("")}
            </tbody></table></div>`;

        el.querySelectorAll("[data-resolve]").forEach((b) => b.addEventListener("click", () => resolve(b.dataset.resolve)));
        el.querySelectorAll("[data-plan-entry]").forEach((b) => b.addEventListener("click", () => {
            const e = entries.find((x) => x.id === b.dataset.planEntry);
            if (!e) return;
            openPlanWith([{ toothNumber: e.toothNumber, procedureName: CONDITIONS[e.condition]?.suggest || "", notes: e.notes || "" }]);
        }));
    }

    // ── Actions ───────────────────────────────────────────────────────────

    async function saveFinding() {
        if (!selected.size) {
            Toast.show("Select at least one tooth on the chart first.", "warning");
            return;
        }
        const btn = document.getElementById("odoSave");
        const surfaces = CONDITIONS[selectedCondition]?.surface ? [...selectedSurfaces].join("") : null;
        const notes = document.getElementById("odoNotes")?.value?.trim() || null;
        const payload = [...selected].map((t) => ({ toothNumber: t, condition: selectedCondition, surfaces, notes }));
        try {
            if (btn) { btn.disabled = true; btn.innerHTML = `<i class="fa-solid fa-spinner fa-spin"></i> Saving`; }
            await API.post(`/patients/${patientId}/dental-chart`, payload);
            Toast.show(`${CONDITIONS[selectedCondition].label} recorded on ${payload.length} tooth${payload.length > 1 ? "/teeth" : ""}.`, "success");
            const notesEl = document.getElementById("odoNotes");
            if (notesEl) notesEl.value = "";
            selected.clear();
            selectedSurfaces.clear();
            document.querySelectorAll("[data-surface]").forEach((b) => b.classList.remove("active"));
            entries = (await API.get(`/patients/${patientId}/dental-chart`)) || [];
            if (showHistory) history = (await API.get(`/patients/${patientId}/dental-chart?includeHistory=true`)) || [];
            renderChart();
            renderSelected();
            renderFindings();
        } catch (e) {
            /* toast already shown by API */
        } finally {
            if (btn) { btn.disabled = false; btn.innerHTML = `<i class="fa-solid fa-check"></i> Record`; }
        }
    }

    async function resolve(entryId) {
        const e = entries.find((x) => x.id === entryId);
        const label = e ? `${CONDITIONS[e.condition]?.label || e.condition} on tooth ${e.toothNumber}` : "this finding";
        if (!confirm(`Mark ${label} as resolved? It will be kept in the history.`)) return;
        try {
            await API.delete(`/patients/${patientId}/dental-chart/${entryId}`);
            Toast.show("Finding resolved.", "success");
            entries = entries.filter((x) => x.id !== entryId);
            if (showHistory) history = (await API.get(`/patients/${patientId}/dental-chart?includeHistory=true`)) || [];
            renderChart();
            renderFindings();
        } catch (_) { /* handled */ }
    }

    function planSelected() {
        if (!selected.size) {
            Toast.show("Select the teeth you want to plan treatment for.", "warning");
            return;
        }
        const suggest = CONDITIONS[selectedCondition]?.suggest || "";
        openPlanWith([...selected].map((t) => {
            const existing = entriesFor(t).find((e) => CONDITIONS[e.condition]?.suggest);
            return { toothNumber: t, procedureName: existing ? CONDITIONS[existing.condition].suggest : suggest };
        }));
    }

    function openPlanWith(items) {
        if (!window.TreatmentPlans) {
            Toast.show("Treatment plans are not available.", "error");
            return;
        }
        if (window.PatientDetail?.switchTab) PatientDetail.switchTab("tab-treatment-plans");
        TreatmentPlans.openEditor(null, { items });
    }

    return { init, load, CONDITIONS };
})();

window.DentalChart = DentalChart;
