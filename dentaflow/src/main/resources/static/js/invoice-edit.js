/**
 * DentaFlow — Invoice Editing Logic
 * Procedures listed in the invoice cannot be removed from the edit modal.
 * Only quantity, rate, discount, due date, and billing notes are editable.
 */
const invoiceEdit = {
    invoiceId: null,
    invoice: null,
    procedures: [],
    lineItems: [],
    originalItemCount: 0, // Track how many items came from the original invoice
    discountType: 'FLAT', // 'FLAT' = cedis, 'PERCENT' = percentage

    async init() {
        try {
            this.parseUrlParams();
            if (!this.invoiceId) {
                this.showError("No invoice ID provided in the URL.");
                return;
            }

            await this.loadInvoice();
            await this.loadProcedures();
            this.setupEventListeners();
            this.render();
            
            // Hide spinner and show container
            document.getElementById("loadingSpinner").style.display = "none";
            document.getElementById("invoiceContainer").style.display = "block";
        } catch (err) {
            console.error("Error initializing invoice editor:", err);
            this.showError("Failed to load invoice. It might have been deleted.");
        }
    },

    parseUrlParams() {
        const params = new URLSearchParams(window.location.search);
        this.invoiceId = params.get("id");
    },

    showError(msg) {
        document.getElementById("loadingSpinner").style.display = "none";
        document.getElementById("invoiceContainer").style.display = "block";
        const errEl = document.getElementById("errorMessage");
        if (errEl) {
            errEl.textContent = msg;
            errEl.style.display = "block";
        }
    },

    async loadInvoice() {
        this.invoice = await API.get(`/billing/invoices/${this.invoiceId}`);
        if (!this.invoice) {
            throw new Error("Invoice not found");
        }
        
        // Initialize lineItems array from invoice
        this.lineItems = (this.invoice.items || []).map(item => ({
            description: item.description,
            quantity: item.quantity || 1,
            unitPrice: item.unitPrice || 0,
            isOriginal: true // Mark existing items as non-removable
        }));
        this.originalItemCount = this.lineItems.length;
    },

    async loadProcedures() {
        try {
            const result = await API.get("/settings/procedures?activeOnly=true");
            this.procedures = result || [];
        } catch (err) {
            console.error("Error loading procedures:", err);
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
            unitPrice: price,
            isOriginal: false // New items can potentially be removed
        });

        select.value = "";
        this.renderLineItems();
        this.recalculate();
    },

    addCustomItem() {
        this.lineItems.push({
            description: "Custom Line Item",
            quantity: 1,
            unitPrice: 0.00,
            isOriginal: false
        });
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

    deleteItem(index) {
        this.lineItems.splice(index, 1);
        this.renderLineItems();
        this.recalculate();
    },

    setDiscountType(type) {
        this.discountType = type;
        this.recalculate();
    },

    render() {
        const detailsEl = document.getElementById("invoiceDetails");
        const summaryEl = document.getElementById("invoiceSummary");
        if (!detailsEl || !summaryEl) return;

        // Set Breadcrumb
        const breadcrumb = document.getElementById("breadcrumbInvoice");
        if (breadcrumb) breadcrumb.textContent = `Invoice #${this.invoice.invoiceNumber || "—"}`;

        // Render print preview button
        const printBtn = document.getElementById("printBtn");
        if (printBtn) printBtn.style.display = "inline-block";

        // Save button: always visible — allows editing notes and due dates
        const saveBtn = document.getElementById("saveBtn");
        if (saveBtn) saveBtn.style.display = "inline-block";

        const isReadOnly = this.invoice.status !== "DRAFT" && this.invoice.status !== "PENDING" && this.invoice.status !== "SENT" && this.invoice.status !== "PARTIAL";

        // Status badge color
        const statusColorMap = {
            DRAFT: '#94a3b8', PENDING: '#ef4444', SENT: '#ef4444',
            PARTIAL: '#f59e0b', PAID: '#22c55e', CANCELLED: '#94a3b8'
        };
        const statusLabelMap = {
            DRAFT: 'Draft', PENDING: 'Unpaid', SENT: 'Unpaid',
            PARTIAL: 'Part Paid', PAID: 'Paid', CANCELLED: 'Cancelled'
        };
        const statusColor = statusColorMap[this.invoice.status] || '#94a3b8';
        const statusLabel = statusLabelMap[this.invoice.status] || this.invoice.status;

        const displayDate = this.invoice.createdAt
            ? new Date(this.invoice.createdAt).toLocaleDateString("en-GH", { year: 'numeric', month: 'long', day: 'numeric' })
            : this.invoice.issueDate
                ? new Date(this.invoice.issueDate).toLocaleDateString("en-GH", { year: 'numeric', month: 'long', day: 'numeric' })
                : "—";

        const dueDateVal = this.invoice.dueDate ? this.invoice.dueDate : "";

        detailsEl.innerHTML = `
            <!-- Status & Invoice Number Bar -->
            <div style="display: flex; justify-content: space-between; align-items: center; margin-top: var(--space-lg); padding: 16px 0; border-top: 2px solid rgba(108,99,255,0.08);">
                <div>
                    <div style="font-size: 0.7rem; font-weight: 700; text-transform: uppercase; color: var(--text-tertiary); letter-spacing: 0.8px;">Invoice Number</div>
                    <div style="font-size: 1.2rem; font-weight: 800; color: var(--text-primary); margin-top: 2px;">${this.invoice.invoiceNumber || '—'}</div>
                </div>
                <span style="display: inline-flex; align-items: center; gap: 6px; padding: 6px 14px; border-radius: 20px; font-size: 0.78rem; font-weight: 700; text-transform: uppercase; letter-spacing: 0.5px; background: ${statusColor}18; color: ${statusColor}; border: 1px solid ${statusColor}30;">
                    <span style="width: 7px; height: 7px; border-radius: 50%; background: ${statusColor};"></span>
                    ${statusLabel}
                </span>
            </div>

            <!-- Patient & Date Info -->
            <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 20px; margin: var(--space-lg) 0;">
                <div style="background: rgba(108,99,255,0.04); border-radius: 12px; padding: 16px;">
                    <div style="font-size: 0.7rem; font-weight: 700; text-transform: uppercase; color: var(--text-tertiary); letter-spacing: 0.8px; margin-bottom: 6px;">Bill To</div>
                    <div style="font-size: 1.05rem; font-weight: 700; color: var(--text-primary);">${Utils.escapeHtml(this.invoice.patientName)}</div>
                    ${this.invoice.dentistName ? `<div style="font-size: 0.82rem; color: var(--text-secondary); margin-top: 4px;"><i class="fas fa-user-md" style="margin-right: 4px; opacity: 0.6;"></i>${Utils.escapeHtml(this.invoice.dentistName)}</div>` : ''}
                    <div style="font-size: 0.78rem; color: var(--text-tertiary); margin-top: 6px;"><i class="fas fa-calendar" style="margin-right: 4px; opacity: 0.5;"></i>Issued: ${displayDate}</div>
                </div>
                <div style="background: rgba(108,99,255,0.04); border-radius: 12px; padding: 16px;">
                    <div style="font-size: 0.7rem; font-weight: 700; text-transform: uppercase; color: var(--text-tertiary); letter-spacing: 0.8px; margin-bottom: 6px;">Due Date</div>
                    <input type="date" class="form-control" id="dueDate" value="${dueDateVal}" ${isReadOnly ? 'disabled' : ''} style="padding: 8px 12px; width: 100%; border-radius: 8px; border: 1px solid rgba(0,0,0,0.1); font-weight: 600; font-size: 0.95rem;" />
                </div>
            </div>

            <!-- Line Items Table -->
            <div style="margin-top: var(--space-lg);">
                <div style="font-size: 0.72rem; font-weight: 700; text-transform: uppercase; color: var(--text-tertiary); letter-spacing: 0.8px; margin-bottom: 12px;">Procedures & Items</div>
                <div style="border-radius: 12px; overflow: hidden; border: 1px solid rgba(0,0,0,0.06);">
                    <table class="inv-table" id="lineItemsTable" style="margin-top: 0;">
                        <thead>
                            <tr style="background: linear-gradient(135deg, rgba(108,99,255,0.06), rgba(108,99,255,0.02));">
                                <th style="padding: 14px 16px; font-size: 0.72rem; font-weight: 700; text-transform: uppercase; letter-spacing: 0.8px;">Item / Procedure</th>
                                <th class="num-col" style="width: 90px; text-align:center; padding: 14px 16px; font-size: 0.72rem; font-weight: 700; text-transform: uppercase; letter-spacing: 0.8px;">Qty</th>
                                <th class="num-col" style="width: 120px; text-align:right; padding: 14px 16px; font-size: 0.72rem; font-weight: 700; text-transform: uppercase; letter-spacing: 0.8px;">Rate (₵)</th>
                                <th class="num-col" style="width: 130px; text-align:right; padding: 14px 16px; font-size: 0.72rem; font-weight: 700; text-transform: uppercase; letter-spacing: 0.8px;">Amount (₵)</th>
                            </tr>
                        </thead>
                        <tbody>
                            <!-- Populated by renderLineItems -->
                        </tbody>
                    </table>
                </div>

                ${!isReadOnly ? `
                <div style="margin-top:var(--space-md); padding:16px; background: rgba(108,99,255,0.03); border-radius: 12px; border:1px solid rgba(108,99,255,0.08);">
                    <label class="form-label" style="font-size:0.72rem; font-weight:700; color:var(--text-tertiary); text-transform:uppercase; letter-spacing: 0.8px;">Quick Add Procedure</label>
                    <div style="display:flex; gap:8px; margin-top: 8px;">
                        <select id="catalogProcedureSelect" class="form-control" style="flex:1; padding: 10px; border-radius: 8px;">
                            <option value="">-- Search Catalog --</option>
                            ${this.procedures.map(p => `<option value="${p.id}" data-price="${p.defaultPrice}" data-name="${p.name}">${Utils.escapeHtml(p.name)} (₵${(p.defaultPrice || 0).toFixed(2)})</option>`).join('')}
                        </select>
                        <button class="btn btn-primary" onclick="invoiceEdit.addCatalogProcedure()" style="padding: 0 20px; border-radius: 8px;"><i class="fas fa-plus" style="margin-right:4px;"></i> Add</button>
                    </div>
                </div>
                ` : ''}
            </div>

            <!-- Billing Notes -->
            <div style="margin-top: var(--space-xl);">
                <div style="font-size: 0.72rem; font-weight: 700; text-transform: uppercase; color: var(--text-tertiary); letter-spacing: 0.8px; margin-bottom: 8px;">Billing Notes</div>
                <textarea class="form-control" id="billingNotes" rows="3" ${isReadOnly ? 'disabled' : ''} style="width: 100%; padding: 14px; border-radius: 10px; border: 1px solid rgba(0,0,0,0.08); font-size: 0.9rem; resize: vertical;" placeholder="Add notes for the patient or internal reference...">${Utils.escapeHtml(this.invoice.billingNotes || '')}</textarea>
            </div>
        `;

        const isReadOnly = this.invoice.status !== "DRAFT" && this.invoice.status !== "PENDING" && this.invoice.status !== "SENT" && this.invoice.status !== "PARTIAL";

        summaryEl.innerHTML = `
            <div style="background: rgba(108,99,255,0.03); border-radius: 12px; padding: 20px; border: 1px solid rgba(108,99,255,0.08);">
                <div style="display: flex; justify-content: space-between; padding: 8px 0; font-size: 0.9rem; color: var(--text-secondary);">
                    <span>Subtotal</span>
                    <span id="editCalcSubtotal" style="font-weight: 600; color: var(--text-primary);">₵0.00</span>
                </div>
                <div style="display: flex; justify-content: space-between; align-items: center; padding: 10px 0; font-size: 0.9rem; color: var(--text-secondary); border-top: 1px solid rgba(0,0,0,0.04);">
                    <span>Discount</span>
                    ${!isReadOnly ? `
                        <div style="display: flex; align-items: center; gap: 6px;">
                            <div style="display:inline-flex; border:1px solid #e2e8f0; border-radius:6px; overflow:hidden; font-size:0.72rem;">
                                <button type="button" id="editDiscountTypeCedis" onclick="invoiceEdit.setDiscountType('FLAT')" style="padding:3px 8px; border:none; cursor:pointer; font-weight:600; transition:all 0.2s;">₵</button>
                                <button type="button" id="editDiscountTypePercent" onclick="invoiceEdit.setDiscountType('PERCENT')" style="padding:3px 8px; border:none; cursor:pointer; font-weight:600; transition:all 0.2s;">%</button>
                            </div>
                            <input type="number" id="discountPercentInput" style="width: 75px; padding: 6px 8px; border: 1px solid rgba(0,0,0,0.1); border-radius: 6px; text-align:right; font-size: 0.85rem;" min="0" step="0.01" value="${this.invoice.discountAmount || 0}" oninput="invoiceEdit.recalculate()" />
                        </div>
                    ` : `
                        <span id="editReadOnlyDiscount">0.00% (₵0.00)</span>
                    `}
                </div>
                <div id="editDiscountRowContainer" style="display: none; justify-content: space-between; padding: 6px 0; font-size: 0.85rem; color: var(--success);">
                    <span>Discount Amount</span>
                    <span id="editCalcDiscountAmount" style="font-weight: 600;">-₵0.00</span>
                </div>
                <div style="display: flex; justify-content: space-between; padding: 14px 0; margin-top: 8px; border-top: 2px solid rgba(108,99,255,0.15); font-size: 1.1rem;">
                    <span style="font-weight: 700; color: var(--text-primary);">Grand Total</span>
                    <span id="editCalcGrandTotal" style="font-weight: 800; color: var(--primary);">₵0.00</span>
                </div>
                <div id="editPaidRowContainer" style="display: none; justify-content: space-between; padding: 6px 0; font-size: 0.88rem; color: var(--text-secondary);">
                    <span>Amount Paid</span>
                    <span id="editCalcAmountPaid" style="font-weight: 600; color: var(--success);">₵0.00</span>
                </div>
                <div id="editBalanceDueContainer" style="display: flex; justify-content: space-between; padding: 10px 14px; margin-top: 8px; border-radius: 8px; font-size: 1rem; background: rgba(34,197,94,0.08); color: var(--success);">
                    <span style="font-weight: 700;">Balance Due</span>
                    <span id="editCalcBalanceDue" style="font-weight: 800;">₵0.00</span>
                </div>
            </div>
        `;

        this.renderLineItems();
        this.recalculate();
    },

    renderLineItems() {
        const tbody = document.querySelector("#lineItemsTable tbody");
        if (!tbody) return;

        const isReadOnly = this.invoice.status !== "DRAFT" && this.invoice.status !== "PENDING" && this.invoice.status !== "SENT" && this.invoice.status !== "PARTIAL";

        if (this.lineItems.length === 0) {
            tbody.innerHTML = `<tr><td colspan="4" style="text-align:center;padding:30px;color:var(--text-tertiary);font-size:0.9rem;"><i class="fas fa-box-open" style="margin-right:8px;opacity:0.5;"></i>No items on this invoice.</td></tr>`;
            return;
        }

        tbody.innerHTML = this.lineItems.map((item, index) => {
            const amount = item.quantity * item.unitPrice;
            const bgStyle = index % 2 === 0 ? '' : 'background: rgba(108,99,255,0.015);';

            if (isReadOnly) {
                return `
                    <tr style="${bgStyle}">
                        <td style="padding: 14px 16px; font-weight: 600;">${Utils.escapeHtml(item.description)}</td>
                        <td style="text-align:center; padding: 14px 16px;">${item.quantity}</td>
                        <td style="text-align:right; padding: 14px 16px;">₵${item.unitPrice.toFixed(2)}</td>
                        <td style="text-align:right; font-weight:700; padding: 14px 16px; color: var(--text-primary);">₵${amount.toFixed(2)}</td>
                    </tr>
                `;
            }

            // Editable row — allow delete for DRAFT and PARTIAL invoices
            const canDelete = this.invoice.status === 'DRAFT' || this.invoice.status === 'PARTIAL';
            return `
                <tr style="${bgStyle}">
                    <td style="padding: 12px 16px;">
                        <div style="display:flex; align-items:center; gap:8px;">
                            ${canDelete ? `<button class="table-action-btn" title="Remove" style="color:var(--danger); opacity:0.6; padding:2px;" onclick="invoiceEdit.deleteItem(${index})"><i class="fas fa-trash" style="font-size:0.75rem;"></i></button>` : ''}
                            <div>
                                <div style="font-weight: 600; font-size: 0.9rem; color: var(--text-primary);">${Utils.escapeHtml(item.description)}</div>
                                ${item.isOriginal && !canDelete ? '<div style="font-size:0.7rem; color:var(--text-tertiary); margin-top:2px;"><i class="fas fa-lock" style="margin-right:3px;"></i>Original procedure</div>' : ''}
                            </div>
                        </div>
                    </td>
                    <td class="num-col" style="padding: 12px 8px;">
                        <input type="number" class="form-control" value="${item.quantity}" min="1" onchange="invoiceEdit.updateItemQty(${index}, this.value)" style="width:70px;text-align:center;padding:8px;margin: 0 auto; border-radius: 8px; border: 1px solid rgba(0,0,0,0.1);" />
                    </td>
                    <td class="num-col" style="padding: 12px 8px;">
                        <input type="number" class="form-control" value="${item.unitPrice.toFixed(2)}" step="0.01" onchange="invoiceEdit.updateItemRate(${index}, this.value)" style="width:100px;text-align:right;padding:8px; border-radius: 8px; border: 1px solid rgba(0,0,0,0.1);" />
                    </td>
                    <td class="num-col" style="font-weight:700;text-align:right;padding:12px 16px; color: var(--text-primary); font-size: 0.95rem;">
                        ₵${amount.toFixed(2)}
                    </td>
                </tr>
            `;
        }).join('');
    },

    recalculate() {
        let subtotal = 0;
        this.lineItems.forEach(item => {
            subtotal += item.quantity * item.unitPrice;
        });

        const isReadOnly = this.invoice.status !== "DRAFT" && this.invoice.status !== "PENDING" && this.invoice.status !== "SENT" && this.invoice.status !== "PARTIAL";
        
        let discountAmount = this.invoice.discountAmount || 0;
        let discountPercent = 0;

        if (!isReadOnly) {
            const input = document.getElementById("discountPercentInput");
            if (input) {
                const inputVal = parseFloat(input.value) || 0;
                if (this.discountType === 'PERCENT') {
                    discountPercent = inputVal;
                    discountAmount = subtotal * (discountPercent / 100);
                } else {
                    discountAmount = inputVal;
                    discountPercent = subtotal > 0 ? (discountAmount / subtotal) * 100 : 0;
                }
            } else {
                if (subtotal > 0) {
                    discountPercent = (discountAmount / subtotal) * 100;
                }
            }
        } else {
            if (subtotal > 0) {
                discountPercent = (discountAmount / subtotal) * 100;
            }
        }

        // Clamp discount
        discountAmount = Math.min(discountAmount, subtotal);
        const grandTotal = subtotal - discountAmount;
        const totalPaid = this.invoice.totalAmountPaid || 0;
        const balanceDue = grandTotal - totalPaid;

        // Update Subtotal
        const subtotalEl = document.getElementById("editCalcSubtotal");
        if (subtotalEl) subtotalEl.textContent = `₵${subtotal.toFixed(2)}`;

        // Update Toggle Buttons Styling
        const activeFlat = this.discountType === 'FLAT';
        const flatBtn = document.getElementById("editDiscountTypeCedis");
        const percentBtn = document.getElementById("editDiscountTypePercent");
        if (flatBtn) {
            flatBtn.style.background = activeFlat ? 'var(--primary)' : 'white';
            flatBtn.style.color = activeFlat ? 'white' : 'var(--text-secondary)';
        }
        if (percentBtn) {
            percentBtn.style.background = !activeFlat ? 'var(--primary)' : 'white';
            percentBtn.style.color = !activeFlat ? 'white' : 'var(--text-secondary)';
        }

        // Update Read-Only text if applicable
        const readOnlyDiscountEl = document.getElementById("editReadOnlyDiscount");
        if (readOnlyDiscountEl) {
            readOnlyDiscountEl.textContent = `${discountPercent.toFixed(2)}% (₵${discountAmount.toFixed(2)})`;
        }

        // Update Discount Amount Row
        const discountRow = document.getElementById("editDiscountRowContainer");
        const discountAmtEl = document.getElementById("editCalcDiscountAmount");
        if (discountRow && discountAmtEl) {
            if (discountAmount > 0) {
                discountRow.style.display = "flex";
                discountAmtEl.textContent = `-₵${discountAmount.toFixed(2)}`;
            } else {
                discountRow.style.display = "none";
            }
        }

        // Update Grand Total
        const grandTotalEl = document.getElementById("editCalcGrandTotal");
        if (grandTotalEl) grandTotalEl.textContent = `₵${grandTotal.toFixed(2)}`;

        // Update Amount Paid Row
        const paidRow = document.getElementById("editPaidRowContainer");
        const amountPaidEl = document.getElementById("editCalcAmountPaid");
        if (paidRow && amountPaidEl) {
            if (totalPaid > 0) {
                paidRow.style.display = "flex";
                amountPaidEl.textContent = `₵${totalPaid.toFixed(2)}`;
            } else {
                paidRow.style.display = "none";
            }
        }

        // Update Balance Due Box
        const balanceBox = document.getElementById("editBalanceDueContainer");
        const balanceDueEl = document.getElementById("editCalcBalanceDue");
        if (balanceBox && balanceDueEl) {
            balanceDueEl.textContent = `₵${Math.max(0, balanceDue).toFixed(2)}`;
            if (balanceDue > 0) {
                balanceBox.style.background = "rgba(239, 68, 68, 0.08)";
                balanceBox.style.color = "var(--danger)";
            } else {
                balanceBox.style.background = "rgba(34, 197, 94, 0.08)";
                balanceBox.style.color = "var(--success)";
            }
        }
    },

    setupEventListeners() {
        const backBtn = document.getElementById("backBtn");
        if (backBtn) {
            backBtn.addEventListener("click", () => {
                window.location.href = "/billing.html";
            });
        }

        const saveBtn = document.getElementById("saveBtn");
        if (saveBtn) {
            saveBtn.addEventListener("click", () => {
                this.saveInvoice();
            });
        }
    },

    printInvoice() {
        if (!this.invoice) return;
        // Delegate to billing.printInvoice if available, or build print preview here
        const invoice = this.invoice;

        const displayDate = invoice.createdAt
            ? new Date(invoice.createdAt).toLocaleDateString('en-GH', { year: 'numeric', month: 'long', day: 'numeric' })
            : invoice.issueDate
                ? new Date(invoice.issueDate).toLocaleDateString('en-GH', { year: 'numeric', month: 'long', day: 'numeric' })
                : '—';

        const dueDate = invoice.dueDate
            ? new Date(invoice.dueDate).toLocaleDateString('en-GH', { year: 'numeric', month: 'long', day: 'numeric' })
            : '—';

        const itemsHtml = (invoice.items || this.lineItems || []).map(item => {
            const lineTotal = (item.quantity || 1) * (item.unitPrice || 0);
            return `<tr>
                <td style="padding:10px 12px;border-bottom:1px solid #eee;font-size:13px;">${item.description || ''}</td>
                <td style="padding:10px 12px;border-bottom:1px solid #eee;font-size:13px;text-align:center;">${item.quantity || 1}</td>
                <td style="padding:10px 12px;border-bottom:1px solid #eee;font-size:13px;text-align:right;">₵${(item.unitPrice || 0).toFixed(2)}</td>
                <td style="padding:10px 12px;border-bottom:1px solid #eee;font-size:13px;text-align:right;font-weight:600;">₵${lineTotal.toFixed(2)}</td>
            </tr>`;
        }).join('');

        const printWindow = window.open('', '_blank', 'width=800,height=900');
        printWindow.document.write(`<!DOCTYPE html>
<html><head><title>Invoice ${invoice.invoiceNumber || ''}</title>
<style>
  * { margin:0; padding:0; box-sizing:border-box; }
  body { font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif; padding:40px; color:#1e293b; background:#fff; }
  .header { display:flex; justify-content:space-between; align-items:flex-start; border-bottom:3px solid #6c63ff; padding-bottom:20px; margin-bottom:30px; }
  .logo { font-size:22px; font-weight:800; color:#6c63ff; }
  .clinic-info { font-size:12px; color:#64748b; margin-top:6px; line-height:1.6; }
  .inv-title { font-size:28px; font-weight:800; color:#1e293b; text-align:right; }
  .inv-number { font-size:14px; color:#64748b; margin-top:4px; }
  .info-grid { display:grid; grid-template-columns:1fr 1fr; gap:24px; margin-bottom:30px; }
  .info-box label { font-size:11px; font-weight:700; text-transform:uppercase; color:#94a3b8; letter-spacing:0.8px; }
  .info-box .value { font-size:15px; font-weight:600; color:#1e293b; margin-top:4px; }
  table { width:100%; border-collapse:collapse; margin-bottom:24px; }
  thead tr { background:#f8fafc; }
  th { padding:12px; font-size:11px; font-weight:700; text-transform:uppercase; letter-spacing:0.8px; color:#64748b; text-align:left; border-bottom:2px solid #e2e8f0; }
  th:nth-child(2) { text-align:center; }
  th:nth-child(3), th:nth-child(4) { text-align:right; }
  .totals { display:flex; justify-content:flex-end; }
  .totals-box { width:280px; }
  .total-row { display:flex; justify-content:space-between; padding:8px 0; font-size:14px; color:#64748b; }
  .total-row.grand { border-top:2px solid #6c63ff; padding-top:12px; margin-top:8px; font-size:18px; font-weight:800; color:#6c63ff; }
  .total-row.due { background:#fef2f2; padding:10px 14px; border-radius:8px; margin-top:8px; color:#ef4444; font-weight:700; }
  .notes { margin-top:24px; padding:16px; background:#f8fafc; border-radius:8px; border-left:3px solid #6c63ff; }
  .notes label { font-size:11px; font-weight:700; text-transform:uppercase; color:#94a3b8; }
  .notes p { font-size:13px; color:#475569; margin-top:6px; line-height:1.5; }
  .footer { text-align:center; margin-top:40px; padding-top:20px; border-top:1px dashed #e2e8f0; font-size:12px; color:#94a3b8; }
  @media print { body { padding:20px; } }
</style>
</head><body>
  <div class="header">
    <div style="display:flex; align-items:center; gap:16px;">
      <div style="width: 60px; height: 60px; background: white; border-radius: 12px; overflow: hidden; padding: 4px; border: 1px solid rgba(0,0,0,0.05); display: flex; align-items: center; justify-content: center;">
          <img src="/components/michigan logo.png" alt="Logo" style="width: 100%; height: 100%; object-fit: contain;">
      </div>
      <div>
        <div class="logo">Michigan Dental Clinic</div>
        <div class="clinic-info">Pantang-Abokobi Borla Road<br>Paraku Junction<br>Ghana Post: GE-032-0888<br>Phone: 0242789512<br>Email: michigandentalclinic@gmail.com</div>
      </div>
    </div>
    <div>
      <div class="inv-title">INVOICE</div>
      <div class="inv-number">#${invoice.invoiceNumber || '—'}</div>
    </div>
  </div>
  <div class="info-grid">
    <div class="info-box">
      <label>Bill To</label>
      <div class="value">${invoice.patientName || 'Unknown'}</div>
      ${invoice.dentistName ? `<div style="font-size:12px;color:#64748b;margin-top:2px;">Dr. ${invoice.dentistName}</div>` : ''}
    </div>
    <div class="info-box" style="text-align:right;">
      <label>Issue Date</label>
      <div class="value">${displayDate}</div>
      <div style="margin-top:10px;"><label>Due Date</label></div>
      <div class="value">${dueDate}</div>
    </div>
  </div>
  <table>
    <thead><tr>
      <th>Description</th>
      <th style="text-align:center;width:70px;">Qty</th>
      <th style="text-align:right;width:100px;">Rate</th>
      <th style="text-align:right;width:100px;">Amount</th>
    </tr></thead>
    <tbody>${itemsHtml}</tbody>
  </table>
  <div class="totals">
    <div class="totals-box">
      <div class="total-row"><span>Subtotal</span><span style="font-weight:600;color:#1e293b;">₵${(invoice.subTotal || 0).toFixed(2)}</span></div>
      ${parseFloat(invoice.discountAmount) > 0 ? `<div class="total-row"><span>Discount</span><span style="color:#22c55e;font-weight:600;">-₵${(invoice.discountAmount || 0).toFixed(2)}</span></div>` : ''}
      <div class="total-row grand"><span>Grand Total</span><span>₵${(invoice.grandTotal || 0).toFixed(2)}</span></div>
      ${(invoice.totalAmountPaid || 0) > 0 ? `<div class="total-row"><span>Amount Paid</span><span style="color:#22c55e;font-weight:600;">₵${(invoice.totalAmountPaid || 0).toFixed(2)}</span></div>` : ''}
      <div class="total-row due"><span>Balance Due</span><span>₵${(invoice.balanceDue || 0).toFixed(2)}</span></div>
    </div>
  </div>
  ${invoice.billingNotes ? `<div class="notes"><label>Notes</label><p>${invoice.billingNotes}</p></div>` : ''}
  <div class="footer">Thank you for choosing Michigan Dental Clinic 🙏</div>
</body></html>`);
        printWindow.document.close();
        printWindow.focus();
        setTimeout(() => { printWindow.print(); }, 400);
    },

    async saveInvoice() {
        if (this.lineItems.length === 0) {
            Toast.show("Please add at least one item", "error");
            return;
        }

        const dueDate = document.getElementById("dueDate").value;
        const billingNotes = document.getElementById("billingNotes").value;
        
        let subtotal = 0;
        this.lineItems.forEach(item => {
            subtotal += item.quantity * item.unitPrice;
        });

        // Calculate flat discount amount based on current discount type
        const discountInputVal = parseFloat(document.getElementById("discountPercentInput")?.value || 0) || 0;
        let discountAmount = 0;
        if (this.discountType === 'PERCENT') {
            discountAmount = subtotal * (discountInputVal / 100);
        } else {
            discountAmount = discountInputVal;
        }
        discountAmount = Math.min(discountAmount, subtotal);

        const payload = {
            dueDate: dueDate || null,
            discountAmount: discountAmount,
            billingNotes: billingNotes || null,
            items: this.lineItems.map(item => ({
                description: item.description,
                quantity: item.quantity,
                unitPrice: item.unitPrice
            }))
        };

        try {
            const saveBtn = document.getElementById("saveBtn");
            if (saveBtn) {
                saveBtn.disabled = true;
                saveBtn.textContent = "Saving...";
            }

            await API.put(`/billing/invoices/${this.invoiceId}`, payload);
            Toast.show("Invoice updated successfully!", "success");
            window.location.href = "/billing.html";
        } catch (err) {
            console.error("Error saving invoice:", err);
            const saveBtn = document.getElementById("saveBtn");
            if (saveBtn) {
                saveBtn.disabled = false;
                saveBtn.textContent = "Save Changes";
            }
        }
    }
};

document.addEventListener("DOMContentLoaded", () => {
    invoiceEdit.init();
});

// Map both uppercase and lowercase global names for safe references
window.invoiceEdit = invoiceEdit;
window.InvoiceEdit = invoiceEdit;
