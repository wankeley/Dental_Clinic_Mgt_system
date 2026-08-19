/**
 * DentaFlow — Billing Module
 * Manages invoices, payments, and billing statistics.
 *
 * SYSTEM FLOW:
 *  Dentist completes appointment → saves clinical note → appointment status = COMPLETED →
 *  "Ready to Bill" tab shows these appointments → Receptionist creates invoice →
 *  Records payment → Monthly Revenue updates.
 */
const billing = {
  currentFilter: null,
  invoices: [],
  payments: [],
  pendingPaymentInvoiceId: null,

  /**
   * Initialize billing page — sidebar is handled by app.js
   */
  async init() {
    try {
      this.applyRoleBasedRestrictions();
      await this.loadStats();
      await this.loadInvoices();
      await this.loadRecentPayments();
      this.attachEventListeners();
      this.connectWebSocket();
    } catch (error) {
      console.error("Error initializing billing:", error);
      Toast.show("Error loading billing page", "error");
    }
  },

  /**
   * Apply role-based UI restrictions
   * Receptionists cannot see sensitive financial data
   */
  applyRoleBasedRestrictions() {
    const userRole = window.authService?.getHighestRole?.();

    if (userRole === 'RECEPTIONIST') {
      // Hide sensitive financial stats
      const elementsToHide = [
        'statRevenue',      // Monthly Revenue
        'statOverdue',      // Overdue Balances
        'totalAR',          // Total Accounts Receivable
        'statPaidToday',    // Payments Today
        'newInvoiceBtn'     // New Invoice button
      ];

      elementsToHide.forEach(id => {
        const el = document.getElementById(id);
        if (el) {
          const parent = el.closest('.stat-card') || el.closest('.balance-card') || el.closest('.page-header__actions');
          if (parent) {
            parent.style.display = 'none';
          } else {
            el.style.display = 'none';
          }
        }
      });

      // Hide the New Invoice button specifically
      const newInvoiceBtn = document.querySelector('.page-header__actions .btn-primary');
      if (newInvoiceBtn && newInvoiceBtn.textContent.includes('New Invoice')) {
        newInvoiceBtn.style.display = 'none';
      }

      // Adjust the stats grid layout for receptionists
      const statsGrid = document.querySelector('.stats-grid');
      if (statsGrid) {
        statsGrid.style.gridTemplateColumns = 'repeat(1, 1fr)';
        statsGrid.style.maxWidth = '300px';
      }

      // Adjust the billing grid layout for receptionists (hide the right sidebar)
      const billingGrid = document.querySelector('.billing-grid');
      if (billingGrid) {
        billingGrid.style.gridTemplateColumns = '1fr';
      }

      // Update page title and subtitle for receptionists
      const pageTitle = document.querySelector('.page-header__title');
      const pageSubtitle = document.querySelector('.page-header__subtitle');
      if (pageTitle) pageTitle.textContent = 'Invoice Management';
      if (pageSubtitle) pageSubtitle.textContent = 'View invoices, manage insurance claims, and track billing status.';

      // Load today's invoices by default for receptionists
      this.loadInvoicesForToday();
    }
  },

  /**
   * Load and display billing statistics from backend.
   *
   * NOTE on Monthly Revenue: this now counts all SENT/PARTIAL/PAID invoices
   * created this month (committed revenue), not just fully paid invoices.
   * This means creating an invoice immediately bumps the stat.
   */
  async loadStats() {
    // Reset to loading state
    ["statRevenue", "statOverdue", "statDrafts", "statClaims", "statTotalGenerated"].forEach((id) => {
      const el = document.getElementById(id);
      if (el) el.textContent = "…";
    });
    const arElement = document.getElementById("totalAR");
    if (arElement) arElement.textContent = "…";

    try {
      const stats = await API.get("/billing/invoices/stats");

      const statRevEl = document.getElementById("statRevenue");
      if (statRevEl) {
        statRevEl.textContent = Currency.format(stats.monthlyRevenue || 0);
        // Add a tooltip explaining what this stat means
        statRevEl.title =
          "Total invoiced this month (Sent + Partial + Paid invoices). Does not include Draft invoices.";
      }

      const statOverdueEl = document.getElementById("statOverdue");
      if (statOverdueEl)
        statOverdueEl.textContent = Currency.format(stats.overdueBalance || 0);

      const statPaidTodayEl = document.getElementById("statPaidToday");
      if (statPaidTodayEl) {
        statPaidTodayEl.textContent = Currency.format(stats.paidToday || 0);
        statPaidTodayEl.title = "Total payments collected today across all payment methods.";
      }

      if (arElement)
        arElement.textContent = Currency.format(
          stats.totalAccountsReceivable || 0,
        );

      const statTotalGeneratedEl = document.getElementById("statTotalGenerated");
      if (statTotalGeneratedEl) {
        statTotalGeneratedEl.textContent = Currency.format(stats.totalAmountGenerated || 0);
        statTotalGeneratedEl.title = "Total amount paid and confirmed across all invoices (excluding drafts and cancelled)";
      }
    } catch (error) {
      console.error("Error loading billing statistics:", error);
      ["statRevenue", "statOverdue"].forEach(
        (id) => {
          const el = document.getElementById(id);
          if (el) el.textContent = "0";
        },
      );
      const statPaidTodayEl = document.getElementById("statPaidToday");
      if (statPaidTodayEl) statPaidTodayEl.textContent = "₵0.00";
      if (arElement) arElement.textContent = "₵0.00";
      const statTotalGeneratedEl = document.getElementById("statTotalGenerated");
      if (statTotalGeneratedEl) statTotalGeneratedEl.textContent = "₵0.00";
    }
  },

  /**
   * Load invoices for today only (for receptionists)
   */
  async loadInvoicesForToday() {
    try {
      const today = new Date().toISOString().split('T')[0];
      const result = await API.get(`/billing/invoices?date=${today}`);
      this.invoices = Array.isArray(result) ? result : [];
      this.renderInvoiceTable(this.invoices);
    } catch (error) {
      console.error("Error loading today's invoices:", error);
      this.invoices = [];
      this.renderInvoiceTable([]);
    }
  },

  /**
   * Apply date filter from the date filter input
   */
  async applyDateFilter() {
    const dateInput = document.getElementById('dateFilter');
    const dateValue = dateInput ? dateInput.value.trim() : '';

    if (!dateValue) {
      // If empty, load all invoices
      await this.loadInvoices(this.currentFilter);
      return;
    }

    try {
      const result = await API.get(`/billing/invoices?date=${dateValue}`);
      this.invoices = Array.isArray(result) ? result : [];
      this.renderInvoiceTable(this.invoices);
    } catch (error) {
      console.error("Error loading filtered invoices:", error);
      Toast.show("Error loading invoices for the selected date", "error");
      this.invoices = [];
      this.renderInvoiceTable([]);
    }
  },

  /**
   * Clear date filter and show all invoices
   */
  async clearDateFilter() {
    const dateInput = document.getElementById('dateFilter');
    if (dateInput) {
      dateInput.value = '';
    }
    await this.loadInvoices(this.currentFilter);
  },

  /**
   * Load invoices from the backend
   * @param {string|null} status - null = all, "UNPAID" = unpaid endpoint, any other = ?status=X
   */
  async loadInvoices(status = null) {
    try {
      let endpoint = "/billing/invoices";

      if (status === "UNPAID") {
        endpoint = "/billing/invoices/unpaid";
      } else if (status) {
        endpoint += "?status=" + encodeURIComponent(status);
      }

      const result = await API.get(endpoint);
      // API returns the data field which is already an array
      this.invoices = Array.isArray(result) ? result : [];
      this.renderInvoiceTable(this.invoices);
    } catch (error) {
      console.error("Error loading invoices:", error);
      Toast.show("Error loading invoices", "error");
      this.invoices = [];
      this.renderInvoiceTable([]);
    }
  },

  /**
   * Render the full invoice table body
   * @param {Array} invoices
   */
  renderInvoiceTable(invoices) {
    const tbody = document.getElementById("invoiceTableBody");
    if (!tbody) {
      console.error("invoiceTableBody element not found");
      return;
    }

    tbody.innerHTML = "";

    if (!invoices || invoices.length === 0) {
      tbody.innerHTML =
        '<tr><td colspan="7" style="text-align:center;padding:2rem;color:var(--text-secondary);">No invoices found</td></tr>';
      return;
    }

    invoices.forEach((invoice) => {
      tbody.appendChild(this.renderInvoiceRow(invoice));
    });
    
    if (window.authService) {
        window.authService.applyPermissionFilters();
    }
  },

  /**
   * Build and return a single <tr> for an invoice
   * @param {object} invoice
   * @returns {HTMLTableRowElement}
   */
  renderInvoiceRow(invoice) {
    const tr = document.createElement("tr");

    const patientName = invoice.patientName || "Unknown";
    const patientInitials =
      patientName !== "Unknown"
        ? patientName
            .split(" ")
            .map((w) => w.charAt(0))
            .join("")
            .toUpperCase()
            .slice(0, 2)
        : "UK";

    const statusBadgeClass = this.getStatusBadgeClass(invoice.status);
    const statusLabel = this.getStatusLabel(invoice.status);
    const balanceDueFormatted = Currency.format(invoice.balanceDue || 0);
    const grandTotalFormatted = Currency.format(invoice.grandTotal || 0);
    const totalPaidFormatted = Currency.format(invoice.totalAmountPaid || 0);

    const isDue = parseFloat(invoice.balanceDue) > 0;
    const dueColor = isDue ? "var(--danger)" : "var(--success)";
    const progressPct = invoice.paymentProgress || 0;

    // Date display — prefer createdAt, fall back to issueDate
    let displayDate = "—";
    if (invoice.createdAt) {
      displayDate = new Date(invoice.createdAt).toLocaleDateString("en-GH");
    } else if (invoice.issueDate) {
      displayDate = new Date(invoice.issueDate).toLocaleDateString("en-GH");
    }

    tr.innerHTML = `
      <td><strong>${invoice.invoiceNumber || "—"}</strong></td>
      <td>
        <div style="display:flex;align-items:center;gap:8px;">
          <div class="header-avatar" style="width:24px;height:24px;font-size:0.6rem;">
            ${patientInitials}
          </div>
          ${patientName}
        </div>
      </td>
      <td>${displayDate}</td>
      <td>${grandTotalFormatted}</td>
      <td style="color:${dueColor};font-weight:700;">${balanceDueFormatted}
        ${progressPct > 0 && progressPct < 100 ? `<div style="margin-top:4px;"><div style="background:#e5e7eb;border-radius:4px;height:6px;width:100%;overflow:hidden;"><div style="background:#f59e0b;height:100%;width:${progressPct}%;border-radius:4px;"></div></div><div style="font-size:0.65rem;color:var(--text-tertiary);margin-top:2px;">${totalPaidFormatted} paid (${progressPct}%)</div></div>` : ''}
      </td>
      <td><span class="badge badge-${statusBadgeClass}">${statusLabel}</span></td>
      <td style="text-align:right;">
        <div class="table-actions">
          <button class="table-action-btn" title="View Details"
            onclick="billing.viewInvoiceDetail('${invoice.id}')"><i class="fas fa-eye"></i></button>
          ${
            isDue
              ? `<button class="btn btn-secondary btn-sm" data-any-role="SUPER_ADMIN,CLINIC_ADMIN,RECEPTIONIST"
                onclick="billing.openPaymentModal('${invoice.id}')"><i class="fas fa-credit-card" style="margin-right:4px;"></i>Pay</button>`
              : ""
          }
          <button class="table-action-btn" title="Edit"
            onclick="billing.editInvoice('${invoice.id}')"><i class="fas fa-edit"></i></button>
          ${
            invoice.status === "DRAFT"
              ? `<button class="table-action-btn" title="Delete" style="color:var(--danger);"
                onclick="billing.deleteInvoice('${invoice.id}')"><i class="fas fa-trash"></i></button>`
              : ""
          }
        </div>
      </td>
    `;

    // Wire up dropdown toggle
    const toggle = tr.querySelector(".dropdown-toggle");
    const menu = tr.querySelector(".dropdown-menu");
    if (toggle && menu) {
      toggle.addEventListener("click", (e) => {
        e.stopPropagation();
        const isOpen = menu.style.display === "block";
        // Close all other open menus first
        document.querySelectorAll(".dropdown-menu").forEach((m) => {
          m.style.display = "none";
        });
        menu.style.display = isOpen ? "none" : "block";
      });
    }

    return tr;
  },

  /**
   * Map invoice status to badge CSS class
   * @param {string} status
   * @returns {string}
   */
  getStatusBadgeClass(status) {
    const map = {
      DRAFT: "neutral",
      PENDING: "danger",
      SENT: "danger",
      PARTIAL: "warning",
      PAID: "success",
      CANCELLED: "neutral",
    };
    return map[status] || "neutral";
  },

  /**
   * Get display label for invoice status
   */
  getStatusLabel(status) {
    const map = {
      DRAFT: "Draft",
      PENDING: "Unpaid",
      SENT: "Unpaid",
      PARTIAL: "Part Paid",
      PAID: "Paid",
      CANCELLED: "Cancelled",
    };
    return map[status] || status;
  },

  /**
   * Load 5 most recent payments
   */
  async loadRecentPayments() {
    try {
      const result = await API.get("/billing/payments/recent?limit=5");
      this.payments = Array.isArray(result) ? result : [];
      this.renderRecentPayments(this.payments);
    } catch (error) {
      console.error("Error loading recent payments:", error);
      this.renderRecentPayments([]);
    }
  },

  /**
   * Render the recent payments list in the right panel
   * @param {Array} payments
   */
  renderRecentPayments(payments) {
    const container = document.getElementById("recentPaymentsList");
    if (!container) return;

    container.innerHTML = "";

    if (!payments || payments.length === 0) {
      container.innerHTML =
        '<div style="padding:var(--space-md);color:var(--text-secondary);font-size:0.9rem;">No recent payments</div>';
      return;
    }

    payments.forEach((payment) => {
      const item = document.createElement("div");
      item.className = "tx-item";

      const patientName = payment.patientName || "Unknown Patient";
      const methodLabel = payment.paymentMethod || payment.method || "Payment";
      const methodEmoji = this.getPaymentMethodEmoji(methodLabel);
      const amountFormatted = Currency.format(payment.amountPaid || 0);

      let dateStr = "—";
      if (payment.paymentDate) {
        dateStr = new Date(payment.paymentDate).toLocaleDateString("en-GH");
      }

      item.innerHTML = `
        <div class="tx-info">
          <div class="tx-icon success">${methodEmoji}</div>
          <div>
            <div style="font-weight:600;font-size:0.9rem;">${patientName}</div>
            <div style="font-size:0.75rem;color:var(--text-tertiary);">
              ${methodLabel} &bull; ${dateStr}
            </div>
          </div>
        </div>
        <div style="font-weight:700;color:var(--success);">+${amountFormatted}</div>
      `;

      container.appendChild(item);
    });
  },

  /**
   * Return an emoji for a given payment method string
   * @param {string} method
   * @returns {string}
   */
  getPaymentMethodEmoji(method) {
    const map = {
      CASH: "💵",
      CARD: "💳",
      CHECK: "📋",
      MOBILE_MONEY: "�",
      BANK_TRANSFER: "🏦",
      INSURANCE_PAYOUT: "🛡️",
      OTHER: "💰",
    };
    return map[method] || "💰";
  },

  /**
   * Open the Record Payment modal for a specific invoice
   * @param {string} invoiceId
   */
  openPaymentModal(invoiceId) {
    const modal = document.getElementById("paymentModal");
    if (!modal) return;

    const invoice = this.invoices.find((inv) => inv.id === invoiceId);
    if (!invoice) {
      // Invoice might not be in current cached list — try to fetch it
      this.pendingPaymentInvoiceId = invoiceId;
      API.get(`/billing/invoices/${invoiceId}`).then(inv => {
        if (inv) {
          const nameEl = document.getElementById("payPatientName");
          const balEl = document.getElementById("payBalanceDue");
          const amtEl = document.getElementById("payAmount");
          if (nameEl) nameEl.value = inv.patientName || 'Unknown';
          if (balEl) balEl.value = Currency.format(inv.balanceDue || 0);
          if (amtEl) amtEl.value = (inv.balanceDue || 0).toFixed(2);
        }
      }).catch(() => {});

      // Reset fields
      const methodEl = document.getElementById("payMethod");
      const notesEl = document.getElementById("payNotes");
      if (methodEl) methodEl.value = "";
      if (notesEl) notesEl.value = "";

      Modal.open("paymentModal");
      return;
    }

    this.pendingPaymentInvoiceId = invoiceId;

    // Pre-fill patient name and balance info
    const nameEl = document.getElementById("payPatientName");
    if (nameEl) nameEl.value = invoice.patientName || 'Unknown';

    const balEl = document.getElementById("payBalanceDue");
    if (balEl) balEl.value = Currency.format(invoice.balanceDue || 0);

    // Pre-fill amount with balance due
    const amountInput = document.getElementById("payAmount");
    if (amountInput) {
      amountInput.value = (invoice.balanceDue || 0).toFixed(2);
    }

    // Reset other fields
    const methodEl = document.getElementById("payMethod");
    const notesEl = document.getElementById("payNotes");
    if (methodEl) methodEl.value = "";
    if (notesEl) notesEl.value = "";

    Modal.open("paymentModal");
  },

  /**
   * Record payment for an invoice
   */
  async recordPayment(e) {
    e.preventDefault();

    if (!this.pendingPaymentInvoiceId) {
      Toast.show("No invoice selected", "error");
      return;
    }

    const amount = parseFloat(document.getElementById("payAmount").value);
    const method = document.getElementById("payMethod").value;
    const notes = document.getElementById("payNotes").value || null;
    const reference = null;

    if (!amount || amount <= 0) {
      Toast.show("Please enter a valid amount", "error");
      return;
    }

    if (!method) {
      Toast.show("Please select a payment method", "error");
      return;
    }

    try {
      const btn = document.getElementById("recordPaymentBtn");
      if (btn) {
        btn.disabled = true;
        btn.textContent = "Processing...";
      }

      await API.post(`/billing/payments/${this.pendingPaymentInvoiceId}/record`, {
        amount: amount,
        method: method,
        referenceNumber: reference,
        notes: notes
      });

      Toast.show("Payment recorded successfully!", "success");
      Modal.close("paymentModal");
      document.getElementById("paymentForm").reset();
      this.pendingPaymentInvoiceId = null;

      await this.loadInvoices(this.currentFilter);
      await this.loadStats();
      await this.loadRecentPayments();
    } catch (err) {
      // Error already displayed by API
    } finally {
      const btn = document.getElementById("recordPaymentBtn");
      if (btn) {
        btn.disabled = false;
        btn.textContent = "Record Payment";
      }
    }
  },

  /**
   * View invoice details in modal
   */
  async viewInvoiceDetail(invoiceId) {
    this.activeInvoiceId = invoiceId;
    let invoice = this.invoices.find((inv) => inv.id === invoiceId);
    
    // If not in cache, fetch from backend
    if (!invoice) {
      try {
        invoice = await API.get(`/billing/invoices/${invoiceId}`);
      } catch (e) {
        Toast.show("Invoice not found", "error");
        return;
      }
    }

    const content = document.getElementById("invoiceDetailContent");
    if (!content) return;

    const statusBadgeClass = this.getStatusBadgeClass(invoice.status);
    const statusLabel = this.getStatusLabel(invoice.status);

    const statusColorMap = {
      DRAFT: '#94a3b8', PENDING: '#ef4444', SENT: '#ef4444',
      PARTIAL: '#f59e0b', PAID: '#22c55e', CANCELLED: '#94a3b8'
    };
    const statusColor = statusColorMap[invoice.status] || '#94a3b8';

    const itemsHtml = (invoice.items || [])
      .map(
        (item, idx) => `
          <tr style="${idx % 2 === 0 ? '' : 'background: rgba(108,99,255,0.02);'}">
            <td style="padding: 14px 16px; font-size: 0.88rem; color: var(--text-primary);">
              <div style="font-weight: 600;">${Utils.escapeHtml(item.description)}</div>
            </td>
            <td style="padding: 14px 16px; font-size: 0.88rem; text-align: center; color: var(--text-secondary);">${item.quantity || 1}</td>
            <td style="padding: 14px 16px; font-size: 0.88rem; text-align: right; color: var(--text-secondary);">${Currency.format(item.unitPrice || 0)}</td>
            <td style="padding: 14px 16px; font-size: 0.88rem; font-weight: 700; text-align: right; color: var(--text-primary);">${Currency.format((item.quantity || 1) * (item.unitPrice || 0))}</td>
          </tr>
        `,
      )
      .join("");

    const displayDate = invoice.createdAt
      ? new Date(invoice.createdAt).toLocaleDateString("en-GH", { year: 'numeric', month: 'long', day: 'numeric' })
      : invoice.issueDate
        ? new Date(invoice.issueDate).toLocaleDateString("en-GH", { year: 'numeric', month: 'long', day: 'numeric' })
        : "—";

    const dueDate = invoice.dueDate
      ? new Date(invoice.dueDate).toLocaleDateString("en-GH", { year: 'numeric', month: 'long', day: 'numeric' })
      : "—";

    const progressPct = invoice.paymentProgress || 0;
    const totalPaid = invoice.totalAmountPaid || 0;

    content.innerHTML = `
      <!-- Header Section -->
      <div style="display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 24px; padding-bottom: 20px; border-bottom: 2px solid rgba(108,99,255,0.1);">
        <div>
          <div style="display: flex; align-items: center; gap: 12px; margin-bottom: 8px;">
            <div style="width: 42px; height: 42px; background: linear-gradient(135deg, var(--primary), var(--primary-hover)); border-radius: 10px; display: flex; align-items: center; justify-content: center; color: white; font-weight: 800; font-size: 1.1rem;">
              <i class="fas fa-file-invoice" style="font-size: 1rem;"></i>
            </div>
            <div>
              <h3 style="margin: 0; font-size: 1.15rem; font-weight: 800; color: var(--text-primary);">${invoice.invoiceNumber || "—"}</h3>
              <div style="font-size: 0.78rem; color: var(--text-tertiary); margin-top: 2px;">Created ${displayDate}</div>
            </div>
          </div>
        </div>
        <div style="text-align: right;">
          <span style="display: inline-flex; align-items: center; gap: 6px; padding: 6px 14px; border-radius: 20px; font-size: 0.78rem; font-weight: 700; text-transform: uppercase; letter-spacing: 0.5px; background: ${statusColor}18; color: ${statusColor}; border: 1px solid ${statusColor}30;">
            <span style="width: 7px; height: 7px; border-radius: 50%; background: ${statusColor};"></span>
            ${statusLabel}
          </span>
        </div>
      </div>

      <!-- Patient & Date Info -->
      <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 20px; margin-bottom: 24px;">
        <div style="background: rgba(108,99,255,0.04); border-radius: 12px; padding: 16px;">
          <div style="font-size: 0.7rem; font-weight: 700; text-transform: uppercase; color: var(--text-tertiary); letter-spacing: 0.8px; margin-bottom: 6px;">Bill To</div>
          <div style="font-size: 1rem; font-weight: 700; color: var(--text-primary);">${Utils.escapeHtml(invoice.patientName)}</div>
          ${invoice.dentistName ? `<div style="font-size: 0.82rem; color: var(--text-secondary); margin-top: 4px;"><i class="fas fa-user-md" style="margin-right: 4px; opacity: 0.6;"></i>${Utils.escapeHtml(invoice.dentistName)}</div>` : ''}
        </div>
        <div style="background: rgba(108,99,255,0.04); border-radius: 12px; padding: 16px;">
          <div style="font-size: 0.7rem; font-weight: 700; text-transform: uppercase; color: var(--text-tertiary); letter-spacing: 0.8px; margin-bottom: 6px;">Due Date</div>
          <div style="font-size: 1rem; font-weight: 700; color: var(--text-primary);">${dueDate}</div>
          ${progressPct > 0 ? `<div style="font-size: 0.82rem; color: var(--text-secondary); margin-top: 4px;"><i class="fas fa-check-circle" style="margin-right: 4px; color: var(--success);"></i>${Currency.format(totalPaid)} paid (${progressPct}%)</div>` : ''}
        </div>
      </div>

      <!-- Items Table -->
      <div style="border-radius: 12px; overflow: hidden; border: 1px solid rgba(0,0,0,0.06); margin-bottom: 24px;">
        <table style="width: 100%; border-collapse: collapse;">
          <thead>
            <tr style="background: linear-gradient(135deg, rgba(108,99,255,0.06), rgba(108,99,255,0.02));">
              <th style="padding: 14px 16px; font-size: 0.72rem; text-align: left; font-weight: 700; text-transform: uppercase; letter-spacing: 0.8px; color: var(--text-secondary);">Description</th>
              <th style="padding: 14px 16px; font-size: 0.72rem; text-align: center; width: 70px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.8px; color: var(--text-secondary);">Qty</th>
              <th style="padding: 14px 16px; font-size: 0.72rem; text-align: right; width: 110px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.8px; color: var(--text-secondary);">Rate</th>
              <th style="padding: 14px 16px; font-size: 0.72rem; text-align: right; width: 110px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.8px; color: var(--text-secondary);">Amount</th>
            </tr>
          </thead>
          <tbody>
            ${itemsHtml}
          </tbody>
        </table>
      </div>

      <!-- Totals Summary -->
      <div style="display: flex; justify-content: flex-end;">
        <div style="width: 320px; background: rgba(108,99,255,0.03); border-radius: 12px; padding: 20px; border: 1px solid rgba(108,99,255,0.08);">
          <div style="display: flex; justify-content: space-between; padding: 8px 0; font-size: 0.9rem; color: var(--text-secondary);">
            <span>Subtotal</span>
            <span style="font-weight: 600; color: var(--text-primary);">${Currency.format(invoice.subTotal || 0)}</span>
          </div>
          ${parseFloat(invoice.discountAmount) > 0 ? `
          <div style="display: flex; justify-content: space-between; padding: 8px 0; font-size: 0.9rem; color: var(--text-secondary);">
            <span>Discount</span>
            <span style="font-weight: 600; color: var(--success);">-${Currency.format(invoice.discountAmount || 0)}</span>
          </div>
          ` : ''}
          <div style="display: flex; justify-content: space-between; padding: 12px 0; margin-top: 8px; border-top: 2px solid rgba(108,99,255,0.15); font-size: 1.1rem;">
            <span style="font-weight: 700; color: var(--text-primary);">Grand Total</span>
            <span style="font-weight: 800; color: var(--primary);">${Currency.format(invoice.grandTotal || 0)}</span>
          </div>
          ${totalPaid > 0 ? `
          <div style="display: flex; justify-content: space-between; padding: 6px 0; font-size: 0.88rem; color: var(--text-secondary);">
            <span>Amount Paid</span>
            <span style="font-weight: 600; color: var(--success);">${Currency.format(totalPaid)}</span>
          </div>
          ` : ''}
          <div style="display: flex; justify-content: space-between; padding: 10px 14px; margin-top: 8px; border-radius: 8px; font-size: 1rem; background: ${parseFloat(invoice.balanceDue) > 0 ? 'rgba(239,68,68,0.08)' : 'rgba(34,197,94,0.08)'}; color: ${parseFloat(invoice.balanceDue) > 0 ? 'var(--danger)' : 'var(--success)'};">
            <span style="font-weight: 700;">Balance Due</span>
            <span style="font-weight: 800;">${Currency.format(invoice.balanceDue || 0)}</span>
          </div>
        </div>
      </div>

      ${invoice.billingNotes ? `
      <div style="margin-top: 20px; padding: 16px; background: rgba(108,99,255,0.03); border-radius: 12px; border-left: 3px solid var(--primary);">
        <div style="font-size: 0.72rem; font-weight: 700; text-transform: uppercase; color: var(--text-tertiary); letter-spacing: 0.8px; margin-bottom: 6px;">Notes</div>
        <div style="font-size: 0.88rem; color: var(--text-secondary); line-height: 1.6;">${Utils.escapeHtml(invoice.billingNotes)}</div>
      </div>
      ` : ''}

      <!-- Payment History Section -->
      ${invoice.payments && invoice.payments.filter(p => p.status === 'COMPLETED').length > 0 ? `
      <div style="margin-top: 24px;">
        <h4 style="font-size: 0.8rem; font-weight: 700; text-transform: uppercase; color: var(--text-tertiary); letter-spacing: 0.8px; margin-bottom: 12px; display: flex; align-items: center; gap: 6px;">
          <i class="fas fa-history" style="color: var(--primary);"></i> Payment History
        </h4>
        <div style="border-radius: 12px; overflow: hidden; border: 1px solid rgba(0,0,0,0.06);">
          <table style="width: 100%; border-collapse: collapse; font-size: 0.85rem;">
            <thead>
              <tr style="background: rgba(0,0,0,0.02); border-bottom: 1px solid rgba(0,0,0,0.06);">
                <th style="padding: 10px 12px; text-align: left; color: var(--text-secondary); font-weight: 600;">Date</th>
                <th style="padding: 10px 12px; text-align: left; color: var(--text-secondary); font-weight: 600;">Method</th>
                <th style="padding: 10px 12px; text-align: left; color: var(--text-secondary); font-weight: 600;">Reference</th>
                <th style="padding: 10px 12px; text-align: right; color: var(--text-secondary); font-weight: 600;">Amount</th>
              </tr>
            </thead>
            <tbody>
              ${invoice.payments
                .filter(p => p.status === 'COMPLETED')
                .map((p, idx) => {
                  const pDate = p.paymentDate ? new Date(p.paymentDate).toLocaleDateString("en-GH", { year: 'numeric', month: 'short', day: 'numeric' }) : "—";
                  const pMethod = p.paymentMethod ? p.paymentMethod.replace(/_/g, " ") : "—";
                  return `
                    <tr style="${idx % 2 === 0 ? '' : 'background: rgba(0,0,0,0.01);'} border-bottom: 1px solid rgba(0,0,0,0.04);">
                      <td style="padding: 10px 12px; color: var(--text-primary);">${pDate}</td>
                      <td style="padding: 10px 12px; color: var(--text-secondary); font-weight: 500;">${pMethod}</td>
                      <td style="padding: 10px 12px; color: var(--text-tertiary); font-family: monospace;">${p.referenceNumber || "—"}</td>
                      <td style="padding: 10px 12px; text-align: right; color: var(--success); font-weight: 700;">${Currency.format(p.amountPaid || 0)}</td>
                    </tr>
                  `;
                }).join('')}
            </tbody>
          </table>
        </div>
      </div>
      ` : ''}
    `;

    Modal.open("invoiceDetailModal");
  },

  /**
   * Print invoice PDF
   */
  async printInvoice(invoiceId) {
    if (!invoiceId) invoiceId = this.activeInvoiceId;
    if (!invoiceId) return;

    // Get the invoice data
    let invoice = this.invoices.find(inv => inv.id === invoiceId);
    if (!invoice) {
      try {
        invoice = await API.get(`/billing/invoices/${invoiceId}`);
      } catch (err) {
        Toast.show('Invoice not found', 'error');
        return;
      }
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
  },

  /**
   * Edit an invoice
   */
  async editInvoice(invoiceId) {
    window.location.href = `/invoice-edit.html?id=${invoiceId}`;
  },

  /**
   * Delete a draft invoice
   */
  async deleteInvoice(invoiceId) {
    if (!confirm("Are you sure you want to delete this draft invoice?")) return;

    try {
      await API.delete(`/billing/invoices/${invoiceId}`);
      Toast.show("Invoice deleted successfully", "success");
      await this.loadInvoices(this.currentFilter);
      await this.loadStats();
    } catch (err) {
      // Error already displayed by API
    }
  },

  /**
   * Approve a draft invoice
   */
  async approveInvoice(invoiceId) {
    try {
      await API.put(`/billing/invoices/${invoiceId}`, { status: "SENT" });
      Toast.show("Invoice approved and sent!", "success");
      await this.loadInvoices(this.currentFilter);
      await this.loadStats();
    } catch (err) {
      // Error already displayed by API
    }
  },

  async loadReadyToBill() {
    try {
      const appointments = await API.get('/appointments/ready-to-bill');
      const tbody = document.getElementById('readyToBillBody');
      if (!tbody) return;

      if (!appointments || appointments.length === 0) {
        tbody.innerHTML = `
          <tr>
            <td colspan="5" style="text-align:center;padding:40px;color:var(--text-tertiary);">
              No completed appointments awaiting invoice.
            </td>
          </tr>
        `;
        return;
      }

      tbody.innerHTML = appointments.map(appt => {
        const displayTime = appt.startTime 
          ? new Date(appt.startTime).toLocaleString('en-GH', { dateStyle: 'medium', timeStyle: 'short' })
          : '—';
        return `
          <tr>
            <td><strong>${Utils.escapeHtml(appt.patientName)}</strong></td>
            <td>${Utils.escapeHtml(appt.dentistName || '—')}</td>
            <td>${displayTime}</td>
            <td>${Utils.escapeHtml(appt.reason || '—')}</td>
            <td style="text-align: right">
              <button class="btn btn-primary btn-sm" onclick="window.location.href='/invoice-create.html?appointmentId=${appt.id}&patientId=${appt.patientId}'">
                <i class="fas fa-file-invoice"></i> Create Invoice
              </button>
            </td>
          </tr>
        `;
      }).join('');
    } catch (error) {
      console.error('Error loading ready to bill:', error);
    }
  },

  /**
   * Attach event listeners
   */
  attachEventListeners() {
    // Tab switching
    document.querySelectorAll(".tab-btn").forEach((btn) => {
      btn.addEventListener("click", async (e) => {
        document
          .querySelectorAll(".tab-btn")
          .forEach((b) => b.classList.remove("active"));
        btn.classList.add("active");

        const tab = btn.dataset.tab;
        const invoiceSection = document.getElementById("invoiceSection");
        const readyToBillSection = document.getElementById("readyToBillSection");

        if (tab === "readyToBill") {
          if (invoiceSection) invoiceSection.style.display = "none";
          if (readyToBillSection) readyToBillSection.style.display = "block";
          await this.loadReadyToBill();
        } else {
          if (readyToBillSection) readyToBillSection.style.display = "none";
          if (invoiceSection) invoiceSection.style.display = "block";

          if (tab === "invoices") {
            this.currentFilter = null;
            await this.loadInvoices(null);
          } else if (tab === "unpaid") {
            this.currentFilter = "UNPAID";
            await this.loadInvoices("UNPAID");
          } else if (tab === "claims") {
            this.currentFilter = "CLAIMS";
            await this.loadInvoices("SENT");
          }
        }
      });
    });

    // Close dropdown menus when clicking outside
    document.addEventListener("click", (e) => {
      if (!e.target.closest(".dropdown-toggle")) {
        document.querySelectorAll(".dropdown-menu").forEach((m) => {
          m.style.display = "none";
        });
      }
    });
  },

  /**
   * Connect to WebSocket for real-time updates
   */
  connectWebSocket() {
    if (typeof SockJS !== 'undefined' && typeof Stomp !== 'undefined') {
      const socket = new SockJS('/ws');
      const stompClient = Stomp.over(socket);
      stompClient.debug = null;

      stompClient.connect({}, (frame) => {
        console.log('Connected to Billing WebSocket');

        stompClient.subscribe('/topic/billing', (message) => {
          this.loadInvoices(this.currentFilter);
          this.loadStats();
          this.loadRecentPayments();
        });
      }, (error) => {
        console.log("WebSocket Disconnected. Reconnecting in 5s...");
        setTimeout(() => this.connectWebSocket(), 5000);
      });
    }
  }
};

// Initialize on page load
document.addEventListener("DOMContentLoaded", () => {
  billing.init();
});

// Expose to global scope
window.billing = billing;