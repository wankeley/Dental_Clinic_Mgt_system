/**
 * DentaFlow — Shell Application Logic
 * Handles sidebar toggle, navigation, mobile menu, shared UI behaviors,
 * dark mode, global search / Ctrl+K command palette, quick actions,
 * and live notification bell polling.
 */
// Apply saved theme immediately to avoid white flash
(function applyInitialTheme() {
    try {
        const saved = localStorage.getItem("dentaflow_theme");
        if (saved === "dark") {
            document.documentElement.setAttribute("data-theme", "dark");
        }
    } catch (_) {}
})();

document.addEventListener("DOMContentLoaded", () => {
    loadSidebar();
    // loadCopilot(); // Disabled AI floating button for now
    initHeaderUtilities();
    initNotificationBell();
    // initCrossPageAppointmentDueNotifier(); // Replaced with new persistent notification system
    loadAppointmentNotificationSystem();
});

async function loadAppointmentNotificationSystem() {
    // Load SockJS and STOMP libraries for WebSocket support
    if (!window.SockJS) {
        const sockjsScript = document.createElement('script');
        sockjsScript.src = 'https://cdnjs.cloudflare.com/ajax/libs/sockjs-client/1.6.1/sockjs.min.js';
        sockjsScript.async = true;
        document.head.appendChild(sockjsScript);
    }

    if (!window.Stomp) {
        const stompScript = document.createElement('script');
        stompScript.src = 'https://cdnjs.cloudflare.com/ajax/libs/stomp.js/2.3.3/stomp.min.js';
        stompScript.async = true;
        document.head.appendChild(stompScript);
    }

    // Wait for libraries to load before loading the notification system
    const checkLibraries = setInterval(() => {
        if (window.SockJS && window.Stomp) {
            clearInterval(checkLibraries);
            // Load the new persistent appointment notification system
            const script = document.createElement('script');
            script.src = '/js/appointment-notifications.js';
            script.async = true;
            document.head.appendChild(script);
        }
    }, 100);

    // Stop checking after 5 seconds
    setTimeout(() => clearInterval(checkLibraries), 5000);
}

async function loadSidebar() {
    const sidebarEl = document.getElementById("sidebar");
    if (!sidebarEl) return;
    try {
        // Determine which sidebar to load based on user role
        let sidebarPath = "/components/sidebar.html";

        // Ensure authService is initialized before checking roles
        if (window.authService) {
            if (!window.authService.initialized) {
                await window.authService.init();
            }

            // Check if user is a dental assistant (not admin)
            if (window.authService.hasRole('DENTAL_ASSISTANT') &&
                !window.authService.hasRole('SUPER_ADMIN') &&
                !window.authService.hasRole('CLINIC_ADMIN')) {
                sidebarPath = "/components/sidebar-dental-assistant.html";
            }
        }

        const response = await fetch(sidebarPath);
        if (!response.ok) throw new Error("Failed to load sidebar component");
        const html = await response.text();
        sidebarEl.innerHTML = html;
        initSidebar();
        initNavHighlight();

        if (window.authService) {
            window.authService.applyPermissionFilters();
            updateAvatars();
        }
    } catch (e) {
        console.error("Error loading sidebar:", e);
    }
}

function updateAvatars() {
    if (!window.authService) return;
    const user = window.authService.getCurrentUser();
    if (!user) return;

    const initials = (((user.firstName || '')[0] || '') + ((user.lastName || '')[0] || '')).toUpperCase() || 'U';
    document.querySelectorAll('.header-avatar').forEach(el => {
        el.textContent = initials;
    });
}

async function loadCopilot() {
    try {
        const response = await fetch("/components/copilot.html");
        if (!response.ok) return; // Silent fail if copilot isn't strictly needed on a simple page
        const html = await response.text();

        const container = document.createElement("div");
        container.innerHTML = html;
        document.body.appendChild(container);

        // Extract script tags from the injected HTML and execute them (innerHTML doesn't auto-run scripts)
        const scripts = container.querySelectorAll("script");
        scripts.forEach((oldScript) => {
            const newScript = document.createElement("script");
            newScript.textContent = oldScript.textContent;
            document.body.appendChild(newScript);
        });
    } catch (e) {
        console.error("Error loading Copilot component:", e);
    }
}

