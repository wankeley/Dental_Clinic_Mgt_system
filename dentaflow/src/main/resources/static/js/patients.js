/**
 * DentaFlow — Patient Page Logic
 * Handles search, table rendering, pagination, CRUD operations, and CSV import.
 */
const PatientPage = (() => {
            let currentPage = 0;
            const pageSize = 20;

            document.addEventListener("DOMContentLoaded", () => {
                loadPatients();
                if (new URLSearchParams(window.location.search).get("action") === "new") {
                    setTimeout(() => Modal.open("addPatientModal"), 200);
                }
                const searchInput = document.getElementById("patientSearchInput");
                if (searchInput) {
                    searchInput.addEventListener(
                        "input",
                        Utils.debounce((e) => {
                            currentPage = 0;
                            loadPatients(e.target.value);
                        }, 400),
                    );
                }

                // Date filter listeners
                const dateFromInput = document.getElementById("patientDateFrom");
                const dateToInput = document.getElementById("patientDateTo");
                if (dateFromInput) {
                    dateFromInput.addEventListener("change", () => {
                        currentPage = 0;
                        loadPatients();
                    });
                }
                if (dateToInput) {
                    dateToInput.addEventListener("change", () => {
                        currentPage = 0;
                        loadPatients();
                    });
                }

                applyPatientActionVisibility();

                // Set max date for date of birth input to today
                const dobInput = document.getElementById("pDob");
                if (dobInput) {
                    const today = new Date().toISOString().split("T")[0];
                    dobInput.setAttribute("max", today);
                }
            });

            async function loadPatients(keyword = "") {
                try {
                    const dateFrom = document.getElementById("patientDateFrom") ?.value || "";
                    const dateTo = document.getElementById("patientDateTo") ?.value || "";

                    let params =
                        `?page=${currentPage}&size=${pageSize}&sort=updatedAt,desc` +
                        (keyword ? `&keyword=${encodeURIComponent(keyword)}` : "");

                    if (dateFrom) params += `&registeredFrom=${dateFrom}`;
                    if (dateTo) params += `&registeredTo=${dateTo}`;

                    const pagedData = await API.get(`/patients${params}`);
                    renderTable(pagedData.content || []);
                    renderPagination(pagedData);
                } catch (err) {
                    // Fallback: render demo data if API is not running
                    renderDemoData();
                }
            }

            function canEditPatients() {
                return !!(
                    window.authService &&
                    typeof window.authService.hasPermission === "function" &&
                    window.authService.hasPermission("PATIENT_EDIT")
                );
            }

            function applyPatientActionVisibility() {
                const canEdit = canEditPatients();

                const addPatientButtons = Array.from(
                    document.querySelectorAll("button"),
                ).filter(
                    (btn) =>
                    btn.textContent.includes("Add Patient") ||
                    btn.textContent.includes("Save Patient") ||
                    btn.textContent.includes("Import CSV"),
                );

                addPatientButtons.forEach((btn) => {
                    btn.style.display = canEdit ? "" : "none";
                });

                const importInput = document.getElementById("csvImportInput");
                if (importInput) {
                    importInput.style.display = "none"; // Always hidden, triggered programmatically
                }

                const addPatientModal = document.getElementById("addPatientModal");
                if (addPatientModal) {
                    addPatientModal.style.display = canEdit ? "" : "none";
                }

                const csvImportModal = document.getElementById("csvImportModal");
                if (csvImportModal) {
                    csvImportModal.style.display = canEdit ? "" : "none";
                }
            }

            function renderTable(patients) {
                const tbody = document.getElementById("patientTableBody");
                const canEdit = canEditPatients();

                if (!patients.length) {
                    tbody.innerHTML = `<tr><td colspan="7"><div class="empty-state"><div class="empty-state__icon"><i class="fa-solid fa-users"></i></div><div class="empty-state__title">No patients found</div><div class="empty-state__desc">${canEdit ? "Try adjusting your search or add a new patient." : "Try adjusting your search to find an existing patient."}</div></div></td></tr>`;
                    return;
                }

                tbody.innerHTML = patients
                    .map(
                        (p) => `
            <tr>
                <td>
                    <div class="user-cell">
                        <div class="user-cell__avatar">${Utils.getInitials(p.firstName + " " + p.lastName)}</div>
                        <div class="user-cell__info">
                            <span class="user-cell__name">${Utils.escapeHtml(p.firstName)} ${Utils.escapeHtml(p.lastName)}${p.medicalAlert ? ` <span class="badge badge-danger" style="font-size:0.68rem;padding:2px 6px;vertical-align:middle;" title="${Utils.escapeHtml(p.medicalAlert)}"><i class="fa-solid fa-triangle-exclamation"></i> Alert</span>` : ""}</span>
                            <span class="user-cell__email">${Utils.escapeHtml(p.email || "—")}</span>
                        </div>
                    </div>
                </td>
                <td>${p.mrn ? `<span style="background:#eff6ff;color:#1d4ed8;padding:2px 8px;border-radius:4px;font-size:0.75rem;font-weight:600;font-family:monospace;">${Utils.escapeHtml(p.mrn)}</span>` : '<span style="color:var(--text-tertiary)">—</span>'}</td>
                <td>${p.age || "—"}</td>
                <td>${Utils.escapeHtml(p.phone || "—")}</td>
                <td>${Utils.insuranceBadge(p.insuranceStatus)}</td>
                <td>${p.nextAppointmentDate ? Utils.formatDateTime(p.nextAppointmentDate) : '<span style="color:var(--text-tertiary)">None scheduled</span>'}</td>
                <td>
                    <div style="display:flex;gap:4px;">
                        <a href="/patient-detail.html?id=${p.id}" class="btn btn-primary btn-sm" style="padding: 6px 12px; font-size: 0.85rem;">
                            View Details
                        </a>
                        ${
                          canEdit
                            ? `
                        <button class="btn btn-ghost btn-sm btn-icon" onclick="PatientPage.deletePatient('${p.id}')" title="Delete">
                            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="3 6 5 6 21 6"/><path d="M19 6v14a2 2 0 01-2 2H7a2 2 0 01-2-2V6m3 0V4a2 2 0 012-2h4a2 2 0 012 2v2"/></svg>
                        </button>
                        `
                            : ""
                        }
                    </div>
                </td>
            </tr>
        `,
      )
      .join("");
  }

  function renderPagination(pagedData) {
    const info = document.getElementById("paginationInfo");
    const controls = document.getElementById("paginationControls");
    const total = pagedData.totalElements || 0;
    const pages = pagedData.totalPages || 1;

    info.textContent = `Showing ${Math.min(currentPage * pageSize + 1, total)}-${Math.min((currentPage + 1) * pageSize, total)} of ${total} patients`;

    let html = "";
    for (let i = 0; i < pages && i < 7; i++) {
      html += `<button class="pagination__btn ${i === currentPage ? "active" : ""}" onclick="PatientPage.goToPage(${i})">${i + 1}</button>`;
    }
    controls.innerHTML = html;
  }

  function goToPage(page) {
    currentPage = page;
    const keyword = document.getElementById("patientSearchInput")?.value || "";
    loadPatients(keyword);
  }

  async function createPatient(e) {
    e.preventDefault();

    if (!canEditPatients()) {
      Toast.show("You do not have permission to register patients.", "error");
      return;
    }

    const body = {
      firstName: document.getElementById("pFirstName").value,
      lastName: document.getElementById("pLastName").value,
      dateOfBirth: document.getElementById("pDob").value || null,
      gender: document.getElementById("pGender").value || null,
      phone: document.getElementById("pPhone").value,
      email: document.getElementById("pEmail").value || null,
      address: document.getElementById("pAddress").value || null,
      nationality: document.getElementById("pNationality").value || null,
      occupation: document.getElementById("pOccupation").value || null,
      emergencyContact: document.getElementById("pEmergencyContact").value || null,
      referralSource: document.getElementById("pReferralSource").value || null,
    };

    try {
      await API.post("/patients", body);
      Toast.show("Patient registered successfully!", "success");
      Modal.close("addPatientModal");
      document.getElementById("addPatientForm").reset();
      loadPatients();
    } catch (err) {
      // Error already shown by API layer
    }
  }

  async function deletePatient(id) {
    if (!canEditPatients()) {
      Toast.show("You do not have permission to archive patients.", "error");
      return;
    }

    if (!confirm("Are you sure you want to archive this patient?")) return;
    try {
      await API.delete(`/patients/${id}`);
      Toast.show("Patient archived successfully", "success");
      loadPatients();
    } catch (err) {}
  }

  let pendingCsvFile = null;

  function handleCsvFile(input) {
    if (!input.files[0]) return;
    selectFile(input.files[0]);
  }

  function handleDrop(event) {
    const file = event.dataTransfer?.files?.[0];
    if (!file) return;
    if (!file.name.toLowerCase().endsWith('.csv')) {
      Toast.show("Please drop a .csv file", "error");
      return;
    }
    selectFile(file);
  }

  function selectFile(file) {
    pendingCsvFile = file;
    const nameEl = document.getElementById("csvFileName");
    const uploadBtn = document.getElementById("csvUploadBtn");
    if (nameEl) {
      nameEl.textContent = `\u2705 Selected: ${file.name} (${(file.size / 1024).toFixed(1)} KB)`;
      nameEl.style.display = "block";
    }
    if (uploadBtn) {
      uploadBtn.disabled = false;
      uploadBtn.style.opacity = "1";
    }
  }

  async function startCsvImport() {
    if (!canEditPatients()) {
      Toast.show("You do not have permission to import patients.", "error");
      return;
    }

    if (!pendingCsvFile) {
      Toast.show("Please select a CSV file first.", "error");
      return;
    }

    const uploadBtn = document.getElementById("csvUploadBtn");
    if (uploadBtn) {
      uploadBtn.disabled = true;
      uploadBtn.innerHTML = '<i class="fa-solid fa-spinner fa-spin" style="margin-right:6px;"></i> Importing...';
    }

    const formData = new FormData();
    formData.append("file", pendingCsvFile);

    try {
      const raw = await API.upload("/patients/import", formData);

      // The API returns { success, message, data: { totalRows, successCount, errorCount, errors } }
      const result = raw.data || raw;

      Modal.close("csvImportModal");
      resetCsvModal();
      showImportResults(result);

      if (result.successCount > 0) {
        loadPatients();
      }
    } catch (err) {
      Toast.show("CSV import failed. Please check the file format.", "error");
    } finally {
      if (uploadBtn) {
        uploadBtn.disabled = false;
        uploadBtn.innerHTML = '<i class="fa-solid fa-upload" style="margin-right:6px;"></i> Upload & Import';
      }
    }
  }

  function resetCsvModal() {
    pendingCsvFile = null;
    const nameEl = document.getElementById("csvFileName");
    const uploadBtn = document.getElementById("csvUploadBtn");
    const fileInput = document.getElementById("csvImportInput");
    if (nameEl) { nameEl.style.display = "none"; nameEl.textContent = ""; }
    if (uploadBtn) { uploadBtn.disabled = true; uploadBtn.style.opacity = "0.5"; }
    if (fileInput) { fileInput.value = ""; }
  }

  function showImportResults(result) {
    const body = document.getElementById("csvResultsBody");
    const title = document.getElementById("csvResultsTitle");
    if (!body || !title) return;

    const success = result.successCount || 0;
    const errors = result.errorCount || 0;
    const total = result.totalRows || 0;
    const errorList = result.errors || [];

    const hasErrors = errors > 0;
    const allFailed = success === 0 && errors > 0;

    title.textContent = allFailed ? "Import Failed" : (hasErrors ? "Import Completed with Warnings" : "Import Successful");

    let html = '';

    // Summary cards
    html += `<div style="display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; margin-bottom: 20px;">`;
    html += `<div style="background: #f0f9ff; border: 1px solid #bae6fd; border-radius: 10px; padding: 14px; text-align: center;">
                <div style="font-size: 1.5rem; font-weight: 800; color: #0284c7;">${total}</div>
                <div style="font-size: 0.75rem; color: #0369a1; font-weight: 600; text-transform: uppercase;">Total Rows</div>
             </div>`;
    html += `<div style="background: #f0fdf4; border: 1px solid #bbf7d0; border-radius: 10px; padding: 14px; text-align: center;">
                <div style="font-size: 1.5rem; font-weight: 800; color: #16a34a;">${success}</div>
                <div style="font-size: 0.75rem; color: #15803d; font-weight: 600; text-transform: uppercase;">Imported</div>
             </div>`;
    html += `<div style="background: ${errors > 0 ? '#fef2f2' : '#f9fafb'}; border: 1px solid ${errors > 0 ? '#fecaca' : '#e5e7eb'}; border-radius: 10px; padding: 14px; text-align: center;">
                <div style="font-size: 1.5rem; font-weight: 800; color: ${errors > 0 ? '#dc2626' : '#9ca3af'};">${errors}</div>
                <div style="font-size: 0.75rem; color: ${errors > 0 ? '#b91c1c' : '#6b7280'}; font-weight: 600; text-transform: uppercase;">Errors</div>
             </div>`;
    html += `</div>`;

    // Success message
    if (success > 0) {
      html += `<div style="background: linear-gradient(135deg, #f0fdf4, #ecfdf5); border: 1px solid #bbf7d0; border-radius: 10px; padding: 14px 16px; margin-bottom: 16px; display: flex; align-items: center; gap: 10px;">
                  <i class="fa-solid fa-circle-check" style="color: #16a34a; font-size: 1.1rem;"></i>
                  <span style="font-size: 0.85rem; color: #15803d; font-weight: 500;">${success} patient${success !== 1 ? 's' : ''} imported successfully.</span>
               </div>`;
    }

    // Error details
    if (hasErrors && errorList.length > 0) {
      html += `<div style="margin-bottom: 8px;">
                  <h4 style="font-size: 0.85rem; font-weight: 700; color: #b91c1c; margin-bottom: 10px;">
                      <i class="fa-solid fa-triangle-exclamation" style="margin-right: 6px;"></i>
                      Error Details (${errorList.length} issue${errorList.length !== 1 ? 's' : ''})
                  </h4>
                  <div style="background: #fef2f2; border: 1px solid #fecaca; border-radius: 10px; overflow: hidden;">`;

      errorList.forEach((err, idx) => {
        html += `<div style="padding: 10px 14px; font-size: 0.8rem; border-bottom: 1px solid #fee2e2; display: flex; align-items: flex-start; gap: 10px; ${idx % 2 === 0 ? '' : 'background: #fff5f5;'}">
                    <span style="background: #dc2626; color: #fff; border-radius: 4px; padding: 2px 8px; font-size: 0.7rem; font-weight: 700; white-space: nowrap; flex-shrink: 0;">Row ${err.rowNumber}</span>
                    <span style="color: #991b1b;">${Utils.escapeHtml(err.message)}</span>
                 </div>`;
      });

      html += `</div></div>`;
    }

    body.innerHTML = html;
    Modal.open("csvResultsModal");
  }

  function downloadCsvTemplate() {
    const header = "FIRST_NAME,LAST_NAME,PHONE,EMAIL,GENDER,DATE_OF_BIRTH,ADDRESS,CONTACT_PREFERENCE,DATA_CONSENT,RECALL_CONSENT";
    const sample = "Jane,Doe,+233200000001,jane@example.com,FEMALE,1990-05-15,123 Main St Accra,PHONE,true,true";
    const csv = `${header}\n${sample}\n`;
    const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = "patient-import-template.csv";
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    URL.revokeObjectURL(url);
  }

  function renderDemoData() {
    renderTable([]);
  }

  function resetDateFilter() {
    const dateFrom = document.getElementById("patientDateFrom");
    const dateTo = document.getElementById("patientDateTo");
    if (dateFrom) dateFrom.value = "";
    if (dateTo) dateTo.value = "";
    currentPage = 0;
    const keyword = document.getElementById("patientSearchInput")?.value || "";
    loadPatients(keyword);
  }

  async function getFilteredPatientIds() {
    const keyword = document.getElementById("patientSearchInput")?.value || "";
    const dateFrom = document.getElementById("patientDateFrom")?.value || "";
    const dateTo = document.getElementById("patientDateTo")?.value || "";

    let params = "?page=0&size=1000&sort=updatedAt,desc";
    if (keyword) params += `&keyword=${encodeURIComponent(keyword)}`;
    if (dateFrom) params += `&registeredFrom=${dateFrom}`;
    if (dateTo) params += `&registeredTo=${dateTo}`;

    const pagedData = await API.get(`/patients${params}`);
    return (pagedData.content || []).map((p) => p.id);
  }

  async function downloadPatientListExport(endpoint, filename) {
    const patientIds = await getFilteredPatientIds();
    if (!patientIds.length) {
      Toast.show("No patients to export for the current filters.", "warning");
      return;
    }

    const token = localStorage.getItem("dentaflow_jwt");
    const res = await fetch(`/api${endpoint}`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: JSON.stringify(patientIds),
    });

    if (!res.ok) {
      Toast.show("Export failed. Please try again.", "error");
      throw new Error("Export failed");
    }

    const blob = await res.blob();
    const objectUrl = window.URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = objectUrl;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    window.URL.revokeObjectURL(objectUrl);
    document.body.removeChild(link);
    Toast.show("Export complete.", "success");
  }

  async function exportPatientListExcel() {
    try {
      await downloadPatientListExport(
        "/patients/list/export/excel",
        "patient-list.xlsx",
      );
    } catch (err) {
      console.error("Excel export failed:", err);
    }
  }

  async function exportPatientListPdf() {
    try {
      await downloadPatientListExport(
        "/patients/list/export/pdf",
        "patient-list.pdf",
      );
    } catch (err) {
      console.error("PDF export failed:", err);
    }
  }

  return {
    goToPage,
    createPatient,
    deletePatient,
    handleCsvFile,
    handleDrop,
    startCsvImport,
    downloadCsvTemplate,
    resetDateFilter,
    exportPatientListExcel,
    exportPatientListPdf,
  };
})();

function validateDateOfBirth() {
  const dobInput = document.getElementById("pDob");
  if (!dobInput || !dobInput.value) return;
  const today = new Date().toISOString().split("T")[0];
  if (dobInput.value > today) {
    Toast.show("Date of birth cannot be in the future.", "warning");
    dobInput.value = "";
  }
}
