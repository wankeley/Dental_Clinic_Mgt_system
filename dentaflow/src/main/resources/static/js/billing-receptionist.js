/**
 * Billing Receptionist Module
 * Handles invoice management for receptionists
 * - View all invoices created by dentists
 * - Filter and search by patient, invoice#, date, dentist
 * - Approve invoices with confirmation
 * - View invoice details
 * - Print invoices
 */
const BillingReceptionist = {
  invoices: [],
  currentDetailInvoiceId: null,
  pendingApproveInvoiceId: null,
  pendingPaymentInvoiceId: null,

  /**
   * Initialize the billing receptionist page
   */
  async init() {
    try {
      await this.loadInvoices();
      this.attachEventListeners();
      this.connectWebSocket();
    } catch (error) {
      console.error("Error initializing billing receptionist:", error);
      Toast.show("Error loading invoices", "error");
    }
  },

  /**
   * Load all invoices from the backend
   */
  async loadInvoices() {
    try {
      const result = await API.get("/billing/invoices");
      this.invoices = Array.isArray(result) ? result : [];
      this.renderInvoices();
    } catch (error) {
      console.error("Error loading invoices:", error);
      this.invoices = [];
      this.renderInvoices();
    }
  },

  /**
   * Map invoice status to display status
   * DRAFT -> Pending
   * SENT -> Approved
   * PAID -> Paid
   * PENDING -> Pending
   */
  mapStatus(status) {
    const statusMap = {
      DRAFT: "pending",
      PENDING: "pending",
      SENT: "pending",
      PAID: "paid",
      PARTIAL: "partial",
      CANCELLED: "cancelled",
    };
    return statusMap[status] || status.toLowerCase();
  },

  /**
   * Get badge class for status
   */
  getStatusBadgeClass(status) {
    const mappedStatus = this.mapStatus(status);
    switch (mappedStatus) {
      case "pending":
        return "danger";
      case "partial":
        return "warning";
      case "paid":
        return "success";
      case "cancelled":
        return "neutral";
      default:
        return "neutral";
    }
  },

  getStatusLabel(status) {
    const map = {
      DRAFT: "Draft",
      PENDING: "Unpaid",
      SENT: "Unpaid",
      PAID: "Paid",
      PARTIAL: "Part Paid",
      CANCELLED: "Cancelled",
    };
    return map[status] || status;
  },

  /**
   * Render invoices table
   */
  renderInvoices() {
    const tbody = document.getElementById("invoicesTableBody");
    if (!tbody) return;

    // Get filter values
    const searchValue =
      document.getElementById("searchInput")?.value?.toLowerCase() || "";
    const dateValue = document.getElementById("dateFilter")?.value || "";
    const statusValue = document.getElementById("statusFilter")?.value || "";

    // Filter invoices
    let filteredInvoices = this.invoices.filter((invoice) => {
      // Search filter
      if (searchValue) {
        const matchesInvoice = invoice.invoiceNumber
          ?.toLowerCase()
          .includes(searchValue);
        const matchesPatient = invoice.patientName
          ?.toLowerCase()
          .includes(searchValue);
        const matchesDentist = invoice.dentistName
          ?.toLowerCase()
          .includes(searchValue);
        if (!matchesInvoice && !matchesPatient && !matchesDentist) {
          return false;
        }
      }

      // Date filter
      if (dateValue) {
        const invoiceDate = invoice.createdAt
          ? new Date(invoice.createdAt).toISOString().split("T")[0]
          : invoice.issueDate
            ? new Date(invoice.issueDate).toISOString().split("T")[0]
            : "";
        if (invoiceDate !== dateValue) {
          return false;
        }
      }

      // Status filter
      if (statusValue) {
        const mappedStatus = this.mapStatus(invoice.status);
        if (mappedStatus !== statusValue) {
          return false;
        }
      }

      return true;
    });

    // Sort by date, newest first
    filteredInvoices.sort((a, b) => {
      const dateA = new Date(a.createdAt || a.issueDate);
      const dateB = new Date(b.createdAt || b.issueDate);
      return dateB - dateA;
    });

    // Update Stats
    this.updateStats(filteredInvoices);

    if (filteredInvoices.length === 0) {
      tbody.innerHTML = `
                <tr>
                    <td colspan="7">
                        <div class="empty-state">
                            <div class="empty-state-icon"><i class="fas fa-file-invoice"></i></div>
                            <div class="empty-state-title">No invoices found</div>
                            <p class="empty-state-desc">Try adjusting your filters or search criteria</p>
                        </div>
                    </td>
                </tr>
            `;
      return;
    }

    tbody.innerHTML = filteredInvoices
      .map((invoice) => {
        const statusBadgeClass = this.getStatusBadgeClass(invoice.status);
        const statusLabel = this.getStatusLabel(invoice.status);
        const displayDate = invoice.createdAt
          ? new Date(invoice.createdAt).toLocaleDateString("en-GH")
          : invoice.issueDate
            ? new Date(invoice.issueDate).toLocaleDateString("en-GH")
            : "—";

        const amount =
          typeof Currency !== "undefined"
            ? Currency.format(invoice.grandTotal)
            : "₵" + parseFloat(invoice.grandTotal).toFixed(2);

        const balanceDue = invoice.balanceDue || 0;
        const totalPaid = invoice.totalAmountPaid || 0;
        const progressPct = invoice.paymentProgress || 0;
        const totalPaidFormatted = typeof Currency !== "undefined"
            ? Currency.format(totalPaid)
            : "₵" + parseFloat(totalPaid).toFixed(2);

        // Show pay button for any invoice with balance due (not fully paid or cancelled)
        const canRecordPayment = balanceDue > 0 && invoice.status !== "PAID" && invoice.status !== "CANCELLED";
        const recordPaymentButton = canRecordPayment
          ? `<button class="btn btn-warning btn-sm" onclick="BillingReceptionist.openPaymentModal('${invoice.id}')">
                    <i class="fas fa-money-bill"></i> Pay
                </button>`
          : "";

        return `
                <tr>
                    <td><strong>${invoice.invoiceNumber || "—"}</strong></td>
                    <td>${invoice.patientName || "—"}</td>
                    <td>${invoice.dentistName || "—"}</td>
                    <td>${displayDate}</td>
                    <td style="font-weight: 600;">${amount}
                        ${progressPct > 0 && progressPct < 100 ? `<div style="margin-top:4px;"><div style="background:#e5e7eb;border-radius:4px;height:6px;width:100%;overflow:hidden;"><div style="background:#f59e0b;height:100%;width:${progressPct}%;border-radius:4px;"></div></div><div style="font-size:0.65rem;color:var(--text-tertiary);margin-top:2px;">${totalPaidFormatted} paid (${progressPct}%)</div></div>` : ''}
                    </td>
                    <td><span class="badge badge-${statusBadgeClass}">${statusLabel}</span></td>
                    <td>
                        <div class="table-actions">
                            <button class="action-btn" onclick="BillingReceptionist.viewInvoiceDetail('${invoice.id}')" title="View Details">
                                <i class="fas fa-eye"></i>
                            </button>
                            <button class="action-btn" onclick="BillingReceptionist.printInvoice('${invoice.id}')" title="Print">
                                <i class="fas fa-print"></i>
                            </button>
                            ${recordPaymentButton}
                        </div>
                    </td>
                </tr>
            `;
      })
      .join("");
  },

  /**
   * Update the stat cards
   */
  updateStats(filteredInvoices) {
    const total = filteredInvoices.length;
    const pending = filteredInvoices.filter(
      (inv) => this.mapStatus(inv.status) === "pending",
    ).length;
    const approved = filteredInvoices.filter(
      (inv) => this.mapStatus(inv.status) === "approved",
    ).length;

    const statTotal = document.getElementById("statTotal");
    const statPending = document.getElementById("statPending");
    const statApproved = document.getElementById("statApproved");

    if (statTotal) statTotal.textContent = total;
    if (statPending) statPending.textContent = pending;
    if (statApproved) statApproved.textContent = approved;
  },

  /**
   * Attach event listeners
   */
  attachEventListeners() {
    // Search input
    const searchInput = document.getElementById("searchInput");
    if (searchInput) {
      let searchTimeout;
      searchInput.addEventListener("input", (e) => {
        clearTimeout(searchTimeout);
        searchTimeout = setTimeout(() => {
          this.renderInvoices();
        }, 300);
      });
    }

    // Date filter
    const dateFilter = document.getElementById("dateFilter");
    if (dateFilter) {
      dateFilter.addEventListener("change", () => {
        this.renderInvoices();
      });
    }

    // Status filter
    const statusFilter = document.getElementById("statusFilter");
    if (statusFilter) {
      statusFilter.addEventListener("change", () => {
        this.renderInvoices();
      });
    }
  },

  /**
   * Clear all filters
   */
  clearFilters() {
    const searchInput = document.getElementById("searchInput");
    const dateFilter = document.getElementById("dateFilter");
    const statusFilter = document.getElementById("statusFilter");

    if (searchInput) searchInput.value = "";
    if (dateFilter) dateFilter.value = "";
    if (statusFilter) statusFilter.value = "";

    this.renderInvoices();
  },

  /**
   * View invoice details in modal
   */
  async viewInvoiceDetail(invoiceId) {
    try {
      const invoice = this.invoices.find((inv) => inv.id === invoiceId);
      if (!invoice) {
        Toast.show("Invoice not found", "error");
        return;
      }

      this.currentDetailInvoiceId = invoiceId;

      const content = document.getElementById("invoiceDetailContent");
      if (!content) return;

      const statusBadgeClass = this.getStatusBadgeClass(invoice.status);
      const statusLabel = this.getStatusLabel(invoice.status);
      const totalPaid = invoice.totalAmountPaid || 0;
      const progressPct = invoice.paymentProgress || 0;
      const totalPaidFormatted = typeof Currency !== "undefined"
        ? Currency.format(totalPaid)
        : "₵" + parseFloat(totalPaid).toFixed(2);

      const itemsHtml = (invoice.items || [])
        .map(
          (item) => `
                <tr>
                    <td style="padding: 12px 16px; font-size: 0.85rem; color: var(--text-primary); border-bottom: 1px solid rgba(0,0,0,0.03);">${item.description || "—"}</td>
                    <td style="padding: 12px 16px; font-size: 0.85rem; color: var(--text-primary); text-align:center; border-bottom: 1px solid rgba(0,0,0,0.03);">${item.quantity || 1}</td>
                    <td style="padding: 12px 16px; font-size: 0.85rem; color: var(--text-primary); text-align:right; border-bottom: 1px solid rgba(0,0,0,0.03);">${typeof Currency !== "undefined" ? Currency.format(item.unitPrice || 0) : "₵" + parseFloat(item.unitPrice || 0).toFixed(2)}</td>
                    <td style="padding: 12px 16px; font-size: 0.85rem; font-weight: 600; color: var(--text-primary); text-align:right; border-bottom: 1px solid rgba(0,0,0,0.03);">${typeof Currency !== "undefined" ? Currency.format((item.quantity || 1) * (item.unitPrice || 0)) : "₵" + parseFloat((item.quantity || 1) * (item.unitPrice || 0)).toFixed(2)}</td>
                </tr>
            `,
        )
        .join("");

      const displayDate = invoice.createdAt
        ? new Date(invoice.createdAt).toLocaleDateString("en-GH")
        : invoice.issueDate
          ? new Date(invoice.issueDate).toLocaleDateString("en-GH")
          : "—";
      const dueDate = invoice.dueDate
        ? new Date(invoice.dueDate).toLocaleDateString("en-GH")
        : "—";

      content.innerHTML = `
                <!-- Invoice Header -->
                <div style="display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: var(--space-xl); padding-bottom: var(--space-md); border-bottom: 2px solid rgba(0,0,0,0.06);">
                    <div>
                        <h2 style="font-size: 1.5rem; font-weight: 700; color: var(--text-primary); margin-bottom: 4px; letter-spacing: -0.5px;">INVOICE</h2>
                        <div style="color: var(--text-secondary); font-size: 0.85rem; font-weight: 500;">Michigan Dental Clinic</div>
                    </div>
                    <div style="text-align: right;">
                        <div style="font-size: 1.1rem; font-weight: 700; color: var(--primary); margin-bottom: 6px;">#${invoice.invoiceNumber || "—"}</div>
                        <span class="badge badge-${statusBadgeClass}" style="font-size: 0.7rem; padding: 4px 10px;">${statusLabel}</span>
                    </div>
                </div>

                <!-- Invoice Info Grid -->
                <div style="display: grid; grid-template-columns: 1fr 1fr; gap: var(--space-md); margin-bottom: var(--space-xl);">
                    <!-- Bill To -->
                    <div style="background: var(--bg-input); padding: var(--space-md) var(--space-lg); border-radius: var(--radius-md);">
                        <div style="font-size: 0.7rem; font-weight: 700; color: var(--text-tertiary); text-transform: uppercase; letter-spacing: 0.5px; margin-bottom: 8px;">Bill To</div>
                        <div style="font-weight: 600; color: var(--text-primary); font-size: 1rem; margin-bottom: 4px;">${invoice.patientName || "—"}</div>
                        <div style="font-size: 0.8rem; color: var(--text-secondary);">Attending Dentist: <span style="color: var(--text-primary); font-weight: 500;">${invoice.dentistName || "—"}</span></div>
                    </div>
                    
                    <!-- Dates -->
                    <div style="background: var(--bg-input); padding: var(--space-md) var(--space-lg); border-radius: var(--radius-md); display: flex; flex-direction: column; justify-content: center; gap: 8px;">
                        <div style="display: flex; justify-content: space-between; align-items: center;">
                            <span style="font-size: 0.8rem; color: var(--text-secondary); font-weight: 500;">Issue Date:</span>
                            <span style="font-size: 0.85rem; font-weight: 600; color: var(--text-primary);">${displayDate}</span>
                        </div>
                        <div style="display: flex; justify-content: space-between; align-items: center;">
                            <span style="font-size: 0.8rem; color: var(--text-secondary); font-weight: 500;">Due Date:</span>
                            <span style="font-size: 0.85rem; font-weight: 600; color: var(--text-primary);">${dueDate}</span>
                        </div>
                    </div>
                </div>

                <!-- Invoice Items -->
                <div style="margin-bottom: var(--space-xl); border: 1px solid rgba(0,0,0,0.06); border-radius: var(--radius-md); overflow: hidden;">
                    <table style="width: 100%; border-collapse: collapse;">
                        <thead style="background: var(--bg-input); border-bottom: 1px solid rgba(0,0,0,0.06);">
                            <tr>
                                <th style="padding: 12px 16px; font-size: 0.7rem; font-weight: 700; color: var(--text-secondary); text-transform: uppercase; text-align: left; letter-spacing: 0.5px;">Description</th>
                                <th style="padding: 12px 16px; font-size: 0.7rem; font-weight: 700; color: var(--text-secondary); text-transform: uppercase; text-align: center; width: 80px; letter-spacing: 0.5px;">Qty</th>
                                <th style="padding: 12px 16px; font-size: 0.7rem; font-weight: 700; color: var(--text-secondary); text-transform: uppercase; text-align: right; width: 120px; letter-spacing: 0.5px;">Unit Price</th>
                                <th style="padding: 12px 16px; font-size: 0.7rem; font-weight: 700; color: var(--text-secondary); text-transform: uppercase; text-align: right; width: 120px; letter-spacing: 0.5px;">Total</th>
                            </tr>
                        </thead>
                        <tbody>
                            ${itemsHtml}
                        </tbody>
                    </table>
                </div>

                <!-- Invoice Summary and Totals -->
                <div style="display: flex; justify-content: flex-end; margin-bottom: var(--space-xl);">
                    <div style="width: 320px; background: var(--bg-card); border: 1px solid rgba(0,0,0,0.05); padding: var(--space-md) var(--space-lg); border-radius: var(--radius-md);">
                        <div style="display: flex; justify-content: space-between; padding: var(--space-xs) 0; border-bottom: 1px dashed rgba(0,0,0,0.06); font-size: 0.85rem; color: var(--text-secondary);">
                            <span>Subtotal:</span>
                            <strong style="color: var(--text-primary);">${typeof Currency !== "undefined" ? Currency.format(invoice.subTotal || 0) : "₵" + parseFloat(invoice.subTotal || 0).toFixed(2)}</strong>
                        </div>
                        <div style="display: flex; justify-content: space-between; padding: var(--space-xs) 0; border-bottom: 1px dashed rgba(0,0,0,0.06); font-size: 0.85rem; color: var(--text-secondary);">
                            <span>Discount:</span>
                            <strong style="color: var(--text-primary);">${typeof Currency !== "undefined" ? Currency.format(invoice.discountAmount || 0) : "₵" + parseFloat(invoice.discountAmount || 0).toFixed(2)}</strong>
                        </div>
                        <div style="display: flex; justify-content: space-between; padding: var(--space-xs) 0; border-bottom: 1px dashed rgba(0,0,0,0.06); font-size: 0.85rem; color: var(--text-secondary);">
                            <span>Grand Total:</span>
                            <strong style="color: var(--text-primary); font-size: 0.95rem;">${typeof Currency !== "undefined" ? Currency.format(invoice.grandTotal || 0) : "₵" + parseFloat(invoice.grandTotal || 0).toFixed(2)}</strong>
                        </div>
                        <div style="display: flex; justify-content: space-between; padding: var(--space-xs) 0; border-bottom: 1px dashed rgba(0,0,0,0.06); font-size: 0.85rem; color: var(--text-secondary);">
                            <span>Total Paid:</span>
                            <strong style="color: var(--success); font-size: 0.95rem;">${totalPaidFormatted}</strong>
                        </div>
                        <div style="display: flex; justify-content: space-between; padding: var(--space-sm) 0 0 0; font-size: 1.1rem; font-weight: 700; color: ${parseFloat(invoice.balanceDue) > 0 ? 'var(--danger)' : 'var(--success)'};">
                            <span>Balance Due:</span>
                            <span>${typeof Currency !== "undefined" ? Currency.format(invoice.balanceDue || 0) : "₵" + parseFloat(invoice.balanceDue || 0).toFixed(2)}</span>
                        </div>
                    </div>
                </div>

                ${invoice.billingNotes ? `<div style="margin-top: var(--space-md); padding: var(--space-md) var(--space-lg); background: var(--bg-input); border-radius: var(--radius-md); border-left: 4px solid var(--primary);">
                    <strong style="font-size: 0.75rem; font-weight: 700; color: var(--text-tertiary); text-transform: uppercase; display: block; margin-bottom: 4px;">Notes</strong>
                    <p style="font-size: 0.85rem; color: var(--text-secondary); line-height: 1.5; margin: 0;">${Utils.escapeHtml(invoice.billingNotes)}</p>
                </div>` : ''}
            `;

      Modal.open("invoiceDetailModal");
    } catch (e) {
      console.error("Error loading invoice details:", e);
      Toast.show("Failed to load invoice details", "error");
    }
  },

  /**
   * Print invoice PDF
   */
  async printInvoice(invoiceId) {
    if (!invoiceId) invoiceId = this.currentDetailInvoiceId;
    if (!invoiceId) return;
    try {
        await API.downloadBlob(`/billing/invoices/${invoiceId}/pdf`, `invoice-${invoiceId}.pdf`);
    } catch (err) {
        Toast.show('Failed to download invoice PDF', 'error');
    }
  }
};

// Initialize on page load
document.addEventListener("DOMContentLoaded", () => {
  BillingReceptionist.init();
});

// Expose to global scope
window.BillingReceptionist = BillingReceptionist;