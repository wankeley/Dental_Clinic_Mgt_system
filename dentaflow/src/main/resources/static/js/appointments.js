/**
 * DentaFlow — Appointments Page Logic
 * Calendar rendering (Week/Agenda), booking, status management, and filtering.
 *
 * SYSTEM FLOW:
 *  Receptionist books appointment → Dentist gets notified and sees it on their calendar →
 *  Dentist confirms/starts/completes → saves clinical note → appointment becomes COMPLETED →
 *  Receptionist sees it in "Ready to Bill" tab on Billing page and creates invoice.
 */
const ApptPage = (() => {
            let currentWeekStart = getMonday(new Date());
            let currentView = "week";
            const CLINIC_OPEN_HOUR = 8;   // 8:00 AM
            const CLINIC_CLOSE_HOUR = 16; // 4:00 PM
            const CALENDAR_START_HOUR = 6;  // 6:00 AM display
            const CALENDAR_END_HOUR = 24;   // through 11 PM row (until midnight)
            const hours = Array.from(
                { length: CALENDAR_END_HOUR - CALENDAR_START_HOUR },
                (_, i) => i + CALENDAR_START_HOUR,
            );
            let isBooking = false; // Flag to prevent double submission
            let notifiedAppointments = new Set(); // Track appointments that have been notified
            let pendingBookingSignatures = new Set(); // Prevent duplicate booking requests
            let lastLoadedAppointments = []; // Current batch loaded for due notifications
            const APPOINTMENT_DUE_WINDOW_MINUTES = 5; // Notify up to 5 minutes before or after start

            document.addEventListener("DOMContentLoaded", async() => {
                if (window.authService && !window.authService.initialized) {
                    await window.authService.init();
                }

                initDateTimeConstraints();
                applyAppointmentActionVisibility();
                renderCalendar();
                loadAppointments();
                loadDentists();
                loadTreatmentRooms();
                initPatientSearch();
                updateDentistViewBanner();
                initDentistQueueIndicator();

                // Auto-open booking modal if redirected from AI copilot
                checkAutoOpenBooking();

                // Auto-open appointment details if coming from global notification
                const autoApptId = localStorage.getItem("dentaflow_auto_open_appt");
                if (autoApptId) {
                    localStorage.removeItem("dentaflow_auto_open_appt");
                    setTimeout(() => showAppointmentDetails(autoApptId), 500);
                }
            });

            function isWorkingHour(hour) {
                return hour >= CLINIC_OPEN_HOUR && hour < CLINIC_CLOSE_HOUR;
            }

            function isOutOfWorkingHoursRange(startTimeStr, endTimeStr) {
                if (!startTimeStr || !endTimeStr) return false;
                const start = new Date(startTimeStr);
                const end = new Date(endTimeStr);
                if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) return false;

                const startMins = start.getHours() * 60 + start.getMinutes();
                const endMins = end.getHours() * 60 + end.getMinutes();
                const openMins = CLINIC_OPEN_HOUR * 60;
                const closeMins = CLINIC_CLOSE_HOUR * 60;

                return startMins < openMins || endMins > closeMins;
            }

            function syncOutOfWorkingHoursUI() {
                const startInput = document.getElementById("aStartTime");
                const endInput = document.getElementById("aEndTime");
                const checkbox = document.getElementById("aOutOfWorkingHours");
                const reasonGroup = document.getElementById("aOutOfWorkingHoursGroup");
                const warningEl = document.getElementById("aOutOfHoursWarning");
                const reasonEl = document.getElementById("aOutOfWorkingReason");

                const outOfHours = isOutOfWorkingHoursRange(
                    startInput?.value,
                    endInput?.value,
                );

                if (warningEl) warningEl.style.display = outOfHours ? "block" : "none";
                if (checkbox) {
                    checkbox.checked = outOfHours;
                    checkbox.disabled = outOfHours;
                }
                if (reasonGroup) reasonGroup.style.display = outOfHours ? "block" : "none";
                if (!outOfHours && reasonEl) reasonEl.value = "";
            }

            function resetBookingOutOfHoursFields() {
                const checkbox = document.getElementById("aOutOfWorkingHours");
                const reasonGroup = document.getElementById("aOutOfWorkingHoursGroup");
                const warningEl = document.getElementById("aOutOfHoursWarning");
                const reasonEl = document.getElementById("aOutOfWorkingReason");
                if (checkbox) {
                    checkbox.checked = false;
                    checkbox.disabled = false;
                }
                if (reasonGroup) reasonGroup.style.display = "none";
                if (warningEl) warningEl.style.display = "none";
                if (reasonEl) reasonEl.value = "";
            }

            function getMonday(d) {
                d = new Date(d);
                const day = d.getDay();
                const diff = d.getDate() - day + (day === 0 ? -6 : 1);
                return new Date(d.setDate(diff));
            }

            function renderCalendar() {
                const grid = document.getElementById("calendarGrid");
                if (!grid) return;

                const days = [];
                for (let i = 0; i < 7; i++) {
                    const d = new Date(currentWeekStart);
                    d.setDate(d.getDate() + i);
                    days.push(d);
                }

                const dayNames = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];
                const today = new Date().toDateString();

                // Title update
                const titleEl = document.getElementById("calendarTitle");
                const monthName = days[0].toLocaleString("default", {
                    month: "long",
                    year: "numeric",
                });
                titleEl.textContent = monthName;

                // Build header
                let html = `<div class="calendar-grid__day-header" style="background:var(--bg-input);"></div>`;
                days.forEach((d, i) => {
                    const isToday = d.toDateString() === today;
                    html += `<div class="calendar-grid__day-header ${isToday ? "today" : ""}">
                <div>${dayNames[i]}</div>
                <div style="font-size:1.1rem;font-weight:700;${isToday ? "color:var(--primary);" : ""}">${d.getDate()}</div>
            </div>`;
                });

                // Build time rows
                hours.forEach((hour) => {
                            const inWorkingHours = isWorkingHour(hour);
                            const label =
                                hour === 0 ? "12:00 AM" :
                                hour < 12 ? `${hour}:00 AM` :
                                hour === 12 ? "12:00 PM" :
                                `${hour - 12}:00 PM`;

                            html += `<div class="calendar-grid__time-label ${!inWorkingHours ? 'out-of-hours-label' : ''}">${label}</div>`;
                            days.forEach((d) => {
                                        const cellDate = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
                                        const slotEnd = new Date(d);
                                        slotEnd.setHours(hour + 1, 0, 0, 0);
                                        const isPastSlot = slotEnd < new Date();
                                        const canSchedule = canEditAppointments();

                                        let cellClass = "calendar-grid__cell";
                                        if (isPastSlot || !canSchedule) cellClass += " is-disabled";
                                        if (!inWorkingHours) cellClass += " is-out-of-hours";

                                        html += `<div class="${cellClass}" data-date="${cellDate}" data-hour="${hour}" ${isPastSlot || !canSchedule ? "" : `onclick="ApptPage.onCellClick('${cellDate}', ${hour}, ${!inWorkingHours})"`}></div>`;
      });
    });

    grid.innerHTML = html;
  }

  async function loadAppointments() {
    const status = document.getElementById("filterStatus")?.value || "";
    const priority = document.getElementById("filterPriority")?.value || "";
    const room = document.getElementById("filterRoom")?.value || "";

    try {
      const params = new URLSearchParams();
      if (status) params.append("status", status);
      if (priority) params.append("priority", priority);
      if (room) params.append("treatmentRoom", room);

      const weekStart = new Date(currentWeekStart);
      weekStart.setHours(0, 0, 0, 0);

      const weekEnd = new Date(currentWeekStart);
      weekEnd.setDate(weekEnd.getDate() + 6);
      weekEnd.setHours(23, 59, 59, 999);

      params.append("from", formatLocalDateTimeForApi(weekStart));
      params.append("to", formatLocalDateTimeForApi(weekEnd));
      params.append("page", "0");
      params.append("size", "200");

      // If the current user is a DENTIST, restrict the calendar to their own appointments
      if (isDentistUser()) {
        const me = window.authService?.getCurrentUser?.();
        if (me && me.id) {
          params.append("dentistId", me.id);
        }
      }

      const data = await API.get(`/appointments?${params.toString()}`);
      const appointments = dedupeAppointments(data.content || []);
      lastLoadedAppointments = appointments;
      placeAppointmentsOnCalendar(appointments);
      renderAgenda(appointments);
    } catch (err) {
      console.error("Failed to load appointments:", err);
      lastLoadedAppointments = [];
      placeAppointmentsOnCalendar([]);
      renderAgenda([]);
    }
  }

  function dedupeAppointments(appointments) {
    const uniqueMap = new Map();
    appointments.forEach((appt) => {
      const key = appt.id || `${appt.patientId}|${appt.dentistId}|${appt.startTime}|${appt.endTime}|${appt.reason}|${appt.treatmentRoom}|${appt.priority}`;
      if (!uniqueMap.has(key)) {
        uniqueMap.set(key, appt);
      }
    });
    return Array.from(uniqueMap.values());
  }



  function placeAppointmentsOnCalendar(appointments) {
    // Clear existing events
    document.querySelectorAll(".cal-event").forEach((el) => el.remove());

    const uniqueAppointments = dedupeAppointments(appointments);
    
    // Pre-calculate which appointments share the same cell, for side-by-side layout
    const cellMap = {}; // key: "dateStr|hour" -> array of appointments
    uniqueAppointments.forEach((appt) => {
      const start = new Date(appt.startTime);
      const hour = start.getHours();
      const dateStr = `${start.getFullYear()}-${String(start.getMonth() + 1).padStart(2, "0")}-${String(start.getDate()).padStart(2, "0")}`;
      const key = `${dateStr}|${hour}`;
      if (!cellMap[key]) cellMap[key] = [];
      cellMap[key].push(appt);
    });

    // Sort each cell's appointments by start time then assign column indices
    Object.values(cellMap).forEach(group => {
      group.sort((a, b) => new Date(a.startTime).getTime() - new Date(b.startTime).getTime());
    });

    uniqueAppointments.forEach((appt) => {
      const start = new Date(appt.startTime);
      const end = new Date(appt.endTime);
      const hour = start.getHours();
      const startMin = start.getMinutes();
      const durationMins = (end.getTime() - start.getTime()) / 60000;
      
      const topPct = (startMin / 60) * 100;
      const heightPct = Math.max((durationMins / 60) * 100, 20); // minimum height so it's clickable

      const dateStr = `${start.getFullYear()}-${String(start.getMonth() + 1).padStart(2, "0")}-${String(start.getDate()).padStart(2, "0")}`;

      const cell = document.querySelector(
        `.calendar-grid__cell[data-date="${dateStr}"][data-hour="${hour}"]`,
      );
      if (!cell) return;

      // Calculate side-by-side position
      const key = `${dateStr}|${hour}`;
      const siblings = cellMap[key] || [appt];
      const colIndex = siblings.indexOf(appt);
      const colCount = siblings.length;
      const colWidth = 94 / colCount; // divide available width
      const colLeft = 3 + (colIndex * colWidth); // offset each column

      let statusClass = `status-${appt.status || "SCHEDULED"}`;
      // Apply special event color scheme based on title or priority
      if(appt.priority === "URGENT" || appt.priority === "EMERGENCY" || appt.reason === "Lunch") {
           statusClass = "special-event";
      }

      const priorityDot =
        appt.priority === "URGENT" || appt.priority === "EMERGENCY"
          ? '<span class="priority-dot urgent"></span>'
          : appt.priority === "FOLLOW_UP"
            ? '<span class="priority-dot follow-up"></span>'
            : "";

      const eventEl = document.createElement("div");
      let emergencyHighlight = "";
      if (appt.isEmergency) {
          statusClass += " is-emergency-appt";
          emergencyHighlight = '<i class="fas fa-siren" style="margin-right:4px;color:#fff;"></i>';
      }
      
      // Format status text
      let statusText = appt.status ? appt.status.replace("_", " ") : "SCHEDULED";
      if (appt.status === "IN_PROGRESS") statusText = "IN TREATMENT";
      
      // Clinical notes indicator (Pen icon as requested)
      const clinicalNoteIndicator = appt.hasClinicalNote 
          ? '<span class="clinical-note-indicator" title="Clinical note written"><i class="fas fa-pen"></i></span>' 
          : '';
      const xRayBadge = appt.xRayOnly
          ? '<span class="clinical-note-indicator" title="X-Ray only"><i class="fas fa-x-ray"></i></span>'
          : '';

      const formatTimeOnly = (dateStr) => {
          if (!dateStr) return "";
          return new Date(dateStr).toLocaleTimeString("en-US", {
              hour: "numeric",
              minute: "2-digit",
              hour12: true
          });
      };
      const timeStr = `${formatTimeOnly(appt.startTime)} - ${formatTimeOnly(appt.endTime)}`;

      eventEl.className = `cal-event ${statusClass}`;
      if (durationMins < 60) {
          eventEl.classList.add("is-short-event");
      }

      eventEl.innerHTML = `
        <div class="cal-event-header">
            <div class="cal-event-title-row">
                ${emergencyHighlight}
                ${priorityDot}
                <span class="cal-patient-name">${Utils.escapeHtml(appt.patientName)}</span>
                ${appt.patientMedicalAlert ? `<span title="Medical Alert: ${Utils.escapeHtml(appt.patientMedicalAlert)}" style="background:#ef4444;color:#fff;border-radius:4px;padding:0 4px;font-size:0.58rem;font-weight:700;flex-shrink:0;"><i class="fa-solid fa-triangle-exclamation"></i></span>` : ""}
                ${xRayBadge}
                ${clinicalNoteIndicator}
            </div>
            <div class="cal-event-time" style="font-size:0.62rem; opacity:0.95; margin-top:1px; display:flex; align-items:center; gap:3px; font-weight:600; white-space:nowrap; overflow:hidden; text-overflow:ellipsis;">
                <i class="far fa-clock" style="font-size:0.58rem; flex-shrink:0;"></i>
                <span class="cal-time-text" style="flex-grow:1; text-overflow:ellipsis; overflow:hidden;">${timeStr}</span>
            </div>
            <div class="cal-event-meta-row">
                <span class="cal-appt-reason">${Utils.escapeHtml(appt.reason || "")}</span>
                <span class="cal-status-badge">${statusText}</span>
            </div>
        </div>
      `;
      eventEl.title = `${appt.patientName} — ${timeStr} — ${appt.reason || "No reason"} (${appt.status}) ${appt.isEmergency ? '[EMERGENCY]' : ''}`;
      eventEl.style.cursor = "pointer";
      eventEl.style.position = "absolute";
      eventEl.style.top = `${topPct}%`;
      eventEl.style.height = `calc(${heightPct}% - 2px)`;
      eventEl.style.width = `${colWidth}%`;
      eventEl.style.left = `${colLeft}%`;
      eventEl.style.zIndex = `${10 + colIndex}`;
      eventEl.style.overflow = "hidden";
      eventEl.style.boxSizing = "border-box";

      eventEl.onclick = (e) => {
        e.stopPropagation();
        ApptPage.showAppointmentDetails(appt.id);
      };
      cell.appendChild(eventEl);
    });
  }

  function renderAgenda(appointments) {
    const uniqueAppointments = dedupeAppointments(appointments);
    const tbody = document.getElementById("agendaTableBody");
    const canEdit = canEditAppointments();

    const actionHeader = document.querySelector(
      "#calendarAgendaView thead th:last-child",
    );
    if (actionHeader) {
      actionHeader.style.display =
        canEdit ? "" : "none";
    }

    if (!uniqueAppointments.length) {
      tbody.innerHTML = `<tr><td colspan="${canEdit ? 8 : 7}"><div class="empty-state"><div class="empty-state__icon">📅</div><div class="empty-state__title">No appointments found</div></div></td></tr>`;
      return;
    }

    tbody.innerHTML = uniqueAppointments
      .map(
        (a) => `
            <tr style="cursor: pointer;" onclick="ApptPage.showAppointmentDetails('${a.id}')">
                <td>
                    <div class="user-cell">
                        <div class="user-cell__avatar">${Utils.getInitials(a.patientName)}</div>
                        <span class="user-cell__name">${Utils.escapeHtml(a.patientName)}</span>
                    </div>
                </td>
                <td>${Utils.formatDateTime(a.startTime)}</td>
                <td>${Utils.escapeHtml(a.dentistName || "—")}</td>
                <td>${Utils.escapeHtml(a.treatmentRoom || "Auto")}</td>
                <td>${Utils.escapeHtml(a.reason || "—")}</td>
                <td>${Utils.statusBadge(a.status)}</td>
                <td>${Utils.priorityBadge(a.priority)}</td>
                ${
                  canEdit
                    ? `
                <td onclick="event.stopPropagation();">
                    <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap;">
                        <select class="form-control" style="width:130px;padding:4px 8px;font-size:0.78rem;" onchange="ApptPage.updateStatus('${a.id}', this.value)"
                          ${['COMPLETED','CANCELLED','NO_SHOW'].includes(a.status) ? 'disabled' : ''}>
                            <option value="" disabled selected>Change…</option>
                            <option value="CONFIRMED" ${['COMPLETED','CANCELLED','NO_SHOW'].includes(a.status) ? 'disabled' : ''}>Confirm</option>
                            <option value="COMPLETED" ${['COMPLETED','CANCELLED','NO_SHOW'].includes(a.status) ? 'disabled' : ''}>Complete</option>
                            <option value="CANCELLED" ${['COMPLETED','CANCELLED','NO_SHOW'].includes(a.status) ? 'disabled' : ''}>Cancel</option>
                        </select>
                    </div>
                </td>
                `
                    : ""
                }
            </tr>
        `,
      )
      .join("");
  }

  function switchView(view, btn) {
    currentView = view;
    document
      .querySelectorAll(".calendar-view-btn")
      .forEach((b) => b.classList.remove("active"));
    btn.classList.add("active");
    document.getElementById("calendarWeekView").style.display =
      view === "week" ? "block" : "none";
    document.getElementById("calendarAgendaView").style.display =
      view === "agenda" ? "block" : "none";
  }

  function prevWeek() {
    currentWeekStart.setDate(currentWeekStart.getDate() - 7);
    renderCalendar();
    loadAppointments();
  }

  function nextWeek() {
    currentWeekStart.setDate(currentWeekStart.getDate() + 7);
    renderCalendar();
    loadAppointments();
  }

  function today() {
    currentWeekStart = getMonday(new Date());
    renderCalendar();
    loadAppointments();
  }

  function openBookModal() {
    const form = document.getElementById("bookAppointmentForm");
    if (form) form.reset();
    const hiddenPatient = document.getElementById("aPatientId");
    if (hiddenPatient) hiddenPatient.value = "";
    resetBookingOutOfHoursFields();

    // Reset new patient fields on open
    const toggle = document.getElementById("aNewPatientToggle");
    if (toggle) toggle.checked = false;
    const newPatientFields = document.getElementById("aNewPatientFields");
    if (newPatientFields) newPatientFields.style.display = "none";
    const patientSearchGroup = document.getElementById("aPatientSearchGroup");
    if (patientSearchGroup) patientSearchGroup.style.display = "block";
    const searchInput = document.getElementById("aPatientSearch");
    if (searchInput) searchInput.setAttribute("required", "required");

    Modal.open("bookAppointmentModal");
  }

  function onCellClick(dateStr, hour, isOutOfHours = false) {
    if (!canEditAppointments()) {
      Toast.show(
        "You do not have permission to schedule appointments.",
        "error",
      );
      return;
    }

    const startInput = document.getElementById("aStartTime");
    const endInput = document.getElementById("aEndTime");

    // Use Date objects for robust math (handles day rollover automatically)
    let startObj = new Date(dateStr);
    startObj.setHours(hour, 0, 0, 0);

    // Default to current time if slot start is in the past
    const now = new Date();
    if (startObj < now) {
      startObj = now;
    }

    const endObj = new Date(startObj);
    endObj.setHours(startObj.getHours() + 1);

    // Format as datetime-local input values (YYYY-MM-DDTHH:MM)
    const startStr = formatLocalDateTimeForInput(startObj);
    const endStr = formatLocalDateTimeForInput(endObj);

    if (startInput) startInput.value = startStr;
    if (endInput) endInput.value = endStr;

    syncOutOfWorkingHoursUI();

    Modal.open("bookAppointmentModal");
  }

  function formatLocalDateTimeForInput(date) {
    const yyyy = date.getFullYear();
    const mm = String(date.getMonth() + 1).padStart(2, '0');
    const dd = String(date.getDate()).padStart(2, '0');
    const hh = String(date.getHours()).padStart(2, '0');
    const min = String(date.getMinutes()).padStart(2, '0');
    return `${yyyy}-${mm}-${dd}T${hh}:${min}`;
  }

  function formatLocalDateTimeForApi(date) {
    const yyyy = date.getFullYear();
    const mm = String(date.getMonth() + 1).padStart(2, '0');
    const dd = String(date.getDate()).padStart(2, '0');
    const hh = String(date.getHours()).padStart(2, '0');
    const min = String(date.getMinutes()).padStart(2, '0');
    const sec = String(date.getSeconds()).padStart(2, '0');
    return `${yyyy}-${mm}-${dd}T${hh}:${min}:${sec}`;
  }

  async function bookAppointment(e) {
    e.preventDefault();

    if (isBooking) return;
    isBooking = true;

    const newPatientToggle = document.getElementById("aNewPatientToggle")?.checked || false;
    let patientId = document.getElementById("aPatientId")?.value;
    const dentistId = document.getElementById("aDentistId")?.value;
    const startTime = document.getElementById("aStartTime").value;
    const endTime = document.getElementById("aEndTime").value;
    const reason = document.getElementById("aReason").value;
    const priority = document.getElementById("aPriority").value;
    const treatmentRoom = document.getElementById("aRoom")?.value;
    const notes = document.getElementById("aNotes")?.value?.trim() || null;
    const xRayOnly = document.getElementById("aXRayOnly")?.checked || false;
    const outOfWorkingHours = document.getElementById("aOutOfWorkingHours")?.checked || false;
    const outOfWorkingReason = document.getElementById("aOutOfWorkingReason")?.value?.trim() || null;

    if (newPatientToggle) {
      const firstName = document.getElementById("aNewFirstName")?.value?.trim();
      const lastName = document.getElementById("aNewLastName")?.value?.trim();
      const phone = document.getElementById("aNewPhone")?.value?.trim();
      const email = document.getElementById("aNewEmail")?.value?.trim() || null;
      const dateOfBirth = document.getElementById("aNewDob")?.value || null;
      const gender = document.getElementById("aNewGender")?.value || null;
      const address = document.getElementById("aNewAddress")?.value?.trim() || null;
      const nationality = document.getElementById("aNewNationality")?.value?.trim() || null;
      const occupation = document.getElementById("aNewOccupation")?.value?.trim() || null;
      const emergencyContact = document.getElementById("aNewEmergencyContact")?.value?.trim() || null;
      const referralSource = document.getElementById("aNewReferral")?.value?.trim() || null;

      if (!firstName || !lastName || !phone) {
        Toast.show("Please fill in all required patient fields (Name, Phone)", "error");
        isBooking = false;
        return;
      }

      if (email) {
        try {
          const existingPatients = await API.get(`/patients?keyword=${encodeURIComponent(email)}&size=5`);
          const patients = existingPatients.content || existingPatients || [];
          const emailExists = patients.some(p => p.email && p.email.toLowerCase() === email.toLowerCase());

          if (emailExists) {
            Toast.show("A patient with this email already exists.", "error");
            isBooking = false;
            return;
          }
        } catch (err) {
          console.error("Email duplicate check failed:", err);
        }
      }

      try {
        const createdPatient = await API.post("/patients", {
          firstName,
          lastName,
          dateOfBirth,
          gender,
          phone,
          email,
          address,
          nationality,
          occupation,
          emergencyContact,
          referralSource
        });
        patientId = createdPatient.id;
        Toast.show("New patient registered successfully!", "success");
      } catch (err) {
        isBooking = false;
        return;
      }
    }

    if (!patientId || !dentistId || !startTime || !endTime || !reason) {
      Toast.show("Please fill in all required fields", "error");
      isBooking = false;
      return;
    }

    const start = new Date(startTime);
    if (start < new Date()) {
      Toast.show("Appointment start time cannot be in the past.", "error");
      isBooking = false;
      return;
    }

    const outsideHours = isOutOfWorkingHoursRange(startTime, endTime);
    if (outsideHours && !outOfWorkingHours) {
      Toast.show("Please confirm this appointment is out of working hours.", "warning");
      isBooking = false;
      return;
    }

    if (outOfWorkingHours && !outOfWorkingReason) {
      Toast.show("Please provide a reason for the out-of-hours booking.", "warning");
      isBooking = false;
      return;
    }

    const signature = `${patientId}|${dentistId}|${startTime}|${endTime}`;
    if (pendingBookingSignatures.has(signature)) {
      isBooking = false;
      return;
    }
    pendingBookingSignatures.add(signature);

    try {
      const start = new Date(startTime);
      const end = new Date(endTime);

      await API.post("/appointments", {
        patientId,
        dentistId,
        startTime: formatLocalDateTimeForApi(start),
        endTime: formatLocalDateTimeForApi(end),
        reason,
        priority,
        treatmentRoom: treatmentRoom || null,
        notes,
        xRayOnly,
        isEmergency: outOfWorkingHours,
        emergencyReason: outOfWorkingHours ? outOfWorkingReason : null,
      });

      Toast.show("Appointment booked successfully!", "success");
      Modal.close("bookAppointmentModal");
      document.getElementById("bookAppointmentForm").reset();
      resetBookingOutOfHoursFields();
      loadAppointments();
    } catch (err) {
      // Error already displayed by API
    } finally {
      isBooking = false;
      setTimeout(() => pendingBookingSignatures.delete(signature), 3000);
    }
  }

  let currentAppointmentId = null;

  async function showAppointmentDetails(apptId) {
    try {
      const appt = await API.get(`/appointments/${apptId}`);
      if (!appt) return;

      currentAppointmentId = apptId;
      const content = document.getElementById("apptDetailContent");
      const cancelBtn = document.getElementById("cancelApptBtn");
      const editBtn = document.getElementById("editApptBtn");
      const reassignBtn = document.getElementById("reassignApptBtn");
      if (!content) return;

      const statusClass = `status-${appt.status || "SCHEDULED"}`;
      const priorityBadge = Utils.priorityBadge(appt.priority);
      const statusBadge = Utils.statusBadge(appt.status);

      // Show cancel button only if appointment is not already completed or cancelled
      const canCancel = appt.status !== "COMPLETED" && appt.status !== "CANCELLED" && appt.status !== "NO_SHOW";
      if (cancelBtn) {
        cancelBtn.style.display = canCancel ? "inline-flex" : "none";
      }

      // Show edit button only for SCHEDULED or CONFIRMED
      const canEdit = (appt.status === "SCHEDULED" || appt.status === "CONFIRMED") && canEditAppointments();
      if (editBtn) {
        editBtn.style.display = canEdit ? "inline-flex" : "none";
      }

      // Show reassign button for non-terminal statuses
      const canReassign = canCancel && canEditAppointments();
      if (reassignBtn) {
        reassignBtn.style.display = canReassign ? "inline-flex" : "none";
      }

      const patientName = appt.patientName || "Anonymous";
      const initials = patientName
        .split(" ")
        .filter(n => n.length > 0)
        .map(n => n[0])
        .slice(0, 2)
        .join("")
        .toUpperCase();

      content.innerHTML = `
        <div class="appt-detail-modern">
          ${appt.patientMedicalAlert ? `
          <div class="med-alert med-alert--danger" style="margin-bottom:12px;padding:10px 12px;">
            <div class="med-alert__body">
              <div class="med-alert__title" style="font-size:0.82rem;">
                <i class="fa-solid fa-triangle-exclamation"></i>
                <span>MEDICAL ALERT: ${Utils.escapeHtml(appt.patientMedicalAlert)}</span>
              </div>
            </div>
          </div>` : ""}
          <!-- Patient Header -->
          <div class="appt-detail-header">
            <div class="patient-avatar-large">${initials}</div>
            <div class="patient-meta">
              <h4>${Utils.escapeHtml(patientName)}</h4>
              <div class="badges-row">
                ${statusBadge}
                ${priorityBadge}
              </div>
              <div class="status-edit-row" style="margin-top: 10px; display: flex; align-items: center; gap: 8px;">
                <span style="font-size: 0.78rem; font-weight: 600; color: var(--text-secondary);">Update Status:</span>
                <select class="form-control" style="width: 160px; padding: 2px 6px; font-size: 0.78rem; height: auto;" onchange="ApptPage.updateStatusFromDetails('${appt.id}', this.value)"
                  ${['COMPLETED','CANCELLED','NO_SHOW'].includes(appt.status) ? 'disabled title="Cannot change a terminal status"' : ''}>
                    <option value="" disabled selected>Change status…</option>
                    <option value="SCHEDULED" ${appt.status === 'SCHEDULED' || ['COMPLETED','CANCELLED','NO_SHOW'].includes(appt.status) ? 'disabled' : ''}>Scheduled</option>
                    <option value="CONFIRMED" ${appt.status === 'CONFIRMED' || ['COMPLETED','CANCELLED','NO_SHOW'].includes(appt.status) ? 'disabled' : ''}>Confirmed</option>
                    <option value="WAITING" ${appt.status === 'WAITING' || ['COMPLETED','CANCELLED','NO_SHOW'].includes(appt.status) ? 'disabled' : ''}>Waiting</option>
                    <option value="IN_TREATMENT" ${appt.status === 'IN_TREATMENT' || ['COMPLETED','CANCELLED','NO_SHOW'].includes(appt.status) ? 'disabled' : ''}>In Treatment</option>
                    <option value="COMPLETED" ${appt.status === 'COMPLETED' || ['CANCELLED','NO_SHOW'].includes(appt.status) ? 'disabled' : ''}>Completed</option>
                    <option value="CANCELLED" ${['COMPLETED','CANCELLED','NO_SHOW'].includes(appt.status) ? 'disabled' : ''}>Cancelled</option>
                    <option value="NO_SHOW" ${['COMPLETED','CANCELLED','NO_SHOW'].includes(appt.status) ? 'disabled' : ''}>No Show</option>
                </select>
              </div>
            </div>
          </div>

          <!-- Cards Grid -->
          <div class="appt-detail-grid">
            <!-- Timing & Room Card -->
            <div class="appt-detail-card">
              <div class="card-icon"><i class="fas fa-calendar-alt"></i></div>
              <div class="card-info">
                <div class="card-label">Timing & Room</div>
                <div class="card-value-group">
                  <div class="card-sub-item">
                    <span class="sub-label">Start:</span>
                    <span class="sub-value">${Utils.formatDateTime(appt.startTime)}</span>
                  </div>
                  <div class="card-sub-item">
                    <span class="sub-label">End:</span>
                    <span class="sub-value">${Utils.formatDateTime(appt.endTime)}</span>
                  </div>
                  <div class="card-sub-item">
                    <span class="sub-label">Room:</span>
                    <span class="sub-value-pill">${Utils.escapeHtml(appt.treatmentRoom || "Auto Assignment")}</span>
                  </div>
                </div>
              </div>
            </div>

            <!-- Provider & Clinical Card -->
            <div class="appt-detail-card">
              <div class="card-icon"><i class="fas fa-user-md"></i></div>
              <div class="card-info">
                <div class="card-label">Dentist & Clinical</div>
                <div class="card-value-group">
                  <div class="card-sub-item">
                    <span class="sub-label">Dentist:</span>
                    <span class="sub-value" style="font-weight:600; color:var(--primary-dark);">${Utils.escapeHtml(appt.dentistName)}</span>
                  </div>
                  <div class="card-sub-item">
                    <span class="sub-label">Reason:</span>
                    <span class="sub-value">${Utils.escapeHtml(appt.reason || "General Consultation")}</span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- Alerts Section -->
          <div class="appt-alerts-section">
            ${appt.xRayOnly ? `
            <div class="appt-alert appt-alert-xray">
              <i class="fa-solid fa-x-ray alert-icon"></i>
              <div class="alert-content">
                <strong>X-Ray Only Visit</strong>
                <span>This appointment is marked for imaging/radiology only.</span>
              </div>
            </div>` : ''}

            ${appt.isEmergency ? `
            <div class="appt-alert appt-alert-emergency">
              <i class="fas fa-exclamation-circle alert-icon"></i>
              <div class="alert-content">
                <strong>Urgent Emergency</strong>
                <span>Booked outside standard hours. Reason: ${Utils.escapeHtml(appt.emergencyReason || "No reason provided")}</span>
              </div>
            </div>` : ''}

            ${appt.hasClinicalNote ? `
            <div class="appt-alert appt-alert-notes">
              <i class="fas fa-file-medical alert-icon"></i>
              <div class="alert-content">
                <strong>Clinical Record Completed</strong>
                <span>Clinical note records have been linked to this visit.</span>
              </div>
            </div>` : ''}
          </div>

          <!-- Notes Section -->
          ${appt.notes ? `
          <div class="appt-detail-notes-card">
            <div class="notes-header">
              <i class="fas fa-sticky-note"></i>
              <span>Appointment Notes</span>
            </div>
            <div class="notes-body">${Utils.escapeHtml(appt.notes)}</div>
          </div>` : ''}
        </div>
      `;

      Modal.open("apptDetailModal");
    } catch (err) {
      Toast.show("Failed to load appointment details", "error");
    }
  }

  async function cancelAppointment() {
    if (!currentAppointmentId) return;

    if (!confirm("Are you sure you want to cancel this appointment?")) {
      return;
    }

    try {
      await API.put(`/appointments/${currentAppointmentId}/status`, { status: "CANCELLED" });
      Toast.show("Appointment cancelled successfully", "success");
      Modal.close("apptDetailModal");
      loadAppointments();
    } catch (err) {
      // Error already displayed by API
    }
  }

  async function updateStatus(apptId, newStatus) {
    try {
      await API.put(`/appointments/${apptId}/status`, { status: newStatus });
      Toast.show("Status updated successfully", "success");
      loadAppointments();
    } catch (err) {
      // Error already displayed by API
    }
  }

  async function updateStatusFromDetails(apptId, newStatus) {
    try {
      await API.put(`/appointments/${apptId}/status`, { status: newStatus });
      Toast.show("Status updated successfully", "success");
      loadAppointments();
      showAppointmentDetails(apptId);
    } catch (err) {
      // Error already displayed by API
    }
  }

  async function loadDentists() {
    try {
      const dentists = await API.staff.getDentists();
      const options =
        '<option value="">Select Dentist…</option>' +
        dentists
          .map(
            (d) =>
              `<option value="${d.id}">Dr. ${Utils.escapeHtml(d.firstName)} ${Utils.escapeHtml(d.lastName)}</option>`,
          )
          .join("");

      ["aDentistId", "eDentistId"].forEach((id) => {
        const select = document.getElementById(id);
        if (select) select.innerHTML = options;
      });
    } catch (err) {
      console.error("Failed to load dentists:", err);
    }
  }

  async function loadTreatmentRooms() {
    try {
      const rooms = await API.get("/treatment-rooms");
      const roomOptions = (rooms || [])
        .map(
          (r) =>
            `<option value="${Utils.escapeHtml(r.name)}">${Utils.escapeHtml(r.name)}</option>`,
        )
        .join("");

      const bookSelect = document.getElementById("aRoom");
      if (bookSelect) {
        bookSelect.innerHTML =
          '<option value="">Select Room…</option>' + roomOptions;
      }

      // Also populate edit modal room select
      const editRoomSelect = document.getElementById("eRoom");
      if (editRoomSelect) {
        editRoomSelect.innerHTML =
          '<option value="">Select Room…</option>' + roomOptions;
      }

      const filterSelect = document.getElementById("filterRoom");
      if (filterSelect) {
        filterSelect.innerHTML =
          '<option value="">All Rooms</option>' + roomOptions;
      }
    } catch (err) {
      console.error("Failed to load treatment rooms:", err);
    }
  }

  function selectPatient(id, name) {
    const hidden = document.getElementById("aPatientId");
    const search = document.getElementById("aPatientSearch");
    const results = document.getElementById("patientSearchResults");
    if (hidden) hidden.value = id;
    if (search) search.value = name;
    if (results) results.style.display = "none";
  }

  function initPatientSearch() {
    const searchInput = document.getElementById("aPatientSearch");
    const resultsDiv = document.getElementById("patientSearchResults");
    const hiddenId = document.getElementById("aPatientId");
    if (!searchInput || !hiddenId || !resultsDiv) return;

    const runSearch = Utils.debounce(async () => {
      const q = searchInput.value.trim();
      if (q.length < 2) {
        resultsDiv.style.display = "none";
        return;
      }

      try {
        const res = await API.get(
          `/patients?keyword=${encodeURIComponent(q)}&size=10`,
        );
        const list = res.content || res || [];
        if (!list.length) {
          resultsDiv.innerHTML =
            '<div style="padding:8px 12px;color:#64748b;">No patients found</div>';
          resultsDiv.style.display = "block";
          return;
        }

        resultsDiv.innerHTML = list
          .map((p) => {
            const label = `${p.firstName || ""} ${p.lastName || ""}`.trim();
            return `<div class="patient-search-result" data-id="${p.id}" data-name="${Utils.escapeHtml(label)}" style="padding:8px 12px;cursor:pointer;border-bottom:1px solid rgba(0,0,0,0.05);">${Utils.escapeHtml(label)}${p.mrn ? ` <span style="color:#64748b;font-size:0.75rem;">(${Utils.escapeHtml(p.mrn)})</span>` : ""}</div>`;
          })
          .join("");
        resultsDiv.querySelectorAll(".patient-search-result").forEach((el) => {
          el.addEventListener("mousedown", (e) => {
            e.preventDefault();
            selectPatient(el.dataset.id, el.dataset.name);
          });
        });
        resultsDiv.style.display = "block";
      } catch (err) {
        console.error("Patient search failed:", err);
      }
    }, 300);

    searchInput.addEventListener("input", () => {
      hiddenId.value = "";
      runSearch();
    });

    document.addEventListener("click", (e) => {
      if (!resultsDiv.contains(e.target) && e.target !== searchInput) {
        resultsDiv.style.display = "none";
      }
    });

    const toggle = document.getElementById("aNewPatientToggle");
    const newPatientFields = document.getElementById("aNewPatientFields");
    const patientSearchGroup = document.getElementById("aPatientSearchGroup");
    if (toggle && newPatientFields && patientSearchGroup) {
      toggle.addEventListener("change", () => {
        if (toggle.checked) {
          newPatientFields.style.display = "block";
          patientSearchGroup.style.display = "none";
          searchInput.removeAttribute("required");
          hiddenId.value = "";
          searchInput.value = "";
        } else {
          newPatientFields.style.display = "none";
          patientSearchGroup.style.display = "block";
          searchInput.setAttribute("required", "required");
        }
      });
    }
  }

  function initDateTimeConstraints() {
    const startInput = document.getElementById("aStartTime");
    const endInput = document.getElementById("aEndTime");
    const outOfHoursCheckbox = document.getElementById("aOutOfWorkingHours");
    const outOfHoursGroup = document.getElementById("aOutOfWorkingHoursGroup");

    // Set minimum to now
    const now = new Date();
    const minStr = formatLocalDateTimeForInput(now);
    if (startInput) startInput.setAttribute("min", minStr);
    if (endInput) endInput.setAttribute("min", minStr);

    // When start/end time changes, sync out-of-hours UI
    if (startInput) {
      startInput.addEventListener("change", () => {
        const startVal = startInput.value;
        if (startVal && endInput) {
          endInput.setAttribute("min", startVal);
          if (!endInput.value) {
            const startDate = new Date(startVal);
            startDate.setHours(startDate.getHours() + 1);
            endInput.value = formatLocalDateTimeForInput(startDate);
          }
        }
        syncOutOfWorkingHoursUI();
      });
    }

    if (endInput) {
      endInput.addEventListener("change", syncOutOfWorkingHoursUI);
    }

    if (outOfHoursCheckbox && outOfHoursGroup) {
      outOfHoursCheckbox.addEventListener("change", () => {
        const forced = isOutOfWorkingHoursRange(startInput?.value, endInput?.value);
        if (forced) {
          outOfHoursCheckbox.checked = true;
          outOfHoursGroup.style.display = "block";
          return;
        }
        outOfHoursGroup.style.display = outOfHoursCheckbox.checked ? "block" : "none";
        if (!outOfHoursCheckbox.checked) {
          const reasonEl = document.getElementById("aOutOfWorkingReason");
          if (reasonEl) reasonEl.value = "";
        }
      });
    }
  }

  function canEditAppointments() {
    return !!(
      window.authService &&
      typeof window.authService.hasPermission === "function" &&
      window.authService.hasPermission("APPOINTMENT_EDIT")
    );
  }

  function applyAppointmentActionVisibility() {
    const canEdit = canEditAppointments();
    const addButton = document.querySelector('button[onclick*="addAppointmentModal"]');
    if (addButton) {
      addButton.style.display = canEdit ? "" : "none";
    }
  }

  function isDentistUser() {
    return !!(
      window.authService &&
      window.authService.hasRole &&
      window.authService.hasRole("DENTIST") &&
      !window.authService.hasRole("SUPER_ADMIN") &&
      !window.authService.hasRole("CLINIC_ADMIN")
    );
  }

  function updateDentistViewBanner() {
    if (!isDentistUser()) return;

    const banner = document.createElement("div");
    banner.style.cssText = "background:#eff6ff;border:1px solid #bfdbfe;padding:12px;border-radius:8px;margin-bottom:16px;font-size:0.85rem;color:#1e40af;";
    banner.innerHTML = '<i class="fas fa-info-circle" style="margin-right:6px;"></i>You are viewing only your assigned appointments.';

    const container = document.querySelector(".page-header");
    if (container && container.nextSibling) {
      container.parentNode.insertBefore(banner, container.nextSibling);
    }
  }

  function initDentistQueueIndicator() {
    // Load dentist's queue count
    if (isDentistUser()) {
      loadMyQueueCount();
      setInterval(loadMyQueueCount, 30000); // Refresh every 30 seconds
    }
  }

  async function loadMyQueueCount() {
    try {
      const stats = await API.get("/queue/stats");
      // Show indicator if patients waiting
      if (stats.patientsWaiting > 0) {
        showQueueNotification(stats.patientsWaiting);
      }
    } catch (err) {
      console.error("Failed to load queue stats:", err);
    }
  }

  function showQueueNotification(count) {
    let indicator = document.getElementById("dentistQueueIndicator");
    if (!indicator) {
      indicator = document.createElement("div");
      indicator.id = "dentistQueueIndicator";
      indicator.style.cssText = "position:fixed;bottom:20px;right:20px;background:#ef4444;color:white;padding:12px 20px;border-radius:8px;box-shadow:0 4px 12px rgba(0,0,0,0.15);font-weight:600;cursor:pointer;z-index:9999;";
      indicator.onclick = () => window.location.href = "/waiting-room.html";
      document.body.appendChild(indicator);
    }
    indicator.innerHTML = `<i class="fas fa-users" style="margin-right:8px;"></i>${count} patient${count !== 1 ? 's' : ''} waiting`;
  }

  function checkAutoOpenBooking() {
    const autoOpen = localStorage.getItem("dentaflow_auto_open_booking");
    if (autoOpen) {
      localStorage.removeItem("dentaflow_auto_open_booking");
      try {
        const data = JSON.parse(autoOpen);
        setTimeout(() => {
          if (data.patientId) {
            document.getElementById("aPatientId").value = data.patientId;
          }
          if (data.startTime) {
            document.getElementById("aStartTime").value = data.startTime;
          }
          if (data.reason) {
            document.getElementById("aReason").value = data.reason;
          }
          Modal.open("bookAppointmentModal");
        }, 500);
      } catch (err) {
        console.error("Failed to parse auto-open booking data:", err);
      }
    }
  }

  function connectWebSocket() {
    if (typeof SockJS !== 'undefined' && typeof Stomp !== 'undefined') {
      const socket = new SockJS('/ws');
      const stompClient = Stomp.over(socket);
      stompClient.debug = null;

      stompClient.connect({}, function(frame) {
        console.log('Connected to Appointments WebSocket');

        stompClient.subscribe('/topic/appointments', function(message) {
          loadAppointments();
        });
      }, function(error) {
        console.log("WebSocket Disconnected. Reconnecting in 5s...");
        setTimeout(connectWebSocket, 5000);
      });
    }
  }

  // Remove legacy emergency checkbox handler (replaced by out-of-working-hours flow)

  // ── Edit Appointment ──

  async function openEditFromDetail() {
    if (!currentAppointmentId) return;

    try {
      // Check editability first
      const editCheck = await API.get(`/appointments/${currentAppointmentId}/editable`);
      if (!editCheck.editable) {
        const reasons = (editCheck.reasons || []).join(' ');
        Toast.show(`Cannot edit: ${reasons}`, 'warning');
        return;
      }

      // Fetch full appointment data
      const appt = await API.get(`/appointments/${currentAppointmentId}`);
      if (!appt) return;

      // Populate edit form
      document.getElementById('eApptId').value = appt.id;
      document.getElementById('ePatientName').value = appt.patientName || '';

      // Set dentist
      const dentistSelect = document.getElementById('eDentistId');
      if (dentistSelect) dentistSelect.value = appt.dentistId || '';

      // Set times
      if (appt.startTime) {
        document.getElementById('eStartTime').value = formatLocalDateTimeForInput(new Date(appt.startTime));
      }
      if (appt.endTime) {
        document.getElementById('eEndTime').value = formatLocalDateTimeForInput(new Date(appt.endTime));
      }

      // Set other fields
      document.getElementById('ePriority').value = appt.priority || 'ROUTINE';
      document.getElementById('eStatus').value = appt.status || 'SCHEDULED';
      document.getElementById('eReason').value = appt.reason || '';
      document.getElementById('eNotes').value = appt.notes || '';

      // Set room
      const roomSelect = document.getElementById('eRoom');
      if (roomSelect) roomSelect.value = appt.treatmentRoom || '';

      // Close detail modal and open edit modal
      Modal.close('apptDetailModal');
      Modal.open('editAppointmentModal');
    } catch (err) {
      Toast.show('Failed to load appointment for editing', 'error');
    }
  }

  async function updateAppointment(e) {
    e.preventDefault();

    const apptId = document.getElementById('eApptId')?.value;
    if (!apptId) return;

    const dentistId = document.getElementById('eDentistId')?.value;
    const startTime = document.getElementById('eStartTime')?.value;
    const endTime = document.getElementById('eEndTime')?.value;
    const reason = document.getElementById('eReason')?.value;
    const priority = document.getElementById('ePriority')?.value;
    const treatmentRoom = document.getElementById('eRoom')?.value || null;
    const notes = document.getElementById('eNotes')?.value?.trim() || null;

    if (!dentistId || !startTime || !endTime) {
      Toast.show('Please fill in all required fields', 'error');
      return;
    }

    const start = new Date(startTime);
    if (start < new Date()) {
      Toast.show("Appointment start time cannot be in the past.", "error");
      return;
    }

    const end = new Date(endTime);

    const outsideHours = isOutOfWorkingHoursRange(startTime, endTime);

    try {
      // We need the patientId — get it from the hidden appointment
      const currentAppt = await API.get(`/appointments/${apptId}`);

      await API.put(`/appointments/${apptId}`, {
        patientId: currentAppt.patientId,
        dentistId,
        startTime: formatLocalDateTimeForApi(start),
        endTime: formatLocalDateTimeForApi(end),
        reason,
        priority,
        treatmentRoom,
        notes,
        isEmergency: outsideHours,
        emergencyReason: outsideHours ? 'Out of working hours edit' : null,
      });

      Toast.show('Appointment updated successfully!', 'success');
      Modal.close('editAppointmentModal');
      loadAppointments();
    } catch (err) {
      // Error already displayed by API
    }
  }

  // ── Reassign Appointment ──

  async function openReassignModal() {
    if (!currentAppointmentId) return;

    // Load dentists into the reassign modal select
    try {
      const dentists = await API.staff.getDentists();
      const select = document.getElementById('reassignDentistId');
      if (select) {
        select.innerHTML =
          '<option value="">Select Dentist\u2026</option>' +
          dentists
            .map(
              (d) =>
                `<option value="${d.id}">Dr. ${Utils.escapeHtml(d.firstName)} ${Utils.escapeHtml(d.lastName)}</option>`,
            )
            .join('');
      }
      Modal.close('apptDetailModal');
      Modal.open('reassignApptModal');
    } catch (err) {
      Toast.show('Failed to load dentists list', 'error');
    }
  }

  async function submitReassign() {
    if (!currentAppointmentId) return;

    const newDentistId = document.getElementById('reassignDentistId')?.value;
    if (!newDentistId) {
      Toast.show('Please select a dentist', 'warning');
      return;
    }

    try {
      await API.put(`/appointments/${currentAppointmentId}/reassign`, {
        dentistId: newDentistId,
      });
      Toast.show('Appointment reassigned successfully!', 'success');
      Modal.close('reassignApptModal');
      loadAppointments();
    } catch (err) {
      // Error already displayed by API
    }
  }

  // Public API
  return {
    openBookModal,
    onCellClick,
    showAppointmentDetails,
    cancelAppointment,
    updateStatus,
    switchView,
    prevWeek,
    nextWeek,
    today,
    bookAppointment,
    loadAppointments,
    selectPatient,
    openEditFromDetail,
    updateAppointment,
    openReassignModal,
    submitReassign,
    updateStatusFromDetails,
  };
})();

// Expose to global scope for inline event handlers
window.ApptPage = ApptPage;