function initSidebar() {
    const sidebar = document.querySelector(".sidebar");
    const toggle = document.querySelector(".top-header__toggle");
    const logoutBtn = document.getElementById("logoutBtn");

    if (toggle && sidebar) {
        toggle.addEventListener("click", () => {
            if (window.innerWidth <= 768) {
                sidebar.classList.toggle("open");
            } else {
                sidebar.classList.toggle("collapsed");
            }
        });
    }

    // Close mobile sidebar on overlay click
    document.addEventListener("click", (e) => {
        if (
            window.innerWidth <= 768 &&
            sidebar &&
            sidebar.classList.contains("open")
        ) {
            if (!sidebar.contains(e.target) && !toggle.contains(e.target)) {
                sidebar.classList.remove("open");
            }
        }
    });

    // Logout handler
    if (logoutBtn) {
        logoutBtn.addEventListener("click", (e) => {
            e.preventDefault();
            localStorage.removeItem("dentaflow_jwt");
            sessionStorage.clear();
            // Use replace to prevent back-button showing cached pages from previous session
            window.location.replace("/login.html");
        });
    }
}

// ─── Notification Bell ────────────────────────────────────────────────────────

/**
 * Initialises the notification bell in the top header.
 * Fetches unread notifications from GET /api/notifications/mine and
 * renders a dropdown.  Re-polls every 60 seconds while the page is open.
 */
async function initNotificationBell() {
    // Find (or create) the notification bell button already present in headers
    const bell = document.querySelector(
        ".header-icon-btn[title='Notifications']",
    );
    if (!bell) return;

    // Replace the static bell with an interactive wrapper
    bell.style.position = "relative";
    bell.style.cursor = "pointer";

    // Badge element (dot becomes a count bubble when there are unread items)
    let badge = bell.querySelector(".notif-count-badge");
    if (!badge) {
        badge = document.createElement("span");
        badge.className = "notif-count-badge";
        badge.style.cssText =
            "display:none;position:absolute;top:-4px;right:-4px;background:var(--danger);" +
            "color:#fff;border-radius:50%;min-width:18px;height:18px;font-size:0.65rem;" +
            "font-weight:700;line-height:18px;text-align:center;padding:0 3px;";
        bell.appendChild(badge);
    }

    // Dropdown panel
    let dropdown = document.getElementById("notifDropdown");
    if (!dropdown) {
        dropdown = document.createElement("div");
        dropdown.id = "notifDropdown";
        dropdown.style.cssText =
            "display:none;position:absolute;top:calc(100% + 8px);right:0;" +
            "background:var(--bg-card);border:1px solid rgba(0,0,0,0.1);" +
            "border-radius:var(--radius-lg);min-width:340px;max-width:380px;" +
            "box-shadow:0 8px 24px rgba(0,0,0,0.12);z-index:1000;overflow:hidden;";
        bell.appendChild(dropdown);
    }

    // Toggle dropdown on bell click
    bell.addEventListener("click", async (e) => {
        e.stopPropagation();
        const isOpen = dropdown.style.display === "block";
        if (isOpen) {
            dropdown.style.display = "none";
        } else {
            await fetchAndRenderNotifications(badge, dropdown);
            dropdown.style.display = "block";
        }
    });

    // Close when clicking outside
    document.addEventListener("click", () => {
        if (dropdown) dropdown.style.display = "none";
    });

    // Initial fetch + poll every 60 s
    await fetchAndRenderNotifications(badge, dropdown);
    setInterval(() => fetchAndRenderNotifications(badge, dropdown), 60000);
}

// Use sessionStorage to persist seen notification IDs across page navigations
const SEEN_NOTIFS_KEY = 'dentaflow_seen_notif_ids';

