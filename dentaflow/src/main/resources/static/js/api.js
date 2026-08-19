/**
 * DentaFlow — API Client
 * Centralized fetch wrapper with JWT authentication and error handling.
 */
const API = (() => {
  const BASE = "/api";
  const TOKEN_KEY = "dentaflow_jwt";

  function getToken() {
    return localStorage.getItem(TOKEN_KEY);
  }

  function setToken(token) {
    localStorage.setItem(TOKEN_KEY, token);
  }

    async function request(endpoint, options = {}) {
    // Guard against literal null/undefined path variables or query parameters
    if (endpoint.includes("/null") || endpoint.includes("/undefined") || endpoint.includes("=null") || endpoint.includes("=undefined")) {
      console.warn("API request blocked due to invalid null/undefined parameters:", endpoint);
      return Promise.reject(new Error("Invalid ID parameter provided."));
    }

    const url = `${BASE}${endpoint}`;
    const headers = {
      "Content-Type": "application/json",
      "Cache-Control": "no-cache",
      "Pragma": "no-cache",
      ...(getToken() ? { Authorization: `Bearer ${getToken()}` } : {}),
      ...options.headers,
    };

    try {
      const fetchOpts = { cache: 'no-store', ...options, headers };
      const res = await fetch(url, fetchOpts);

      if (res.status === 401) {
        localStorage.removeItem(TOKEN_KEY);
        window.location.href = "/login.html";
        return null;
      }

      const contentType = res.headers.get("content-type") || "";
      const responseBody = contentType.includes("application/json")
        ? await res.json()
        : await res.text();

      if (res.status === 403) {
        const message =
          typeof responseBody === "object" && responseBody !== null
            ? responseBody.message ||
              responseBody.error ||
              "Insufficient permissions for this action."
            : "Insufficient permissions for this action.";
        Toast.show(message, "error");
        throw new Error(message);
      }

      if (!res.ok) {
        let message = "Something went wrong";

        if (typeof responseBody === "object" && responseBody !== null) {
          if (
            responseBody.fieldErrors &&
            typeof responseBody.fieldErrors === "object"
          ) {
            const firstFieldError = Object.values(responseBody.fieldErrors)[0];
            message =
              firstFieldError ||
              responseBody.message ||
              responseBody.error ||
              message;
          } else {
            message = responseBody.message || responseBody.error || message;
          }
        } else if (typeof responseBody === "string" && responseBody.trim()) {
          message = responseBody.trim();
        }

        if (!options.silent) {
          Toast.show(message, "error");
        }
        throw new Error(message);
      }

      if (typeof responseBody === "object" && responseBody !== null) {
        if (responseBody.success === false) {
          const message =
            responseBody.message ||
            responseBody.error ||
            "Something went wrong";
          if (!options.silent) {
            Toast.show(message, "error");
          }
          throw new Error(message);
        }

        return responseBody.data !== undefined
          ? responseBody.data
          : responseBody;
      }

      return responseBody;
    } catch (err) {
      if (err.message !== "Failed to fetch") {
        if (!options.silent) {
          console.error(`API Error [${endpoint}]:`, err);
        }
      } else {
        if (!options.silent) {
          Toast.show("Network error. Please check your connection.", "error");
        }
      }
      throw err;
    }
  }

  return {
    get: (endpoint, opts = {}) => request(endpoint, { method: "GET", ...opts }),
    post: (endpoint, body, opts = {}) =>
      request(endpoint, { method: "POST", body: JSON.stringify(body), ...opts }),
    put: (endpoint, body, opts = {}) =>
      request(endpoint, {
        method: "PUT",
        body: body ? JSON.stringify(body) : undefined,
        ...opts
      }),
    delete: (endpoint, opts = {}) => request(endpoint, { method: "DELETE", ...opts }),
    upload: async (endpoint, formData) => {
      const res = await fetch(`${BASE}${endpoint}`, {
        method: "POST",
        headers: {
          ...(getToken() ? { Authorization: `Bearer ${getToken()}` } : {}),
        },
        body: formData,
      });
      return res.json();
    },
    downloadBlob: async (endpoint, filename) => {
      Toast.show("Downloading...", "info");
      const res = await fetch(`${BASE}${endpoint}`, {
        headers: {
          ...(getToken() ? { Authorization: `Bearer ${getToken()}` } : {}),
        }
      });
      if (!res.ok) {
        try {
           const errData = await res.json();
           Toast.show(errData.message || "Failed to download file", "error");
        } catch(e) {
           Toast.show("Failed to download file.", "error");
        }
        throw new Error("Download failed");
      }
      const blob = await res.blob();
      const objectUrl = window.URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.style.display = "none";
      a.href = objectUrl;
      a.download = filename;
      document.body.appendChild(a);
      a.click();
      window.URL.revokeObjectURL(objectUrl);
      document.body.removeChild(a);
      Toast.show("Download complete.", "success");
    },
    billing: {
      // Invoices
      getInvoices: (status, patientId) => {
        let url = "/billing/invoices";
        const params = new URLSearchParams();
        if (status) params.append("status", status);
        if (patientId) params.append("patientId", patientId);
        if (params.toString()) url += "?" + params.toString();
        return request(url);
      },
      getInvoice: (id) => request(`/billing/invoices/${id}`),

      updateInvoice: (id, data) =>
        request(`/billing/invoices/${id}`, {
          method: "PUT",
          body: JSON.stringify(data),
        }),
      deleteInvoice: (id) =>
        request(`/billing/invoices/${id}`, { method: "DELETE" }),
      getInvoicesByPatient: (patientId) =>
        request(`/billing/invoices/patient/${patientId}`),
      getUnpaidInvoices: (beforeDate) => {
        let url = "/billing/invoices/unpaid";
        if (beforeDate) url += `?beforeDate=${beforeDate}`;
        return request(url);
      },
      getStats: () => request("/billing/invoices/stats"),
      downloadPDF: (id) => request(`/billing/invoices/${id}/pdf`),

      // Payments
      recordPayment: (invoiceId, data) =>
        request(`/billing/payments/${invoiceId}/record`, {
          method: "POST",
          body: JSON.stringify(data),
        }),
      processPayment: (invoiceId, amount, method, refStr) => {
        const url =
          `/billing/payments/register?invoiceId=${invoiceId}&amount=${amount}&method=${method}` +
          (refStr ? `&referenceNumber=${refStr}` : "");
        return request(url, { method: "POST" });
      },
      getPaymentsByInvoice: (invoiceId) =>
        request(`/billing/payments/${invoiceId}`),
      getRecentPayments: (limit = 10) =>
        request(`/billing/payments/recent?limit=${limit}`),
      confirmPayment: (paymentId) =>
        request(`/billing/payments/${paymentId}/confirm`, { method: "PUT" }),
    },
    inventory: {
      // Items
      getItems: (category, search) => {
        let url = "/inventory/items";
        const params = new URLSearchParams();
        if (category) params.append("category", category);
        if (search) params.append("search", search);
        if (params.toString()) url += "?" + params.toString();
        return request(url);
      },
      getItem: (id) => request(`/inventory/items/${id}`),
      createItem: (data) =>
        request("/inventory/items", {
          method: "POST",
          body: JSON.stringify(data),
        }),
      updateItem: (id, data) =>
        request(`/inventory/items/${id}`, {
          method: "PUT",
          body: JSON.stringify(data),
        }),
      deleteItem: (id) =>
        request(`/inventory/items/${id}`, { method: "DELETE" }),
      adjustStock: (id, qty, reason, notes) => {
        let url = `/inventory/items/${id}/adjust?quantity=${qty}&reason=${reason || "AUDIT_CORRECTION"}`;
        if (notes) url += `&notes=${encodeURIComponent(notes)}`;
        return request(url, { method: "PUT" });
      },
      getStats: () => request("/inventory/stats"),
      getItemBatches: (id) => request(`/inventory/items/${id}/batches`),

      // Batches
      getExpiringBatches: (days = 30) =>
        request(`/inventory/batches/expiring?daysThreshold=${days}`),

      // Lookups
      getSuppliers: () => request("/inventory/suppliers"),

      getUnitsOfMeasure: () => request("/inventory/units-of-measure"),
    },
    analytics: {
      getDashboardKpi: (dateRange = "LAST_30_DAYS") =>
        request(`/analytics/dashboard/kpi?dateRange=${dateRange}`),
    },
    ai: {
      analyzeClinicalNote: (text) =>
        request("/ai/clinical/analyze-note", {
          method: "POST",
          body: JSON.stringify(text),
        }),
      predictStockouts: () => request("/ai/inventory/predict-stockouts"),
      suggestSlots: (priority) =>
        request(`/ai/scheduling/suggest-slots?priority=${priority}`),
      chat: (message, context = {}) =>
        request("/ai/copilot/chat", {
          method: "POST",
          body: JSON.stringify({ message, context }),
        }),
    },
    appointments: {
      getAppointments: (params = {}) => {
        const query = new URLSearchParams(params).toString();
        return request(`/appointments${query ? "?" + query : ""}`);
      },
      getReadyToBill: (timestamp) => request(`/appointments/ready-to-bill${timestamp ? "?_t=" + timestamp : ""}`),
      getMyTodayAppointments: () => request("/appointments/my-today"),
    },
    staff: {
      getDentists: () => request("/admin/staff/dentists"),
    },
    notifications: {
      getMine: () => request("/notifications/mine"),
      markRead: (id) => request(`/notifications/${id}/read`, { method: "PUT" }),
      markAllRead: () =>
        request("/notifications/mine/read-all", { method: "PUT" }),
    },

    suppliers: {
      getAll: () => request("/inventory/suppliers"),
      create: (data) =>
        request("/inventory/suppliers", {
          method: "POST",
          body: JSON.stringify(data),
        }),
    },
    setToken,
    getToken,
  };
})();

