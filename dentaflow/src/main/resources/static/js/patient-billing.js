/**
 * DentaFlow — Patient Billing Workspace
 * Handles Invoice Generation and Payment taking
 * within the patient-detail.html's Billing Tab
 */
const PatientBilling = (() => {
            let patientId = null;
            let cachedInvoices = [];
            let invoiceProcedures = []; // Procedures added to the current draft invoice
            let catalogProcedures = []; // Available catalog procedures
            let inventoryItems = []; // For extra items dropdown
            let confirmedDeductions = []; // The list shown in verification modal
            let editingInvoiceId = null; // Track which invoice is being edited
            let editingInvoiceStatus = null;
            let discountType = 'FLAT';

            function init(pid) {
                patientId = pid;
                if (!patientId) return;
                loadInvoices();
                connectWebSocket();
            }

            // â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
            //  INVOICE LOGIC
            // â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•

            async function loadInvoices() {
                const tbody = document.getElementById("patientBillingBody");
                if (!tbody) return;
                try {
                    let response;
                    try {
                        response = await API.get('/billing/invoices/patient/' + patientId);
                    } catch (e) {
                        // Some backends may prefer query param (eg. /billing/invoices?patientId=...)
                        // Try fallback before failing hard.
                        response = await API.get('/billing/invoices?patientId=' + encodeURIComponent(patientId));
                    }

                    // Normalize response: API may return an array or a paged object
                    if (Array.isArray(response)) {
                        cachedInvoices = response;
                    } else if (response && Array.isArray(response.content)) {
                        cachedInvoices = response.content;
                    } else {
                        cachedInvoices = [];
                    }

                    renderInvoices();
                } catch (err) {
                    console.error('PatientBilling.loadInvoices failed for', patientId, err);
                    tbody.innerHTML = `<tr><td colspan="5"><div class="empty-state"><div class="empty-state__icon">⚠️</div><div class="empty-state__title">Unable to load invoices</div></div></td></tr>`;
                }
            }

            function renderInvoices() {
                const tbody = document.getElementById("patientBillingBody");
                if (!tbody) return;

                if (cachedInvoices.length === 0) {
                    tbody.innerHTML = `<tr><td colspan="6"><div class="empty-state"><div class="empty-state__icon">\ud83e\uddfe</div><div class="empty-state__title">No invoices found</div><p class="empty-state__desc">Generate a new invoice from procedures.</p></div></td></tr>`;
                    return;
                }

                const isDentist = window.authService && window.authService.isDentist() && !window.authService.isSuperAdmin() && !window.authService.isClinicAdmin();
                const fmt = (v) => typeof Currency !== "undefined" ? Currency.format(v) : "\u20b5" + parseFloat(v).toFixed(2);

                tbody.innerHTML = cachedInvoices.map(inv => {
                    let badge = '';
                    if (inv.status === 'PAID') badge = '<span class="badge badge-success">Paid</span>';
                    else if (inv.status === 'PARTIAL') badge = '<span class="badge badge-warning">Part Paid</span>';
                    else if (inv.status === 'SENT' || inv.status === 'PENDING') badge = '<span class="badge badge-danger">Unpaid</span>';
                    else if (inv.status === 'DRAFT') badge = '<span class="badge badge-secondary">Draft</span>';
                    else badge = `<span class="badge badge-neutral">${inv.status}</span>`;

                    const balanceDue = parseFloat(inv.balanceDue || 0);
                    const grandTotal = parseFloat(inv.grandTotal || 0);
                    const totalPaid = parseFloat(inv.totalAmountPaid || 0);
                    const progressPct = grandTotal > 0 ? Math.round((totalPaid / grandTotal) * 100) : 0;
                    const isDue = balanceDue > 0;

                    // Payment progress bar for partially paid invoices
                    let progressHtml = '';
                    if (progressPct > 0 && progressPct < 100) {
                        progressHtml = `
                    <div style="margin-top:4px;">
                        <div style="background:#e5e7eb;border-radius:4px;height:5px;width:80px;overflow:hidden;">
                            <div style="background:#f59e0b;height:100%;width:${progressPct}%;border-radius:4px;"></div>
                        </div>
                        <div style="font-size:0.65rem;color:var(--text-tertiary);margin-top:1px;">${fmt(totalPaid)} paid (${progressPct}%)</div>
                    </div>`;
                    }

                    // Actions depend on status
                    let actions = '';
                    // Allow editing for DRAFT, SENT, and PARTIAL invoices
                    if (inv.status === 'DRAFT' || inv.status === 'SENT' || inv.status === 'PARTIAL') {
                        actions += `<button class="btn btn-primary btn-sm" onclick="PatientBilling.editInvoice('${inv.id}')" style="margin-right:4px;"><i class="fas fa-edit"></i> Edit</button>`;
                    }
                    // Allow taking payment (including part payment) if balance is due
                    if (isDue && inv.status !== 'CANCELLED') {
                        actions += `<button class="btn btn-success btn-sm" onclick="PatientBilling.openPaymentModal('${inv.id}', ${balanceDue})" data-any-role="SUPER_ADMIN,CLINIC_ADMIN,RECEPTIONIST" style="margin-right:4px;"><i class="fas fa-money-bill-wave"></i> Pay</button>`;
                    }
                    actions += `<button class="btn btn-secondary btn-sm" onclick="PatientBilling.printInvoice('${inv.id}')"><i class="fas fa-print"></i></button>`;

                    return `
            <tr>
                <td style="font-weight:600;">#${inv.invoiceNumber || inv.id.substring(0,8).toUpperCase()}</td>
                <td>${Utils.formatDate(inv.issueDate)}</td>
                <td style="font-weight:600;">${fmt(inv.grandTotal)}</td>
                <td style="color:${isDue ? 'var(--danger)' : 'var(--success)'};font-weight:700;">
                    ${fmt(balanceDue)}${progressHtml}
                </td>
                <td>${badge}</td>
                <td style="text-align:right;">${actions}</td>
            </tr>
            `;
                }).join('');

                // Apply role permissions to dynamically inserted buttons
                if (window.authService) window.authService.applyPermissionFilters();
            }

            async function openNewInvoiceModal() {
                // Clear draft and editing state
                editingInvoiceId = null;
                editingInvoiceStatus = null;
                discountType = 'FLAT';
                setDiscountType('FLAT');
                invoiceProcedures = [];
                document.getElementById('invoiceNotes').value = '';
                const discountInput = document.getElementById('invoiceDiscount');
                if (discountInput) discountInput.value = '0.00';
                renderDraftInvoice();

                try {
                    // Load procedure catalog into dropdown
                    const res = await API.get('/settings/procedures?activeOnly=true');
                    catalogProcedures = Array.isArray(res) ? res : [];
                    const select = document.getElementById('invoiceProcedureSelect');
                    if (select) {
                        select.innerHTML = '<option value="">-- Choose Procedure --</option>' +
                            catalogProcedures.map(p => `<option value="${p.id}">${Utils.escapeHtml(p.name)} (₵${p.defaultPrice})</option>`).join('');
                    }
                    Modal.open('newInvoiceModal');
                } catch (err) {
                    Toast.show('Failed to load procedure catalog', 'error');
                }
            }

            async function editInvoice(invoiceId) {
                try {
                    const invoice = await API.get(`/billing/invoices/${invoiceId}`);
                    if (!invoice) {
                        Toast.show('Invoice not found', 'error');
                        return;
                    }

                    // Set editing state
                    editingInvoiceId = invoiceId;
                    editingInvoiceStatus = invoice.status;
                    discountType = 'FLAT';
                    setDiscountType('FLAT');

                    // Load invoice items
                    invoiceProcedures = (invoice.items || []).map(item => ({
                        id: item.id,
                        description: item.description,
                        quantity: item.quantity,
                        unitPrice: item.unitPrice
                    }));

                    // Populate notes and discount
                    document.getElementById('invoiceNotes').value = invoice.billingNotes || '';
                    const discountInput = document.getElementById('invoiceDiscount');
                    if (discountInput) {
                        discountInput.value = (invoice.discountAmount || 0).toFixed(2);
                    }

                    // Load procedure catalog
                    const res = await API.get('/settings/procedures?activeOnly=true');
                    catalogProcedures = Array.isArray(res) ? res : [];
                    const select = document.getElementById('invoiceProcedureSelect');
                    if (select) {
                        select.innerHTML = '<option value="">-- Choose Procedure --</option>' +
                            catalogProcedures.map(p => `<option value="${p.id}">${Utils.escapeHtml(p.name)} (₵${p.defaultPrice})</option>`).join('');
                    }

                    // Update modal title
                    const modalTitle = document.querySelector('#newInvoiceModal .modal__title');
                    if (modalTitle) modalTitle.textContent = 'Edit Invoice';

                    // Update save button text
                    const saveBtn = document.getElementById('saveInvoiceBtn');
                    if (saveBtn) saveBtn.textContent = 'Save Changes';

                    renderDraftInvoice();
                    Modal.open('newInvoiceModal');
                } catch (err) {
                    console.error('Failed to load invoice:', err);
                    Toast.show('Failed to load invoice details', 'error');
                }
            }

            function addProcedureToInvoice(procedureId) {
                if (!procedureId) return;
                const proc = catalogProcedures.find(p => p.id === procedureId);
                if (!proc) return;

                // Add to draft invoice
                invoiceProcedures.push({
                    id: proc.id,
                    description: proc.name,
                    quantity: 1,
                    unitPrice: proc.defaultPrice
                });

                // Reset dropdown
                document.getElementById('invoiceProcedureSelect').value = '';
                renderDraftInvoice();
            }

            function removeProcedure(index) {
                invoiceProcedures.splice(index, 1);
                renderDraftInvoice();
            }

            function updateQuantity(index, delta) {
                const item = invoiceProcedures[index];
                if (!item) return;

                const newQty = Math.max(1, item.quantity + delta);
                item.quantity = newQty;
                renderDraftInvoice();
            }

            function setDiscountType(type) {
                discountType = type;
                const cedisBtn = document.getElementById('pbDiscountTypeCedis');
                const percentBtn = document.getElementById('pbDiscountTypePercent');
                if (type === 'FLAT') {
                    if (cedisBtn) { cedisBtn.style.background = 'var(--primary)'; cedisBtn.style.color = 'white'; }
                    if (percentBtn) { percentBtn.style.background = 'white'; percentBtn.style.color = 'var(--text-secondary)'; }
                } else {
                    if (percentBtn) { percentBtn.style.background = 'var(--primary)'; percentBtn.style.color = 'white'; }
                    if (cedisBtn) { cedisBtn.style.background = 'white'; cedisBtn.style.color = 'var(--text-secondary)'; }
                }
                renderDraftInvoice();
            }

            function renderDraftInvoice() {
                const list = document.getElementById('invoiceItemsList');
                const subtotalEl = document.getElementById('invoiceSubtotalGHS');
                const discountShowEl = document.getElementById('invoiceDiscountGHS');
                const totalEl1 = document.getElementById('invoiceTotalGHS');
                const totalEl2 = document.getElementById('invoiceGrandTotalGHS');
                const discountInput = document.getElementById('invoiceDiscount');
                if (!list) return;

                if (invoiceProcedures.length === 0) {
                    list.innerHTML = '<tr><td colspan="4" style="text-align:center;color:var(--text-tertiary);font-size:0.85rem;padding:12px;">No procedures added yet.</td></tr>';
                    if (subtotalEl) subtotalEl.textContent = '₵0.00';
                    if (discountShowEl) discountShowEl.textContent = '-₵0.00';
                    if (totalEl1) totalEl1.textContent = '₵0.00';
                    if (totalEl2) totalEl2.textContent = '₵0.00';
                    return;
                }

                let subtotal = 0;
                list.innerHTML = invoiceProcedures.map((item, index) => {
                    const lineTotal = item.quantity * item.unitPrice;
                    subtotal += lineTotal;
                    // Allow procedure removal if editing a DRAFT / PARTIAL invoice or creating a new one
                    const canModifyItems = !editingInvoiceId || editingInvoiceStatus === 'DRAFT' || editingInvoiceStatus === 'PARTIAL';
                    const actionHtml = canModifyItems 
                        ? `<button class="btn btn-secondary btn-sm" style="color:var(--danger);padding:0px 6px;" onclick="PatientBilling.removeProcedure(${index})"><i class="fas fa-times"></i></button>`
                        : `<span style="color:var(--text-tertiary);" title="Procedures cannot be removed during edit"><i class="fas fa-lock" style="opacity:0.5;"></i></span>`;

                    return `
            <tr>
                <td><div style="font-size:0.85rem;font-weight:500;">${Utils.escapeHtml(item.description)}</div></td>
                <td style="text-align:right;">
                    <div style="display:inline-flex;align-items:center;gap:4px;">
                        <button class="btn btn-secondary btn-sm" style="padding:2px 8px;font-size:0.75rem;" onclick="PatientBilling.updateQuantity(${index}, -1)">-</button>
                        <span style="min-width:30px;text-align:center;font-weight:600;">${item.quantity}</span>
                        <button class="btn btn-secondary btn-sm" style="padding:2px 8px;font-size:0.75rem;" onclick="PatientBilling.updateQuantity(${index}, 1)">+</button>
                    </div>
                </td>
                <td style="text-align:right;">${typeof Currency !== "undefined" ? Currency.format(item.unitPrice) : "₵" + parseFloat(item.unitPrice).toFixed(2)}</td>
                <td style="text-align:center;">
                    ${actionHtml}
                </td>
            </tr>
            `;
                }).join('');

                const discountValue = parseFloat(discountInput ?.value || 0) || 0;
                let discountAmount = 0;
                if (discountType === 'PERCENT') {
                    discountAmount = (subtotal * discountValue) / 100;
                } else {
                    discountAmount = discountValue;
                }
                discountAmount = Math.min(discountAmount, subtotal);
                const finalTotal = Math.max(0, subtotal - discountAmount);
                const formattedTotal = typeof Currency !== "undefined" ? Currency.format(finalTotal) : "₵" + finalTotal.toFixed(2);

                if (subtotalEl) subtotalEl.textContent = typeof Currency !== "undefined" ? Currency.format(subtotal) : "₵" + subtotal.toFixed(2);
                if (discountShowEl) discountShowEl.textContent = typeof Currency !== "undefined" ? "-" + Currency.format(discountAmount) : "-₵" + discountAmount.toFixed(2);
                if (totalEl1) totalEl1.textContent = formattedTotal;
                if (totalEl2) totalEl2.textContent = formattedTotal;
            }

            async function generateInvoice() {
                if (invoiceProcedures.length === 0) {
                    Toast.show('Cannot create invoice without procedures', 'error');
                    return;
                }

                let subtotal = 0;
                invoiceProcedures.forEach(item => {
                    subtotal += item.quantity * item.unitPrice;
                });
                const discountInput = document.getElementById('invoiceDiscount');
                const discountValue = parseFloat(discountInput?.value || 0) || 0;
                let discountAmount = 0;
                if (discountType === 'PERCENT') {
                    discountAmount = subtotal * (discountValue / 100);
                } else {
                    discountAmount = discountValue;
                }
                discountAmount = Math.min(discountAmount, subtotal);
                const billingNotes = document.getElementById('invoiceNotes').value;

                const items = invoiceProcedures.map(proc => ({
                    description: proc.description,
                    quantity: proc.quantity,
                    unitPrice: proc.unitPrice
                }));

                const payload = {
                    patientId,
                    items,
                    billingNotes,
                    discountAmount
                };

                try {
                    const saveBtn = document.getElementById('saveInvoiceBtn');
                    if (saveBtn) {
                        saveBtn.disabled = true;
                        saveBtn.textContent = editingInvoiceId ? 'Saving...' : 'Creating...';
                    }

                    if (editingInvoiceId) {
                        // Update existing invoice
                        await API.put(`/billing/invoices/${editingInvoiceId}`, payload);
                        Toast.show('Invoice updated successfully!', 'success');
                    } else {
                        // Create new invoice
                        await API.post('/billing/invoices', payload);
                        Toast.show('Invoice created successfully!', 'success');
                    }

                    Modal.close('newInvoiceModal');
                    invoiceProcedures = [];
                    editingInvoiceId = null;
                    document.getElementById('invoiceNotes').value = '';
                    if (discountInput) discountInput.value = '0.00';

                    // Reset modal title and button text
                    const modalTitle = document.querySelector('#newInvoiceModal .modal__title');
                    if (modalTitle) modalTitle.textContent = 'New Invoice';
                    if (saveBtn) saveBtn.textContent = 'Generate Invoice';

                    await loadInvoices();
                } catch (err) {
                    // Error already displayed by API
                } finally {
                    const saveBtn = document.getElementById('saveInvoiceBtn');
                    if (saveBtn) {
                        saveBtn.disabled = false;
                        saveBtn.textContent = editingInvoiceId ? 'Save Changes' : 'Generate Invoice';
                    }
                }
            }

            async function printInvoice(invoiceId) {
                try {
                    const invoice = await API.get(`/billing/invoices/${invoiceId}`);
                    if (!invoice) {
                        Toast.show("Invoice not found", "error");
                        return;
                    }

                    const displayDate = invoice.createdAt
                        ? new Date(invoice.createdAt).toLocaleDateString('en-GH', { year: 'numeric', month: 'long', day: 'numeric' })
                        : invoice.issueDate
                            ? new Date(invoice.issueDate).toLocaleDateString('en-GH', { year: 'numeric', month: 'long', day: 'numeric' })
                            : '—';

                    const dueDate = invoice.dueDate
                        ? new Date(invoice.dueDate).toLocaleDateString('en-GH', { year: 'numeric', month: 'long', day: 'numeric' })
                        : '—';

                    const itemsHtml = (invoice.items || []).map(item => {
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
                } catch (err) {
                    console.error("Print error:", err);
                    Toast.show('Failed to download invoice PDF', 'error');
                }
            }

            function openPaymentModal(invoiceId, balanceDue) {
                const modal = document.getElementById('paymentModal');
                if (!modal) return;

                // Store invoice ID for payment
                modal.dataset.invoiceId = invoiceId;

                // Pre-fill amount with balance due
                const amountInput = document.getElementById('paymentAmount');
                if (amountInput) amountInput.value = balanceDue.toFixed(2);

                // Reset other fields
                document.getElementById('paymentMethod').value = 'CASH';
                document.getElementById('paymentReference').value = '';
                document.getElementById('paymentNotes').value = '';

                Modal.open('paymentModal');
            }

            async function recordPayment(e) {
                e.preventDefault();

                const modal = document.getElementById('paymentModal');
                const invoiceId = modal?.dataset?.invoiceId;
                if (!invoiceId) {
                    Toast.show('No invoice selected', 'error');
                    return;
                }

                const amount = parseFloat(document.getElementById('paymentAmount').value);
                const method = document.getElementById('paymentMethod').value;
                const reference = document.getElementById('paymentReference').value || null;
                const notes = document.getElementById('paymentNotes').value || null;

                if (!amount || amount <= 0) {
                    Toast.show('Please enter a valid amount', 'error');
                    return;
                }

                if (!method) {
                    Toast.show('Please select a payment method', 'error');
                    return;
                }

                try {
                    const btn = document.getElementById('recordPaymentBtn');
                    if (btn) {
                        btn.disabled = true;
                        btn.textContent = 'Processing...';
                    }

                    await API.post(`/billing/payments/${invoiceId}/record`, {
                        amount: amount,
                        method: method,
                        referenceNumber: reference,
                        notes: notes
                    });

                    Toast.show('Payment recorded successfully!', 'success');
                    Modal.close('paymentModal');
                    document.getElementById('paymentForm').reset();
                    await loadInvoices();
                } catch (err) {
                    // Error already displayed by API
                } finally {
                    const btn = document.getElementById('recordPaymentBtn');
                    if (btn) {
                        btn.disabled = false;
                        btn.textContent = 'Record Payment';
                    }
                }
            }

            function connectWebSocket() {
                if (typeof SockJS !== 'undefined' && typeof Stomp !== 'undefined') {
                    const socket = new SockJS('/ws');
                    const stompClient = Stomp.over(socket);
                    stompClient.debug = null;

                    stompClient.connect({}, function(frame) {
                        console.log('Connected to Patient Billing WebSocket');

                        stompClient.subscribe('/topic/billing', function(message) {
                            loadInvoices();
                        });
                    }, function(error) {
                        console.log("WebSocket Disconnected. Reconnecting in 5s...");
                        setTimeout(connectWebSocket, 5000);
                    });
                }
            }

            // Public API
            return {
                init,
                openNewInvoiceModal,
                editInvoice,
                addProcedureToInvoice,
                removeProcedure,
                updateQuantity,
                generateInvoice,
                printInvoice,
                openPaymentModal,
                recordPayment,
                setDiscountType,
                renderDraftInvoice
            };
        })();

        // Expose to global scope for inline event handlers
        window.PatientBilling = PatientBilling;