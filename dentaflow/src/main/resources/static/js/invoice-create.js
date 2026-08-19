/**
 * DentaFlow — Invoice Creation Logic
 */
const invoiceCreate = {
    patients: [],
    procedures: [],
    lineItems: [],
    selectedPatientId: null,
    appointmentId: null,
    discountType: 'FLAT', // 'FLAT' = cedis, 'PERCENT' = percentage

    async init() {
        try {
            this.parseUrlParams();
            await this.loadPatients();
            await this.loadProcedures();
            this.setupEventListeners();
            this.recalculate();
        } catch (err) {
            console.error("Error initializing invoice builder:", err);
            Toast.show("Failed to initialize invoice builder", "error");
        }
    },

    parseUrlParams() {
        const params = new URLSearchParams(window.location.search);
        this.selectedPatientId = params.get("patientId");
        this.appointmentId = params.get("appointmentId");
    },

    async loadPatients() {
        try {
            const result = await API.get("/patients?size=1000");
            this.patients = result.content || result || [];
            
            const select = document.getElementById("patientSelect");
            if (!select) return;

            select.innerHTML = '<option value="">-- Select Patient --</option>' + 
                this.patients.map(p => `<option value="${p.id}">${Utils.escapeHtml(p.firstName)} ${Utils.escapeHtml(p.lastName)}</option>`).join('');

            if (this.selectedPatientId) {
                select.value = this.selectedPatientId;
                this.handlePatientChange(this.selectedPatientId);
            }
        } catch (err) {
            console.error("Error loading patients:", err);
        }
    },

    async loadProcedures() {
        try {
            const result = await API.get("/settings/procedures?activeOnly=true");
            this.procedures = result || [];
            
            const select = document.getElementById("catalogProcedureSelect");
            if (!select) return;

            select.innerHTML = '<option value="">-- Search Catalog --</option>' + 
                this.procedures.map(p => `<option value="${p.id}" data-price="${p.defaultPrice}" data-name="${p.name}">${Utils.escapeHtml(p.name)} (₵${(p.defaultPrice || 0).toFixed(2)})</option>`).join('');
        } catch (err) {
            console.error("Error loading procedures:", err);
        }
    },

    handlePatientChange(patientId) {
        const patient = this.patients.find(p => p.id === patientId);
        const emailEl = document.getElementById("patientEmail");
        const phoneEl = document.getElementById("patientPhone");

        if (patient) {
            if (emailEl) emailEl.textContent = patient.email || "No Email";
            if (phoneEl) phoneEl.textContent = patient.phoneNumber || "No Phone";
        } else {
            if (emailEl) emailEl.textContent = "email@example.com";
            if (phoneEl) phoneEl.textContent = "+1 (555) 000-0000";
        }
    },

    addCatalogProcedure() {
        const select = document.getElementById("catalogProcedureSelect");
        if (!select) return;

        const selectedOption = select.options[select.selectedIndex];
        if (!selectedOption || !selectedOption.value) {
            Toast.show("Please select a procedure from the catalog", "warning");
            return;
        }

        const name = selectedOption.dataset.name;
        const price = parseFloat(selectedOption.dataset.price || 0);

        this.lineItems.push({
            description: name,
            quantity: 1,
            unitPrice: price
        });

        select.value = "";
        this.renderLineItems();
        this.recalculate();
    },

    addCustomItem() {
        this.lineItems.push({
            description: "Custom Line Item",
            quantity: 1,
            unitPrice: 0.00
        });
        this.renderLineItems();
        this.recalculate();
    },

    deleteItem(index) {
        this.lineItems.splice(index, 1);
        this.renderLineItems();
        this.recalculate();
    },

    updateItemDesc(index, val) {
        if (this.lineItems[index]) {
            this.lineItems[index].description = val;
        }
    },

    updateItemQty(index, val) {
        const qty = parseInt(val) || 1;
        if (this.lineItems[index]) {
            this.lineItems[index].quantity = qty;
            this.renderLineItems();
            this.recalculate();
        }
    },

    updateItemRate(index, val) {
        const price = parseFloat(val) || 0;
        if (this.lineItems[index]) {
            this.lineItems[index].unitPrice = price;
            this.renderLineItems();
            this.recalculate();
        }
    },

    renderLineItems() {
        const tbody = document.querySelector("#lineItemsTable tbody");
        if (!tbody) return;

        if (this.lineItems.length === 0) {
            tbody.innerHTML = '<tr><td colspan="5" style="text-align:center;padding:20px;color:var(--text-tertiary);">No items added. Select a procedure or add a custom item.</td></tr>';
            return;
        }

        tbody.innerHTML = this.lineItems.map((item, index) => {
            const amount = item.quantity * item.unitPrice;
            return `
                <tr>
                    <td>
                        <button class="del-btn" onclick="invoiceCreate.deleteItem(${index})">
                            <i class="fas fa-trash"></i>
                        </button>
                    </td>
                    <td>
                        <input type="text" class="form-control" value="${Utils.escapeHtml(item.description)}" onchange="invoiceCreate.updateItemDesc(${index}, this.value)" style="border:none;background:transparent;padding:4px;width:100%;font-size:0.9rem;" />
                    </td>
                    <td class="num-col">
                        <input type="number" class="form-control" value="${item.quantity}" min="1" onchange="invoiceCreate.updateItemQty(${index}, this.value)" style="width:70px;text-align:center;padding:4px;" />
                    </td>
                    <td class="num-col">
                        <input type="number" class="form-control" value="${item.unitPrice.toFixed(2)}" step="0.01" onchange="invoiceCreate.updateItemRate(${index}, this.value)" style="width:100px;text-align:right;padding:4px;" />
                    </td>
                    <td class="num-col" style="font-weight:600;text-align:right;padding:12px 16px;">
                        ₵${amount.toFixed(2)}
                    </td>
                </tr>
            `;
        }).join('');
    },

    setDiscountType(type) {
        this.discountType = type;
        const cedisBtn = document.getElementById('discountTypeCedis');
        const percentBtn = document.getElementById('discountTypePercent');
        if (type === 'FLAT') {
            if (cedisBtn) { cedisBtn.style.background = 'var(--primary)'; cedisBtn.style.color = 'white'; }
            if (percentBtn) { percentBtn.style.background = 'white'; percentBtn.style.color = 'var(--text-secondary)'; }
        } else {
            if (percentBtn) { percentBtn.style.background = 'var(--primary)'; percentBtn.style.color = 'white'; }
            if (cedisBtn) { cedisBtn.style.background = 'white'; cedisBtn.style.color = 'var(--text-secondary)'; }
        }
        this.recalculate();
    },

    recalculate() {
        let subtotal = 0;
        this.lineItems.forEach(item => {
            subtotal += item.quantity * item.unitPrice;
        });

        const discountInput = document.getElementById("discountInput");
        const discountValue = parseFloat(discountInput ? discountInput.value : 0) || 0;
        let discountAmount = 0;
        if (this.discountType === 'PERCENT') {
            discountAmount = subtotal * (discountValue / 100);
        } else {
            discountAmount = discountValue;
        }
        // Clamp discount to subtotal
        discountAmount = Math.min(discountAmount, subtotal);
        const grandTotal = subtotal - discountAmount;

        const subtotalEl = document.getElementById("calcSubtotal");
        const discountEl = document.getElementById("calcDiscount");
        const grandTotalEl = document.getElementById("calcGrandTotal");

        if (subtotalEl) subtotalEl.textContent = `₵${subtotal.toFixed(2)}`;
        if (discountEl) discountEl.textContent = `₵${discountAmount.toFixed(2)}`;
        if (grandTotalEl) grandTotalEl.textContent = `₵${grandTotal.toFixed(2)}`;
    },

    setupEventListeners() {
        const select = document.getElementById("patientSelect");
        if (select) {
            select.addEventListener("change", (e) => {
                this.handlePatientChange(e.target.value);
            });
        }

        const backBtn = document.getElementById("backBtn");
        if (backBtn) {
            backBtn.addEventListener("click", () => {
                window.location.href = "/billing.html";
            });
        }

        const addCustomBtn = document.getElementById("addInvItem");
        if (addCustomBtn) {
            addCustomBtn.style.display = "block"; // Make sure it's visible!
            addCustomBtn.addEventListener("click", () => {
                this.addCustomItem();
            });
        }

        const saveBtn = document.getElementById("saveInvoiceBtn");
        if (saveBtn) {
            saveBtn.addEventListener("click", () => {
                this.saveInvoice();
            });
        }

        // Set default issue and due dates
        const issueDateInput = document.getElementById("issueDate");
        const dueDateInput = document.getElementById("dueDate");
        if (issueDateInput && !issueDateInput.value) {
            issueDateInput.value = new Date().toISOString().split('T')[0];
        }
        if (dueDateInput && !dueDateInput.value) {
            const nextWeek = new Date();
            nextWeek.setDate(nextWeek.getDate() + 7);
            dueDateInput.value = nextWeek.toISOString().split('T')[0];
        }
    },

    async saveInvoice() {
        const patientSelect = document.getElementById("patientSelect");
        const patientId = patientSelect ? patientSelect.value : "";
        if (!patientId) {
            Toast.show("Please select a patient", "error");
            return;
        }

        if (this.lineItems.length === 0) {
            Toast.show("Please add at least one item to the invoice", "error");
            return;
        }

        const issueDate = document.getElementById("issueDate").value;
        const dueDate = document.getElementById("dueDate").value;
        
        let subtotal = 0;
        this.lineItems.forEach(item => {
            subtotal += item.quantity * item.unitPrice;
        });
        const discountValue = parseFloat(document.getElementById("discountInput")?.value || 0) || 0;
        let discountAmount = 0;
        if (this.discountType === 'PERCENT') {
            discountAmount = subtotal * (discountValue / 100);
        } else {
            discountAmount = discountValue;
        }
        discountAmount = Math.min(discountAmount, subtotal);

        const payload = {
            patientId,
            appointmentId: this.appointmentId || null,
            issueDate,
            dueDate,
            discountAmount,
            status: "SENT", // Auto-approved — ready for payment
            items: this.lineItems.map(item => ({
                description: item.description,
                quantity: item.quantity,
                unitPrice: item.unitPrice
            }))
        };

        try {
            const saveBtn = document.getElementById("saveInvoiceBtn");
            if (saveBtn) {
                saveBtn.disabled = true;
                saveBtn.textContent = "Saving...";
            }

            await API.post("/billing/invoices", payload);
            Toast.show("Invoice generated and sent successfully!", "success");
            window.location.href = "/billing.html";
        } catch (err) {
            console.error("Error saving invoice:", err);
            const saveBtn = document.getElementById("saveInvoiceBtn");
            if (saveBtn) {
                saveBtn.disabled = false;
                saveBtn.textContent = "Generate & Send Invoice";
            }
        }
    }
};

document.addEventListener("DOMContentLoaded", () => {
    invoiceCreate.init();
});

// Map both uppercase and lowercase global names for safe references
window.invoiceCreate = invoiceCreate;
window.InvoiceCreate = invoiceCreate;