/**
 * Toast Notification System
 */
const Toast = (() => {
  let container;

  function init() {
    container = document.createElement("div");
    container.className = "toast-container";
    document.body.appendChild(container);
  }

  function show(message, type = "success", duration = 3500) {
    if (!container) init();
    const toast = document.createElement("div");
    toast.className = `toast ${type}`;
    toast.textContent = message;
    container.appendChild(toast);
    setTimeout(() => {
      toast.style.opacity = "0";
      toast.style.transform = "translateX(120%)";
      setTimeout(() => toast.remove(), 300);
    }, duration);
  }

  return { show };
})();

/**
 * Modal overlay helper — toggles .show on .modal-overlay elements.
 */
const Modal = (() => {
  function open(id) {
    const el = document.getElementById(id);
    if (!el) return;
    el.classList.add("show");
    document.body.style.overflow = "hidden";
  }

  function close(id) {
    const el = document.getElementById(id);
    if (el) el.classList.remove("show");
    if (!document.querySelector(".modal-overlay.show")) {
      document.body.style.overflow = "";
    }
  }

  document.addEventListener("click", (e) => {
    if (
      e.target.classList.contains("modal-overlay") &&
      e.target.classList.contains("show")
    ) {
      close(e.target.id);
    }
  });

  document.addEventListener("keydown", (e) => {
    if (e.key !== "Escape") return;
    document.querySelectorAll(".modal-overlay.show").forEach((overlay) => {
      close(overlay.id);
    });
  });

  return { open, close };
})();

