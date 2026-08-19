/**
 * DentaFlow — Settings Page Logic
 * Handles user management, roles display, audit logs, and clinic settings.
 */
const Settings = {
        // ── State ──────────────────────────────────────────────────────────────────
        currentTab: "users",
        users: [],
        roles: [],
        procedures: [],
        rooms: [],
        editingUserId: null,
        editingProcedureId: null,
        editingRoomId: null,
        auditPage: 0,
        auditTotalPages: 0,
        auditTotalElements: 0,
        auditFilters: { username: "", action: "", entityType: "" },
        branches: [],
        currentBranchId: null,
        editingBranchId: null,
        inventoryItems: [],

        // ── Internal PATCH helper ──────────────────────────────────────────────────
        // The shared API client exposes get/post/put/delete only. Several settings
        // endpoints are HTTP PATCH, so we build a thin wrapper here that reuses the
        // same base-URL, auth token, and response-shape assumptions.
        async _patch(endpoint, body) {
            const token = API.getToken();
            const res = await fetch(`/api${endpoint}`, {
                method: "PATCH",
                headers: {
                    "Content-Type": "application/json",
                    ...(token ? { Authorization: `Bearer ${token}` } : {}),
                },
                body: body !== undefined ? JSON.stringify(body) : undefined,
            });

            if (res.status === 401) {
                localStorage.removeItem("dentaflow_jwt");
                window.location.href = "/login.html";
                return null;
            }

            const json = await res.json();
            if (!json.success) {
                Toast.show(json.message || "Request failed", "error");
                throw new Error(json.message || "Request failed");
            }
            return json.data;
        },

        // ── Init ───────────────────────────────────────────────────────────────────
        async init() {
            // Wire up tab buttons
            document.querySelectorAll(".settings-tab-btn[data-tab]").forEach((btn) => {
                btn.addEventListener("click", () => {
                    document
                        .querySelectorAll(".settings-tab-btn")
                        .forEach((b) => b.classList.remove("active"));
                    btn.classList.add("active");
                    Settings.switchTab(btn.dataset.tab);
                });
            });

            this.attachEventListeners();
            await this.loadHubStats();
        },

        // ── Navigation ─────────────────────────────────────────────────────────────
        showHub() {
            const container = document.getElementById("settingsContainer");
            if (container) {
                container.classList.remove("detail-mode");
                container.classList.add("hub-mode");
            }
            this.loadHubStats();
        },

        async loadHubStats() {
            try {
                // Populate User Count
                const users = await API.get("/admin/users");
                const userCountEl = document.getElementById("hub-user-count");
                if (userCountEl) {
                    userCountEl.textContent = `${users.length || 0} Staff Members`;
                }

                // Populate Procedure Count
                const procedures = await API.get("/settings/procedures");
                const procCountEl = document.getElementById("hub-procedure-count");
                if (procCountEl) {
                    procCountEl.textContent = `${procedures.length || 0} Active Items`;
                }
            } catch (err) {
                console.warn("Failed to load hub stats", err);
            }
        },

        // ── Tab Switching ──────────────────────────────────────────────────────────
        switchTab(tabName) {
            this.currentTab = tabName;

            const container = document.getElementById("settingsContainer");
            if (container) {
                container.classList.remove("hub-mode");
                container.classList.add("detail-mode");
            }

            // Sync sidebar buttons
            document.querySelectorAll(".settings-tab-btn").forEach(btn => {
                btn.classList.toggle("active", btn.dataset.tab === tabName);
            });

            document
                .querySelectorAll(".settings-tab-pane[data-pane]")
                .forEach((pane) => {
                    pane.classList.toggle("active", pane.dataset.pane === tabName);
                });

            switch (tabName) {
                case "users":
                    this.loadUsers();
                    break;
                case "roles":
                    this.loadRoles();
                    break;
                case "procedures":
                    this.loadProcedures();
                    break;
                case "rooms":
                    this.loadRooms();
                    break;
                case "audit":
                    this.loadAuditLogs(0);
                    break;
            }
        },

        // ────────────────────────────────────────────────────────────────────────────
        //  USERS
        // ────────────────────────────────────────────────────────────────────────────

        async loadUsers() {
            const tbody = document.getElementById("userTableBody");
            if (!tbody) return;
            tbody.innerHTML = `
      <tr>
        <td colspan="7" style="text-align:center;padding:2rem;color:var(--text-tertiary);">
          Loading users…
        </td>
      </tr>`;
            try {
                const users = await API.get("/admin/users");
                this.users = users || [];
                this._renderUsersTable(this.users);
            } catch (err) {
                tbody.innerHTML = `
        <tr>
          <td colspan="7">
            <div class="empty-state">
              <div class="empty-state__icon">⚠️</div>
              <div class="empty-state__title">Failed to load users</div>
              <div class="empty-state__desc">Please refresh the page and try again.</div>
            </div>
          </td>
        </tr>`;
            }
        },

        _renderUsersTable(users) {
            const tbody = document.getElementById("userTableBody");
            if (!tbody) return;
            if (!users.length) {
                tbody.innerHTML = `
        <tr>
          <td colspan="7">
            <div class="empty-state">
              <div class="empty-state__icon">👤</div>
              <div class="empty-state__title">No users found</div>
              <div class="empty-state__desc">Add a new staff member to get started.</div>
            </div>
          </td>
        </tr>`;
                return;
            }
            tbody.innerHTML = "";
            users.forEach((user) => tbody.appendChild(this.renderUserRow(user)));
        },

        renderUserRow(user) {
            const tr = document.createElement("tr");
            const fullName =
                `${user.firstName || ""} ${user.lastName || ""}`.trim() || "—";

            // ── Status badge ──
            let statusBadge;
            if (user.accountLocked) {
                statusBadge = `<span class="badge badge-danger">Locked</span>`;
            } else if (user.enabled) {
                statusBadge = `<span class="badge badge-success">Active</span>`;
            } else {
                statusBadge = `<span class="badge badge-neutral">Inactive</span>`;
            }

            // ── Primary role badge ──
            const primaryRole = user.roles && user.roles[0] ? user.roles[0].name : null;
            const roleColorMap = {
                SUPER_ADMIN: "danger",
                CLINIC_ADMIN: "warning",
                DENTIST: "info",
                RECEPTIONIST: "success",
                DENTAL_ASSISTANT: "teal",
            };
            const roleBadgeType = primaryRole ?
                roleColorMap[primaryRole] || "neutral" :
                "neutral";
            const roleBadge = primaryRole ?
                `<span class="badge badge-${roleBadgeType}">${Utils.escapeHtml(primaryRole)}</span>` :
                `<span style="color:var(--text-tertiary)">—</span>`;

            // ── Toggle enable/disable button ──
            const toggleBtn = user.enabled ?
                `<button class="btn btn-secondary btn-sm"
             style="font-size:0.75rem;padding:3px 8px;white-space:nowrap;"
             onclick="Settings.toggleUserStatus('${user.id}', false)">
           Disable
         </button>` :
                `<button class="btn btn-secondary btn-sm"
             style="font-size:0.75rem;padding:3px 8px;white-space:nowrap;color:var(--success);"
             onclick="Settings.toggleUserStatus('${user.id}', true)">
           Enable
         </button>`;

            // ── Unlock button (only when locked) ──
            const unlockBtn = user.accountLocked ?
                `<button class="btn btn-secondary btn-sm"
             style="font-size:0.75rem;padding:3px 8px;white-space:nowrap;color:var(--warning);"
             onclick="Settings.unlockUser('${user.id}')">
           Unlock
         </button>` :
                "";

            tr.innerHTML = `
      <td>
        <div class="user-cell">
          <div class="user-cell__avatar">${Utils.getInitials(fullName)}</div>
          <div class="user-cell__info">
            <span class="user-cell__name">${Utils.escapeHtml(fullName)}</span>
            <span class="user-cell__email" style="font-size:0.75rem;color:var(--text-tertiary);">${Utils.escapeHtml(user.email || "—")}</span>
          </div>
        </div>
      </td>
      <td style="font-size:0.85rem;">${Utils.escapeHtml(user.username || "—")}</td>
      <td style="font-size:0.85rem;">${Utils.escapeHtml(user.email || "—")}</td>
      <td>${roleBadge}</td>
      <td>${statusBadge}</td>
      <td style="font-size:0.8rem;white-space:nowrap;">${Utils.formatDateTime(user.createdAt)}</td>
      <td style="text-align:right;">
        <div style="display:flex;gap:5px;align-items:center;justify-content:flex-end;flex-wrap:nowrap;">
          <button class="btn btn-secondary btn-sm"
              style="font-size:0.75rem;padding:3px 8px;white-space:nowrap;"
              onclick="Settings.openEditUserModal('${user.id}')">
            ✏️ Edit
          </button>
          ${toggleBtn}
          ${unlockBtn}
          <button class="btn btn-secondary btn-sm"
              style="font-size:0.75rem;padding:3px 8px;white-space:nowrap;"
              onclick="Settings.openResetPasswordModal('${user.id}', '${Utils.escapeHtml(user.username || "")}')">
            🔑 Reset Pw
          </button>
        </div>
      </td>`;
            return tr;
        },

        async openCreateUserModal() {
            this.editingUserId = null;
            const title = document.getElementById("userModalTitle");
            if (title) title.textContent = "Add New User";

            const usernameEl = document.getElementById("uUsername");
            if (usernameEl) {
                usernameEl.readOnly = false;
                usernameEl.classList.remove("is-readonly");
            }

            // Reset all form inputs
            [
                "uFirstName",
                "uLastName",
                "uUsername",
                "uEmail",
                "uPhone",
                "uPassword",
                "uPasswordConfirm",
            ].forEach((id) => {
                const el = document.getElementById(id);
                if (el) el.value = "";
            });

            // Show password fields for new users
            const pwGroup = document.getElementById("uPasswordGroup");
            if (pwGroup) pwGroup.style.display = "";

            await this.loadRolesIntoSelect();
            Modal.open("userModal");
        },

        async openEditUserModal(id) {
            this.editingUserId = id;
            const title = document.getElementById("userModalTitle");
            if (title) title.textContent = "Edit User";

            // Hide password fields when editing — use Reset Password flow instead
            const pwGroup = document.getElementById("uPasswordGroup");
            if (pwGroup) pwGroup.style.display = "none";

            try {
                const user = await API.get(`/admin/users/${id}`);
                if (!user) return;

                await this.loadRolesIntoSelect();

                document.getElementById("uFirstName").value = user.firstName || "";
                document.getElementById("uLastName").value = user.lastName || "";
                document.getElementById("uEmail").value = user.email || "";
                document.getElementById("uPhone").value = user.phone || "";

                const usernameEl = document.getElementById("uUsername");
                if (usernameEl) {
                    usernameEl.value = user.username || "";
                    usernameEl.readOnly = true;
                    usernameEl.classList.add("is-readonly");
                }

                // Pre-select the user's primary role after options are loaded
                if (user.roles && user.roles.length) {
                    const roleSelect = document.getElementById("uRole");
                    if (roleSelect) roleSelect.value = user.roles[0].name;
                }

                Modal.open("userModal");
            } catch (err) {
                this.editingUserId = null;
                // Error already surfaced by API layer
            }
        },

        async saveUser() {
            const firstName = document.getElementById("uFirstName").value.trim();
            const lastName = document.getElementById("uLastName").value.trim();
            const username = document.getElementById("uUsername").value.trim();
            const email = document.getElementById("uEmail").value.trim();
            const phone = document.getElementById("uPhone").value.trim();
            const roleName = document.getElementById("uRole").value;

            if (!firstName || !lastName || !username || !email) {
                Toast.show(
                    "First name, last name, username and email are all required.",
                    "error",
                );
                return;
            }
            if (!roleName) {
                Toast.show("Please select a role for this user.", "error");
                return;
            }

            const body = {
                firstName,
                lastName,
                username,
                email,
                phone: phone || null,
                roleName: roleName,
            };

            // Validate passwords only when creating
            if (!this.editingUserId) {
                const password = document.getElementById("uPassword").value;
                const confirm = document.getElementById("uPasswordConfirm").value;
                if (!password) {
                    Toast.show("A password is required for new users.", "error");
                    return;
                }
                if (password.length < 8) {
                    Toast.show("Password must be at least 8 characters long.", "error");
                    return;
                }
                if (password !== confirm) {
                    Toast.show("Passwords do not match. Please re-enter.", "error");
                    return;
                }
                body.password = password;
            }

            const btn = document.getElementById("saveUserBtn");
            try {
                if (btn) {
                    btn.disabled = true;
                    btn.textContent = "Saving…";
                }

                if (this.editingUserId) {
                    const updateBody = {
                        firstName,
                        lastName,
                        email,
                        phone: phone || null,
                        roleName,
                    };
                    await API.put(`/admin/users/${this.editingUserId}`, updateBody);
                    Toast.show("User updated successfully.", "success");
                } else {
                    await API.post("/admin/users", body);
                    Toast.show("User created successfully.", "success");
                }

                Modal.close("userModal");
                this.editingUserId = null;
                await this.loadUsers();
                await this.loadHubStats();
            } catch (err) {
                // Error surfaced by API layer
            } finally {
                if (btn) {
                    btn.disabled = false;
                    btn.textContent = "Save User";
                }
            }
        },

        async loadRolesIntoSelect() {
            const select = document.getElementById("uRole");
            if (!select) return;
            try {
                const roles = await API.get("/admin/users/roles");
                this.roles = roles || [];
                select.innerHTML = "<option value=\"\">Select role…</option>";
                this.roles.forEach((role) => {
                    const opt = document.createElement("option");
                    opt.value = role.name;
                    opt.textContent = role.name;
                    select.appendChild(opt);
                });
            } catch (err) {
                console.warn("Failed to load roles", err);
            }
        },

        async toggleUserStatus(id, enable) {
            try {
                await this._patch(`/admin/users/${id}/status?enable=${enable}`);
                Toast.show(
                    enable ? "User enabled successfully." : "User disabled successfully.",
                    "success",
                );
                await this.loadUsers();
            } catch (err) {
                // Error surfaced by API layer
            }
        },

        async unlockUser(id) {
            try {
                await this._patch(`/admin/users/${id}/unlock`);
                Toast.show("Account unlocked successfully.", "success");
                await this.loadUsers();
            } catch (err) {
                // Error surfaced by API layer
            }
        },

        openResetPasswordModal(id, username) {
            const idEl = document.getElementById("rpUserId");
            const nameEl = document.getElementById("rpUsername");
            const pwdEl = document.getElementById("rpNewPassword");
            const confirmEl = document.getElementById("rpConfirmPassword");
            if (idEl) idEl.value = id;
            if (nameEl) nameEl.textContent = username || "—";
            if (pwdEl) pwdEl.value = "";
            if (confirmEl) confirmEl.value = "";
            Modal.open("resetPasswordModal");
        },

        async resetPassword() {
            const userId = document.getElementById("rpUserId")?.value;
            const newPassword = document.getElementById("rpNewPassword")?.value || "";
            const confirm = document.getElementById("rpConfirmPassword")?.value || "";

            if (!newPassword || newPassword.length < 8) {
                Toast.show("Password must be at least 8 characters long.", "error");
                return;
            }
            if (newPassword !== confirm) {
                Toast.show("Passwords do not match. Please re-enter.", "error");
                return;
            }

            const btn = document.getElementById("saveResetPasswordBtn");
            try {
                if (btn) {
                    btn.disabled = true;
                    btn.textContent = "Saving…";
                }
                await API.post("/admin/users/reset-password", {
                    userId,
                    newPassword,
                });
                Toast.show("Password reset successfully.", "success");
                Modal.close("resetPasswordModal");
            } catch (err) {
                // Error surfaced by API layer
            } finally {
                if (btn) {
                    btn.disabled = false;
                    btn.textContent = "Reset Password";
                }
            }
        },

        async loadRoles() {
            const grid = document.getElementById("rolesGrid");
            if (!grid) return;
            grid.innerHTML =
                "<div style=\"padding:2rem;text-align:center;color:var(--text-tertiary);\">Loading roles…</div>";
            try {
                const roles = await API.get("/admin/users/roles");
                this.roles = roles || [];
                if (!this.roles.length) {
                    grid.innerHTML =
                        "<div class=\"empty-state\"><div class=\"empty-state__title\">No roles found</div></div>";
                    return;
                }

                const descriptions = {
                    SUPER_ADMIN: "Full system access and configuration",
                    CLINIC_ADMIN: "Clinic administration and staff management",
                    DENTIST: "Clinical provider access",
                    RECEPTIONIST: "Front desk and scheduling",
                    DENTAL_ASSISTANT: "Clinical support staff",
                };

                grid.innerHTML = this.roles
                    .map((role) => {
                        const perms = (role.permissions || [])
                            .map(
                                (p) =>
                                    `<span class="perm-badge badge badge-neutral">${Utils.escapeHtml(p.name)}</span>`,
                            )
                            .join("");
                        return `
              <div class="role-card">
                <div class="role-card__top">
                  <span class="role-card__name">${Utils.escapeHtml(role.name)}</span>
                  <span class="badge badge-info">${role.userCount || 0} users</span>
                </div>
                <div class="role-card__desc">${Utils.escapeHtml(role.description || descriptions[role.name] || "")}</div>
                <div class="role-card__section-label">Permissions</div>
                <div class="perm-badges">${perms || "<span style=\"color:var(--text-tertiary)\">None</span>"}</div>
              </div>`;
                    })
                    .join("");
            } catch (err) {
                grid.innerHTML =
                    "<div class=\"empty-state\"><div class=\"empty-state__title\">Failed to load roles</div></div>";
            }
        },

        async loadProcedures() {
            const tbody = document.getElementById("procedureTableBody");
            if (!tbody) return;
            tbody.innerHTML =
                "<tr><td colspan=\"4\" style=\"text-align:center;padding:2rem;color:var(--text-tertiary);\">Loading procedures…</td></tr>";
            try {
                const procedures = await API.get("/settings/procedures");
                this.procedures = procedures || [];
                if (!this.procedures.length) {
                    tbody.innerHTML =
                        "<tr><td colspan=\"4\"><div class=\"empty-state\"><div class=\"empty-state__title\">No procedures found</div></div></td></tr>";
                    return;
                }
                tbody.innerHTML = this.procedures
                    .map((proc) => {
                        const price =
                            typeof Currency !== "undefined"
                                ? Currency.format(proc.defaultPrice || 0)
                                : "₵" + parseFloat(proc.defaultPrice || 0).toFixed(2);
                        const status = proc.active
                            ? "<span class=\"badge badge-success\">Active</span>"
                            : "<span class=\"badge badge-neutral\">Inactive</span>";
                        return `
              <tr>
                <td>${Utils.escapeHtml(proc.name || "—")}</td>
                <td style="text-align:right;">${price}</td>
                <td>${status}</td>
                <td style="text-align:right;">
                  <button class="btn btn-secondary btn-sm" onclick="Settings.openEditProcedureModal('${proc.id}')">Edit</button>
                  <button class="btn btn-secondary btn-sm" onclick="Settings.deleteProcedure('${proc.id}')">Delete</button>
                </td>
              </tr>`;
                    })
                    .join("");
            } catch (err) {
                tbody.innerHTML =
                    "<tr><td colspan=\"4\"><div class=\"empty-state\"><div class=\"empty-state__title\">Failed to load procedures</div></div></td></tr>";
            }
        },

        openCreateProcedureModal() {
            this.editingProcedureId = null;
            const title = document.getElementById("procedureModalTitle");
            if (title) title.textContent = "Add Procedure";
            const nameEl = document.getElementById("pName");
            const priceEl = document.getElementById("pPrice");
            const activeEl = document.getElementById("pActive");
            if (nameEl) nameEl.value = "";
            if (priceEl) priceEl.value = "";
            if (activeEl) activeEl.checked = true;
            Modal.open("procedureModal");
        },

        async openEditProcedureModal(id) {
            this.editingProcedureId = id;
            const title = document.getElementById("procedureModalTitle");
            if (title) title.textContent = "Edit Procedure";
            try {
                const proc = await API.get(`/settings/procedures/${id}`);
                if (!proc) return;
                const nameEl = document.getElementById("pName");
                const priceEl = document.getElementById("pPrice");
                const activeEl = document.getElementById("pActive");
                if (nameEl) nameEl.value = proc.name || "";
                if (priceEl) priceEl.value = proc.defaultPrice || "";
                if (activeEl) activeEl.checked = proc.active !== false;
                Modal.open("procedureModal");
            } catch (err) {
                // Error surfaced by API layer
            }
        },

        async saveProcedure() {
            const name = document.getElementById("pName")?.value.trim();
            const priceVal = document.getElementById("pPrice")?.value;
            const active = document.getElementById("pActive")?.checked ?? true;

            if (!name) {
                Toast.show("Procedure name is required.", "error");
                return;
            }

            const body = {
                name,
                defaultPrice: parseFloat(priceVal) || 0,
                active,
            };

            const btn = document.getElementById("saveProcedureBtn");
            try {
                if (btn) {
                    btn.disabled = true;
                    btn.textContent = "Saving…";
                }
                if (this.editingProcedureId) {
                    await API.put(`/settings/procedures/${this.editingProcedureId}`, body);
                    Toast.show("Procedure updated successfully.", "success");
                } else {
                    await API.post("/settings/procedures", body);
                    Toast.show("Procedure created successfully.", "success");
                }
                Modal.close("procedureModal");
                await this.loadProcedures();
                await this.loadHubStats();
            } catch (err) {
                // Error surfaced by API layer
            } finally {
                if (btn) {
                    btn.disabled = false;
                    btn.textContent = "Save Procedure";
                }
            }
        },

        async deleteProcedure(id) {
            if (!confirm("Delete this procedure from the catalog?")) return;
            try {
                await API.delete(`/settings/procedures/${id}`);
                Toast.show("Procedure deleted.", "success");
                await this.loadProcedures();
                await this.loadHubStats();
            } catch (err) {
                // Error surfaced by API layer
            }
        },

        async loadRooms() {
            const tbody = document.getElementById("roomTableBody");
            if (!tbody) return;
            tbody.innerHTML =
                "<tr><td colspan=\"3\" style=\"text-align:center;padding:2rem;color:var(--text-tertiary);\">Loading rooms…</td></tr>";
            try {
                const rooms = await API.get("/treatment-rooms");
                this.rooms = rooms || [];
                if (!this.rooms.length) {
                    tbody.innerHTML =
                        "<tr><td colspan=\"3\"><div class=\"empty-state\"><div class=\"empty-state__title\">No treatment rooms found</div></div></td></tr>";
                    return;
                }
                tbody.innerHTML = this.rooms
                    .map((room) => {
                        const status = room.isActive
                            ? "<span class=\"badge badge-success\">Active</span>"
                            : "<span class=\"badge badge-neutral\">Inactive</span>";
                        return `
              <tr>
                <td>${Utils.escapeHtml(room.name || "—")}</td>
                <td>${status}</td>
                <td style="text-align:right;">
                  <button class="btn btn-secondary btn-sm" onclick="Settings.openEditRoomModal('${room.id}')">Edit</button>
                </td>
              </tr>`;
                    })
                    .join("");
            } catch (err) {
                tbody.innerHTML =
                    "<tr><td colspan=\"3\"><div class=\"empty-state\"><div class=\"empty-state__title\">Failed to load rooms</div></div></td></tr>";
            }
        },

        openCreateRoomModal() {
            this.editingRoomId = null;
            const title = document.getElementById("roomModalTitle");
            if (title) title.textContent = "Add Treatment Room";
            const nameEl = document.getElementById("rName");
            const activeEl = document.getElementById("rActive");
            if (nameEl) nameEl.value = "";
            if (activeEl) activeEl.checked = true;
            Modal.open("roomModal");
        },

        openEditRoomModal(id) {
            const room = (this.rooms || []).find((r) => r.id === id);
            this.editingRoomId = id;
            const title = document.getElementById("roomModalTitle");
            if (title) title.textContent = "Edit Treatment Room";
            const nameEl = document.getElementById("rName");
            const activeEl = document.getElementById("rActive");
            if (nameEl) nameEl.value = room?.name || "";
            if (activeEl) activeEl.checked = room?.isActive !== false;
            Modal.open("roomModal");
        },

        async saveRoom() {
            const name = document.getElementById("rName")?.value.trim();
            const isActive = document.getElementById("rActive")?.checked ?? true;

            if (!name) {
                Toast.show("Room name is required.", "error");
                return;
            }

            const body = { name, isActive };
            const btn = document.getElementById("saveRoomBtn");
            try {
                if (btn) {
                    btn.disabled = true;
                    btn.textContent = "Saving…";
                }
                if (this.editingRoomId) {
                    await API.put(`/treatment-rooms/${this.editingRoomId}`, body);
                    Toast.show("Room updated successfully.", "success");
                } else {
                    await API.post("/treatment-rooms", body);
                    Toast.show("Room created successfully.", "success");
                }
                Modal.close("roomModal");
                await this.loadRooms();
            } catch (err) {
                // Error surfaced by API layer
            } finally {
                if (btn) {
                    btn.disabled = false;
                    btn.textContent = "Save Room";
                }
            }
        },

        async loadAuditLogs(page) {
            const tbody = document.getElementById("auditTableBody");
            if (!tbody) return;
            this.auditPage = page;
            tbody.innerHTML =
                "<tr><td colspan=\"6\" style=\"text-align:center;padding:2rem;color:var(--text-tertiary);\">Loading audit logs…</td></tr>";

            const params = new URLSearchParams({ page: String(page), size: "20" });
            if (this.auditFilters.username) params.set("username", this.auditFilters.username);
            if (this.auditFilters.action) params.set("action", this.auditFilters.action);
            if (this.auditFilters.entityType) params.set("entityType", this.auditFilters.entityType);

            try {
                const result = await API.get(`/admin/audit/logs?${params.toString()}`);
                const logs = result?.content || [];
                this.auditTotalPages = result?.totalPages || 0;
                this.auditTotalElements = result?.totalElements || 0;

                const pageInfo = document.getElementById("auditPageInfo");
                if (pageInfo) {
                    pageInfo.textContent = `Page ${this.auditPage + 1} of ${Math.max(this.auditTotalPages, 1)} (${this.auditTotalElements} entries)`;
                }

                if (!logs.length) {
                    tbody.innerHTML =
                        "<tr><td colspan=\"6\"><div class=\"empty-state\"><div class=\"empty-state__title\">No audit entries found</div></div></td></tr>";
                    return;
                }

                tbody.innerHTML = logs
                    .map((log) => `
              <tr>
                <td style="font-size:0.82rem;">${Utils.formatDateTime(log.timestamp)}</td>
                <td>${Utils.escapeHtml(log.username || "—")}</td>
                <td><span class="badge badge-neutral">${Utils.escapeHtml(log.action || "—")}</span></td>
                <td>${Utils.escapeHtml(log.entityType || "—")}</td>
                <td class="audit-details-cell">${Utils.escapeHtml(log.details || "—")}</td>
                <td class="ip-mono">${Utils.escapeHtml(log.ipAddress || "—")}</td>
              </tr>`)
                    .join("");
            } catch (err) {
                tbody.innerHTML =
                    "<tr><td colspan=\"6\"><div class=\"empty-state\"><div class=\"empty-state__title\">Failed to load audit logs</div></div></td></tr>";
            }
        },

        attachEventListeners() {
            const back = document.getElementById("backToHub");
            if (back) back.addEventListener("click", () => this.showHub());

            document.querySelectorAll(".settings-widget-card[data-tab]").forEach((card) => {
                card.addEventListener("click", () => this.switchTab(card.dataset.tab));
            });

            document.querySelectorAll("[data-toggle-password]").forEach((btn) => {
                btn.addEventListener("click", () => {
                    const input = document.getElementById(btn.dataset.togglePassword);
                    if (!input) return;
                    const isHidden = input.type === "password";
                    input.type = isHidden ? "text" : "password";
                    const icon = btn.querySelector("i");
                    if (icon) {
                        icon.className = isHidden ? "fa-solid fa-eye-slash" : "fa-solid fa-eye";
                    }
                    btn.setAttribute("aria-label", isHidden ? "Hide password" : "Show password");
                });
            });

            const addUserBtn = document.getElementById("addUserBtn");
            if (addUserBtn) addUserBtn.addEventListener("click", () => this.openCreateUserModal());

            const saveUserBtn = document.getElementById("saveUserBtn");
            if (saveUserBtn) saveUserBtn.addEventListener("click", () => this.saveUser());

            const userSearch = document.getElementById("userSearchInput");
            if (userSearch) {
                userSearch.addEventListener("input", () => {
                    const q = userSearch.value.toLowerCase().trim();
                    if (!q) {
                        this._renderUsersTable(this.users);
                        return;
                    }
                    const filtered = this.users.filter((u) => {
                        const full = `${u.firstName || ""} ${u.lastName || ""}`.toLowerCase();
                        return (
                            full.includes(q) ||
                            (u.username || "").toLowerCase().includes(q) ||
                            (u.email || "").toLowerCase().includes(q)
                        );
                    });
                    this._renderUsersTable(filtered);
                });
            }

            const addProcedureBtn = document.getElementById("addProcedureBtn");
            if (addProcedureBtn) addProcedureBtn.addEventListener("click", () => this.openCreateProcedureModal());

            const saveProcedureBtn = document.getElementById("saveProcedureBtn");
            if (saveProcedureBtn) saveProcedureBtn.addEventListener("click", () => this.saveProcedure());

            const addRoomBtn = document.getElementById("addRoomBtn");
            if (addRoomBtn) addRoomBtn.addEventListener("click", () => this.openCreateRoomModal());

            const saveRoomBtn = document.getElementById("saveRoomBtn");
            if (saveRoomBtn) saveRoomBtn.addEventListener("click", () => this.saveRoom());

            const saveResetBtn = document.getElementById("saveResetPasswordBtn");
            if (saveResetBtn) saveResetBtn.addEventListener("click", () => this.resetPassword());

            const auditSearchBtn = document.getElementById("auditSearchBtn");
            if (auditSearchBtn) {
                auditSearchBtn.addEventListener("click", () => {
                    this.auditFilters = {
                        username: document.getElementById("auditUsernameFilter")?.value.trim() || "",
                        action: document.getElementById("auditActionFilter")?.value.trim() || "",
                        entityType: document.getElementById("auditEntityTypeFilter")?.value.trim() || "",
                    };
                    this.loadAuditLogs(0);
                });
            }

            const auditPrevBtn = document.getElementById("auditPrevBtn");
            if (auditPrevBtn) {
                auditPrevBtn.addEventListener("click", () => {
                    if (this.auditPage > 0) this.loadAuditLogs(this.auditPage - 1);
                });
            }

            const auditNextBtn = document.getElementById("auditNextBtn");
            if (auditNextBtn) {
                auditNextBtn.addEventListener("click", () => {
                    if (this.auditPage < this.auditTotalPages - 1) {
                        this.loadAuditLogs(this.auditPage + 1);
                    }
                });
            }
        },
};

document.addEventListener("DOMContentLoaded", () => Settings.init());