function getSeenNotifIds() {
    try {
        const stored = sessionStorage.getItem(SEEN_NOTIFS_KEY);
        return stored ? new Set(JSON.parse(stored)) : new Set();
    } catch (e) {
        return new Set();
    }
}

function addSeenNotifId(id) {
    try {
        const seen = getSeenNotifIds();
        seen.add(id);
        sessionStorage.setItem(SEEN_NOTIFS_KEY, JSON.stringify([...seen]));
    } catch (e) { }
}

async function fetchAndRenderNotifications(badge, dropdown) {
    try {
        const token = localStorage.getItem("dentaflow_jwt");
        if (!token) return;

        const res = await fetch("/api/notifications/mine", {
            headers: { Authorization: `Bearer ${token}` },
        });
        if (!res.ok) return;

        const json = await res.json();
        const notifications = json.data || [];

        const seenIds = getSeenNotifIds();

        // Show toast for NEW notifications only (not seen before in this session)
        if (typeof NotificationToast !== 'undefined') {
            notifications.forEach(n => {
                if (!seenIds.has(n.id)) {
                    addSeenNotifId(n.id);
                    // Only show toast if dropdown is NOT open (user isn't looking at notifications)
                    if (dropdown && dropdown.style.display !== 'block') {
                        const iconMap = {
                            APPOINTMENT_REMINDER: '📅',
                            LOW_STOCK_ALERT: '📦',
                            EXPIRING_BATCH_ALERT: '⚠️',
                            SYSTEM_ALERT: '🔔',
                        };
                        NotificationToast.show(
                            n.title || 'Notification',
                            n.message || '', {
                            type: n.type === 'LOW_STOCK_ALERT' || n.type === 'EXPIRING_BATCH_ALERT' ? 'warning' : 'info',
                            icon: iconMap[n.type] || '🔔',
                            actionUrl: n.actionUrl,
                            notificationId: n.id,
                            duration: 10000,
                        }
                        );
                    }
                }
            });
        } else {
            // Fallback: just track IDs
            notifications.forEach(n => addSeenNotifId(n.id));
        }

        // Update badge
        if (notifications.length > 0) {
            badge.textContent =
                notifications.length > 9 ? "9+" : notifications.length;
            badge.style.display = "inline-block";
        } else {
            badge.style.display = "none";
        }

        // Build dropdown HTML
        const headerHtml = `
      <div style="padding:12px 16px;border-bottom:1px solid rgba(0,0,0,0.06);
                  display:flex;justify-content:space-between;align-items:center;">
        <span style="font-weight:700;font-size:0.95rem;">Notifications</span>
        ${notifications.length > 0
                ? `<button id="markAllReadBtn" style="font-size:0.78rem;color:var(--primary);
               background:none;border:none;cursor:pointer;font-weight:600;">
               Mark all read
             </button>`
                : ""
            }
      </div>`;

        const itemsHtml =
            notifications.length === 0
                ? `<div style="padding:24px 16px;text-align:center;color:var(--text-secondary);font-size:0.85rem;">
           🔔 No new notifications
         </div>`
                : notifications
                    .slice(0, 10)
                    .map((n) => {
                        const iconMap = {
                            APPOINTMENT_REMINDER: "📅",
                            LOW_STOCK_ALERT: "📦",
                            EXPIRING_BATCH_ALERT: "⚠️",
                            SYSTEM_ALERT: "🔔",
                        };
                        const icon = iconMap[n.type] || "🔔";
                        const timeAgo = _timeAgo(n.createdAt);
                        return `
            <div class="notif-item" data-id="${n.id}"
                 onclick="handleNotifClick('${n.id}','${n.actionUrl || ""}')"
                 style="padding:12px 16px;border-bottom:1px solid rgba(0,0,0,0.04);
                        cursor:pointer;transition:background 150ms;display:flex;gap:10px;
                        background:rgba(108,99,255,0.04);"
                 onmouseover="this.style.background='var(--bg-input)'"
                 onmouseout="this.style.background='rgba(108,99,255,0.04)'">
              <div style="font-size:1.3rem;line-height:1.4;">${icon}</div>
              <div style="flex:1;min-width:0;">
                <div style="font-weight:600;font-size:0.85rem;
                            white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">
                  ${_escapeHtml(n.title || "Notification")}
                </div>
                <div style="font-size:0.78rem;color:var(--text-secondary);margin-top:2px;
                            display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;
                            overflow:hidden;">
                  ${_escapeHtml(n.message || "")}
                </div>
                <div style="font-size:0.72rem;color:var(--text-tertiary);margin-top:4px;">
                  ${timeAgo}
                </div>
              </div>
            </div>`;
                    })
                    .join("");

        dropdown.innerHTML =
            headerHtml +
            `<div style="max-height:360px;overflow-y:auto;">${itemsHtml}</div>`;

        // Wire mark-all-read
        const markAllBtn = dropdown.querySelector("#markAllReadBtn");
        if (markAllBtn) {
            markAllBtn.addEventListener("click", async (e) => {
                e.stopPropagation();
                await fetch("/api/notifications/mine/read-all", {
                    method: "PUT",
                    headers: {
                        Authorization: `Bearer ${localStorage.getItem("dentaflow_jwt")}`,
                    },
                });
                badge.style.display = "none";
                badge.textContent = "";
                dropdown.style.display = "none";
                await fetchAndRenderNotifications(badge, dropdown);
            });
        }
    } catch (err) {
        console.warn("Notification fetch failed:", err);
    }
}