/**
 * Utility Helpers
 */
const Utils = {
  formatDate(dateStr) {
    if (!dateStr) return "—";
    return new Date(dateStr).toLocaleDateString("en-US", {
      month: "short",
      day: "numeric",
      year: "numeric",
    });
  },
  formatTime(dateStr) {
    if (!dateStr) return "—";
    return new Date(dateStr).toLocaleTimeString("en-US", {
      hour: "2-digit",
      minute: "2-digit",
    });
  },
  formatDateTime(dateStr) {
    if (!dateStr) return "—";
    return `${Utils.formatDate(dateStr)} ${Utils.formatTime(dateStr)}`;
  },
  getInitials(name) {
    if (!name) return "?";
    return name
      .split(" ")
      .map((w) => w[0])
      .join("")
      .toUpperCase()
      .slice(0, 2);
  },
  insuranceBadge(status) {
    const map = {
      VALID: "success",
      EXPIRING_SOON: "warning",
      EXPIRED: "danger",
      NONE: "neutral",
    };
    return `<span class="badge badge-${map[status] || "neutral"}">${status || "None"}</span>`;
  },
  statusBadge(status) {
    const map = {
      SCHEDULED: "neutral",      // Grey - Pending
      CONFIRMED: "info",        // Blue - Confirmed
      IN_PROGRESS: "success",   // Green - In Progress
      COMPLETED: "info",        // Blue - Completed
      CANCELLED: "danger",      // Red - Cancelled
      NO_SHOW: "danger",        // Red - No Show
    };

    const labelMap = {
      SCHEDULED: "Scheduled",
      CONFIRMED: "Confirmed",
      IN_PROGRESS: "In Treatment",
      COMPLETED: "Completed",
      CANCELLED: "Cancelled",
      NO_SHOW: "No Show",
    };

    return `<span class="badge badge-${map[status] || "neutral"}">${labelMap[status] || status}</span>`;
  },
  priorityBadge(priority) {
    const map = {
      URGENT: "danger",
      FOLLOW_UP: "warning",
      ROUTINE: "neutral",
      EMERGENCY: "danger",
    };
    return `<span class="badge badge-${map[priority] || "neutral"}">${priority}</span>`;
  },
  debounce(fn, delay = 300) {
    let timer;
    return (...args) => {
      clearTimeout(timer);
      timer = setTimeout(() => fn(...args), delay);
    };
  },
  escapeHtml(str) {
    const div = document.createElement("div");
    div.textContent = str || "";
    return div.innerHTML;
  },
  formatClinicalNote(text) {
    if (!text) return "No notes written.";
    // Don't escape HTML - the notes are saved as HTML from contenteditable div
    // Just format the headers with proper styling
    return text.replace(/^([^:\n\r]{2,50}):/gm, (match, header) => {
        return `<div style="margin-top: 14px; margin-bottom: 4px; font-weight: 700; color: #2563eb; font-size: 0.95rem; border-bottom: 1px solid rgba(0,0,0,0.03); display: inline-block; padding-right: 10px;">${header}:</div>`;
    });
  },
};