const DUE_APPTS_SESSION_KEY = 'dentaflow_due_appt_ids';

function getSeenDueAppointmentIds() {
    try {
        const stored = sessionStorage.getItem(DUE_APPTS_SESSION_KEY);
        return stored ? new Set(JSON.parse(stored)) : new Set();
    } catch (e) {
        return new Set();
    }
}

function markDueAppointmentSeen(id) {
    try {
        const seen = getSeenDueAppointmentIds();
        seen.add(id);
        sessionStorage.setItem(DUE_APPTS_SESSION_KEY, JSON.stringify([...seen]));
    } catch (e) { }
}

function formatLocalDateTimeForApi(date) {
    const pad = (n) => String(n).padStart(2, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}

async function initCrossPageAppointmentDueNotifier() {
    await checkCrossPageDueAppointments();
    setInterval(checkCrossPageDueAppointments, 60000);
}

async function checkCrossPageDueAppointments() {
    const token = localStorage.getItem("dentaflow_jwt");
    if (!token) return;

    try {
        let appointments = [];
        const isDentist = window.authService && window.authService.isDentist() && !window.authService.isSuperAdmin() && !window.authService.isClinicAdmin() && !window.authService.isReceptionist();

        if (isDentist) {
            appointments = await API.appointments.getMyTodayAppointments();
        } else {
            const now = new Date();
            const startOfDay = new Date(now);
            startOfDay.setHours(0, 0, 0, 0);
            const endOfDay = new Date(now);
            endOfDay.setHours(23, 59, 59, 999);

            const params = {
                from: formatLocalDateTimeForApi(startOfDay),
                to: formatLocalDateTimeForApi(endOfDay),
                size: 200,
                page: 0
            };
            const res = await API.appointments.getAppointments(params);
            appointments = res.content || [];
        }

        if (!Array.isArray(appointments)) return;

        const seenIds = getSeenDueAppointmentIds();

        const now = new Date();
        appointments.forEach(appt => {
            if (!appt.id || !appt.startTime) return;
            if (seenIds.has(String(appt.id))) return;

            // Only fire for SCHEDULED or CONFIRMED appointments
            const actionableStatuses = ['SCHEDULED', 'CONFIRMED', 'WAITING'];
            if (!actionableStatuses.includes(appt.status)) return;

            const startTime = new Date(appt.startTime);
            const diffMinutes = (startTime - now) / 60000;

            // Notify if appointment is within the next 5 minutes (or up to 5 min overdue)
            if (diffMinutes <= 5 && diffMinutes >= -5) {
                markDueAppointmentSeen(String(appt.id));

                if (typeof Toast !== 'undefined') {
                    const patientName = appt.patientName || 'Patient';
                    const timeStr = startTime.toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit', hour12: true });
                    const msg = diffMinutes > 0
                        ? `${patientName} is due in ${Math.round(diffMinutes)} min (${timeStr})`
                        : `${patientName} was due at ${timeStr}`;
                    Toast.show(msg, 'warning', 8000);
                }
            }
        });
    } catch (err) {
        console.warn('Cross-page appointment notifier error:', err);
    }
}

// ─── Nav Highlight ────────────────────────────────────────────────────────────

/**
 * Marks the sidebar link that matches the current page as active.
 * Runs after the sidebar HTML is injected into the DOM.
 */
function initNavHighlight() {
    const currentPath = window.location.pathname;
    document.querySelectorAll('.sidebar__link').forEach(link => {
        const href = link.getAttribute('href');
        if (!href) return;
        // Exact match or the link's path is the current path
        if (currentPath === href || currentPath.endsWith(href)) {
            link.classList.add('active');
        } else {
            link.classList.remove('active');
        }
    });
}

// ─── Notification Click Handler ───────────────────────────────────────────────

/**
 * Called when a notification item in the dropdown is clicked.
 * Marks it read on the server then navigates to the action URL if present.
 */
async function handleNotifClick(id, actionUrl) {
    try {
        const token = localStorage.getItem('dentaflow_jwt');
        if (token && id) {
            await fetch(`/api/notifications/${id}/read`, {
                method: 'PUT',
                headers: { Authorization: `Bearer ${token}` }
            });
        }
    } catch (e) {
        // Non-critical — navigate anyway
    }
    if (actionUrl && actionUrl !== 'null' && actionUrl !== 'undefined') {
        window.location.href = actionUrl;
    }
}

// ─── Shared Utility Helpers ───────────────────────────────────────────────────

/**
 * Returns a human-readable relative time string (e.g. "5 min ago", "2 hr ago").
 * Used in the notification bell dropdown.
 */
function _timeAgo(dateStr) {
    if (!dateStr) return '';
    try {
        const diff = Date.now() - new Date(dateStr).getTime();
        const minutes = Math.floor(diff / 60000);
        if (minutes < 1) return 'Just now';
        if (minutes < 60) return `${minutes} min ago`;
        const hours = Math.floor(minutes / 60);
        if (hours < 24) return `${hours} hr ago`;
        const days = Math.floor(hours / 24);
        return `${days}d ago`;
    } catch (e) {
        return '';
    }
}

/**
 * Escapes HTML special characters to prevent XSS when injecting
 * user-supplied content into innerHTML.
 */
function _escapeHtml(str) {
    if (!str) return '';
    return String(str)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

// ─── Modern Header Utilities: Dark Mode, Quick Actions (+), Ctrl+K Palette ──

function initHeaderUtilities() {
    const headerRight = document.querySelector(".top-header__right");
    if (!headerRight || headerRight.dataset.modernInit) return;
    headerRight.dataset.modernInit = "1";

    // 1. Global Search / Ctrl+K trigger button
    const searchBtn = document.createElement("button");
    searchBtn.type = "button";
    searchBtn.className = "cmdk-trigger";
    searchBtn.title = "Search patients & pages (Ctrl+K)";
    searchBtn.innerHTML = `
        <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <circle cx="11" cy="11" r="8"/><line x1="21" y1="21" x2="16.65" y2="16.65"/>
        </svg>
        <span class="cmdk-trigger__text">Search…</span>
        <kbd>Ctrl K</kbd>`;
    searchBtn.addEventListener("click", () => CommandPalette.open());

    // 2. Quick-Action (+) Menu
    const qaWrap = document.createElement("div");
    qaWrap.className = "qa-wrap";
    qaWrap.innerHTML = `
        <button type="button" class="qa-btn" id="quickActionBtn" title="Quick Actions">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5">
                <line x1="12" y1="5" x2="12" y2="19"/><line x1="5" y1="12" x2="19" y2="12"/>
            </svg>
        </button>
        <div class="qa-menu" id="quickActionMenu">
            <div class="qa-menu__title">Quick Actions</div>
            <a href="/patients.html?action=new" class="qa-item" data-permission="PATIENT_EDIT"><span>👤</span> Register Patient</a>
            <a href="/appointments.html" class="qa-item" data-any-role="SUPER_ADMIN,CLINIC_ADMIN,RECEPTIONIST"><span>📅</span> Book Appointment</a>
            <a href="/waiting-room.html" class="qa-item" data-any-role="SUPER_ADMIN,CLINIC_ADMIN,RECEPTIONIST,DENTAL_ASSISTANT"><span>🪑</span> Waiting Room / Walk-In</a>
            <a href="/recalls.html" class="qa-item" data-any-role="SUPER_ADMIN,CLINIC_ADMIN,RECEPTIONIST,DENTIST"><span>🔔</span> Recall Follow-Ups</a>
            <a href="/invoice-create.html" class="qa-item" data-permission="BILLING_EDIT"><span>🧾</span> Create Invoice</a>
        </div>`;

    // 3. Dark Mode Toggle
    const themeBtn = document.createElement("button");
    themeBtn.type = "button";
    themeBtn.className = "header-icon-btn";
    themeBtn.id = "themeToggleBtn";
    themeBtn.title = "Toggle Dark Mode";
    const renderThemeIcon = () => {
        const isDark = document.documentElement.getAttribute("data-theme") === "dark";
        themeBtn.innerHTML = isDark
            ? `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="5"/><line x1="12" y1="1" x2="12" y2="3"/><line x1="12" y1="21" x2="12" y2="23"/><line x1="4.22" y1="4.22" x2="5.64" y2="5.64"/><line x1="18.36" y1="18.36" x2="19.78" y2="19.78"/><line x1="1" y1="12" x2="3" y2="12"/><line x1="21" y1="12" x2="23" y2="12"/><line x1="4.22" y1="19.78" x2="5.64" y2="18.36"/><line x1="18.36" y1="5.64" x2="19.78" y2="4.22"/></svg>`
            : `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 12.79A9 9 0 1111.21 3 7 7 0 0021 12.79z"/></svg>`;
    };
    renderThemeIcon();
    themeBtn.addEventListener("click", () => {
        const next = document.documentElement.getAttribute("data-theme") === "dark" ? "light" : "dark";
        if (next === "dark") {
            document.documentElement.setAttribute("data-theme", "dark");
        } else {
            document.documentElement.removeAttribute("data-theme");
        }
        try { localStorage.setItem("dentaflow_theme", next); } catch (_) {}
        renderThemeIcon();
    });

    headerRight.insertBefore(themeBtn, headerRight.firstChild);
    headerRight.insertBefore(qaWrap, headerRight.firstChild);
    headerRight.insertBefore(searchBtn, headerRight.firstChild);

    // Wire Quick Action dropdown
    const qaBtn = qaWrap.querySelector("#quickActionBtn");
    const qaMenu = qaWrap.querySelector("#quickActionMenu");
    qaBtn.addEventListener("click", (e) => {
        e.stopPropagation();
        if (window.authService) window.authService.applyPermissionFilters();
        qaMenu.classList.toggle("open");
    });
    document.addEventListener("click", () => qaMenu.classList.remove("open"));

    // Keyboard shortcuts: Ctrl+K / Cmd+K opens Command Palette
    document.addEventListener("keydown", (e) => {
        if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") {
            e.preventDefault();
            CommandPalette.toggle();
        }
    });
}

const CommandPalette = (() => {
    const NAV_ITEMS = [
        { label: "Dashboard", url: "/index.html", icon: "🏠", sub: "Home overview" },
        { label: "Patients", url: "/patients.html", icon: "👥", sub: "Search & register patients", perm: "PATIENT_VIEW" },
        { label: "Appointments", url: "/appointments.html", icon: "📅", sub: "Calendar & scheduling", roles: ["SUPER_ADMIN", "CLINIC_ADMIN", "RECEPTIONIST"] },
        { label: "Waiting Room", url: "/waiting-room.html", icon: "🪑", sub: "Live queue & walk-ins", roles: ["SUPER_ADMIN", "CLINIC_ADMIN", "RECEPTIONIST", "DENTAL_ASSISTANT"] },
        { label: "Recall List", url: "/recalls.html", icon: "🔔", sub: "Patients due for 6-month check-up", roles: ["SUPER_ADMIN", "CLINIC_ADMIN", "RECEPTIONIST", "DENTIST"] },
        { label: "Clinical Notes", url: "/clinical-notes.html", icon: "📝", sub: "Clinical documentation", perm: "CLINICAL_VIEW" },
        { label: "Visit Summaries", url: "/visit-summary.html", icon: "📋", sub: "After-visit summaries", perm: "VISIT_SUMMARY_VIEW" },
        { label: "Documents", url: "/documents.html", icon: "📁", sub: "X-rays & attachments", perm: "DOCUMENT_VIEW" },
        { label: "Billing & Payments", url: "/billing.html", icon: "💳", sub: "Invoices & receipts", roles: ["SUPER_ADMIN", "CLINIC_ADMIN"] },
        { label: "Invoices", url: "/billing-receptionist.html", icon: "🧾", sub: "Receptionist billing", roles: ["RECEPTIONIST"] },
        { label: "Inventory", url: "/inventory.html", icon: "📦", sub: "Supplies & stock levels", perm: "INVENTORY_VIEW" },
        { label: "Analytics & AI", url: "/analytics.html", icon: "📊", sub: "Clinic KPIs & insights", perm: "REPORT_VIEW" },
        { label: "Settings", url: "/settings.html", icon: "⚙️", sub: "Clinic configuration & users", roles: ["SUPER_ADMIN", "CLINIC_ADMIN"] },
    ];

    let overlay = null;
    let input = null;
    let resultsEl = null;
    let activeIdx = 0;
    let flatItems = [];
    let searchTimer = null;

    function build() {
        if (overlay) return;
        overlay = document.createElement("div");
        overlay.className = "cmdk-overlay";
        overlay.innerHTML = `
        <div class="cmdk-dialog" role="dialog" aria-label="Command Palette">
            <div class="cmdk-input-wrap">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                    <circle cx="11" cy="11" r="8"/><line x1="21" y1="21" x2="16.65" y2="16.65"/>
                </svg>
                <input id="cmdkInput" type="text" placeholder="Search patients by name, phone, MRN — or jump to a page…" autocomplete="off" />
                <kbd>ESC</kbd>
            </div>
            <div class="cmdk-results" id="cmdkResults"></div>
            <div class="cmdk-footer">
                <span><kbd>↑</kbd><kbd>↓</kbd> Navigate</span>
                <span><kbd>↵</kbd> Open</span>
                <span><kbd>ESC</kbd> Close</span>
            </div>
        </div>`;
        document.body.appendChild(overlay);
        input = overlay.querySelector("#cmdkInput");
        resultsEl = overlay.querySelector("#cmdkResults");

        overlay.addEventListener("click", (e) => {
            if (e.target === overlay) close();
        });
        input.addEventListener("input", () => {
            activeIdx = 0;
            clearTimeout(searchTimer);
            const q = input.value.trim();
            renderResults(q, []);
            if (q.length >= 2) {
                searchTimer = setTimeout(() => searchPatients(q), 180);
            }
        });
        input.addEventListener("keydown", (e) => {
            if (e.key === "Escape") { close(); return; }
            if (e.key === "ArrowDown") { e.preventDefault(); move(1); }
            else if (e.key === "ArrowUp") { e.preventDefault(); move(-1); }
            else if (e.key === "Enter" && flatItems[activeIdx]) {
                e.preventDefault();
                window.location.href = flatItems[activeIdx].url;
            }
        });
    }

    function allowedNav() {
        const auth = window.authService;
        return NAV_ITEMS.filter((item) => {
            if (!auth) return true;
            if (item.perm && !auth.hasPermission(item.perm) && !auth.isSuperAdmin()) return false;
            if (item.roles && !auth.hasAnyRole(...item.roles)) return false;
            return true;
        });
    }

    async function searchPatients(q) {
        try {
            const data = await API.get(`/patients?keyword=${encodeURIComponent(q)}&size=6&page=0`, { silent: true });
            const patients = (data && data.content) || [];
            if (input && input.value.trim() === q) {
                renderResults(q, patients);
            }
        } catch (_) { /* silent */ }
    }

    function renderResults(q, patients) {
        const lower = q.toLowerCase();
        const pages = allowedNav().filter((n) => !lower || n.label.toLowerCase().includes(lower) || n.sub.toLowerCase().includes(lower));
        flatItems = [];
        let html = "";

        if (patients.length) {
            html += `<div class="cmdk-group">Patients</div>`;
            patients.forEach((p) => {
                const idx = flatItems.length;
                const name = `${p.firstName || ""} ${p.lastName || ""}`.trim();
                const url = `/patient-detail.html?id=${p.id}`;
                flatItems.push({ url });
                html += `
                <a href="${url}" class="cmdk-item ${idx === activeIdx ? "active" : ""}" data-idx="${idx}">
                    <span class="cmdk-item__icon">👤</span>
                    <div class="cmdk-item__main">
                        <div class="cmdk-item__title">
                            ${_escapeHtml(name)}
                            ${p.mrn ? `<span class="cmdk-mrn">${_escapeHtml(p.mrn)}</span>` : ""}
                            ${p.medicalAlert ? `<span class="badge badge-danger" style="font-size:0.65rem;padding:1px 5px;">⚠ Alert</span>` : ""}
                        </div>
                        <div class="cmdk-item__sub">${_escapeHtml(p.phone || "")}${p.email ? " · " + _escapeHtml(p.email) : ""}</div>
                    </div>
                </a>`;
            });
        }

        if (pages.length) {
            html += `<div class="cmdk-group">Pages</div>`;
            pages.slice(0, 8).forEach((n) => {
                const idx = flatItems.length;
                flatItems.push({ url: n.url });
                html += `
                <a href="${n.url}" class="cmdk-item ${idx === activeIdx ? "active" : ""}" data-idx="${idx}">
                    <span class="cmdk-item__icon">${n.icon}</span>
                    <div class="cmdk-item__main">
                        <div class="cmdk-item__title">${_escapeHtml(n.label)}</div>
                        <div class="cmdk-item__sub">${_escapeHtml(n.sub)}</div>
                    </div>
                </a>`;
            });
        }

        if (!flatItems.length) {
            html = `<div class="cmdk-empty">No matching patients or pages for "${_escapeHtml(q)}"</div>`;
        }
        resultsEl.innerHTML = html;
        resultsEl.querySelectorAll(".cmdk-item").forEach((el) => {
            el.addEventListener("mouseenter", () => {
                activeIdx = Number(el.dataset.idx);
                updateActive();
            });
        });
    }

    function move(delta) {
        if (!flatItems.length) return;
        activeIdx = (activeIdx + delta + flatItems.length) % flatItems.length;
        updateActive();
    }

    function updateActive() {
        resultsEl.querySelectorAll(".cmdk-item").forEach((el) => {
            const on = Number(el.dataset.idx) === activeIdx;
            el.classList.toggle("active", on);
            if (on) el.scrollIntoView({ block: "nearest" });
        });
    }

    function open() {
        build();
        overlay.classList.add("open");
        input.value = "";
        activeIdx = 0;
        renderResults("", []);
        setTimeout(() => input.focus(), 20);
    }

    function close() {
        if (overlay) overlay.classList.remove("open");
    }

    function toggle() {
        if (overlay && overlay.classList.contains("open")) close();
        else open();
    }

    return { open, close, toggle };
})();
window.CommandPalette = CommandPalette;