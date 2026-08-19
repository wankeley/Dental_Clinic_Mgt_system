/**
 * DentaFlow — Auth Service
 * Manages user authentication, permissions, and roles on the client side.
 * Provides utilities for checking permissions before rendering UI elements.
 */

class AuthService {
    constructor() {
        this.currentUser = null;
        this.permissions = new Set();
        this.roles = new Set();
        this.initialized = false;
    }

    /**
     * Initialize auth service by fetching current user info
     */
    async init() {
        try {
            const token = localStorage.getItem("dentaflow_jwt");
            if (!token) {
                console.warn("No JWT token found");
                return false;
            }

            // Try to get user info from a new endpoint
            const response = await fetch("/api/auth/me", {
                headers: {
                    Authorization: `Bearer ${token}`,
                    "Content-Type": "application/json",
                },
            });

            if (response.ok) {
                const data = await response.json();
                this.currentUser = data.data;
                this.permissions = new Set(data.data.permissions || []);
                this.roles = new Set(data.data.roles || []);
                this.initialized = true;
                console.log(
                    "Auth initialized. Permissions:",
                    Array.from(this.permissions),
                );
                return true;
            } else {
                // Fallback: parse permissions from JWT
                this._parseJWT(token);
                this.initialized = true;
                return true;
            }
        } catch (error) {
            console.error("Failed to initialize auth service:", error);
            this._parseJWT(localStorage.getItem("dentaflow_jwt"));
            this.initialized = true;
            return false;
        }
    }

    /**
     * Parse token to extract permissions and roles
     */
    _parseJWT(token) {
        try {
            if (!token) return;

            // Check if it's a true JWT (has 2 dots)
            if (token.split(".").length === 3) {
                const base64Url = token.split(".")[1];
                const base64 = base64Url.replace(/-/g, "+").replace(/_/g, "/");
                const jsonPayload = decodeURIComponent(
                    atob(base64)
                    .split("")
                    .map((c) => "%" + ("00" + c.charCodeAt(0).toString(16)).slice(-2))
                    .join(""),
                );

                const payload = JSON.parse(jsonPayload);

                // Extract authorities from token
                if (payload.authorities) {
                    payload.authorities.forEach((auth) => {
                        if (auth.startsWith("ROLE_")) {
                            this.roles.add(auth.substring(5)); // Remove ROLE_ prefix
                        } else {
                            this.permissions.add(auth);
                        }
                    });
                }

                if (payload.username) {
                    this.currentUser = {
                        username: payload.username,
                        name: payload.name || payload.username,
                    };
                }
            } else {
                // Try Custom pseudo-token: username:role:expiration
                const decoded = atob(token);
                const parts = decoded.split(":");
                if (parts.length === 3) {
                    this.currentUser = {
                        username: parts[0],
                        name: parts[0]
                    };
                    const role = parts[1];
                    if (role.startsWith("ROLE_")) {
                        this.roles.add(role.substring(5));
                    } else {
                        this.roles.add(role);
                    }
                }
            }
        } catch (error) {
            console.error("Failed to parse token:", error);
        }
    }

    /**
     * Check if user has specific permission
     */
    hasPermission(permission) {
        return this.permissions.has(permission);
    }

    /**
     * Check if user has any of the given permissions
     */
    hasAnyPermission(...permissions) {
        return permissions.some((p) =>
            this.permissions.has(this._normalizeValue(p)),
        );
    }

    /**
     * Check if user has all of the given permissions
     */
    hasAllPermissions(...permissions) {
        return permissions.every((p) => this.permissions.has(p));
    }

    /**
     * Check if user has specific role
     */
    hasRole(role) {
        return this.roles.has(this._normalizeValue(role));
    }

    /**
     * Check if user has any of the given roles
     */
    hasAnyRole(...roles) {
        return roles.some((r) => this.roles.has(this._normalizeValue(r)));
    }

    /**
     * Check if user has all of the given roles
     */
    hasAllRoles(...roles) {
        return roles.every((r) => this.roles.has(r));
    }

    /**
     * Get all permissions
     */
    getPermissions() {
        return Array.from(this.permissions);
    }

    /**
     * Get all roles
     */
    getRoles() {
        return Array.from(this.roles);
    }

    /**
     * Get the highest priority role for the user
     * Priority: SUPER_ADMIN > CLINIC_ADMIN > DENTIST > RECEPTIONIST
     */
    getHighestRole() {
        if (this.roles.has("SUPER_ADMIN")) return "SUPER_ADMIN";
        if (this.roles.has("CLINIC_ADMIN")) return "CLINIC_ADMIN";
        if (this.roles.has("DENTIST")) return "DENTIST";
        if (this.roles.has("RECEPTIONIST")) return "RECEPTIONIST";
        // Return first role if none of the above match
        const roles = this.getRoles();
        return roles.length > 0 ? roles[0] : null;
    }

    /**
     * Check if user is super admin
     */
    isSuperAdmin() {
        return this.roles.has("SUPER_ADMIN");
    }

    /**
     * Check if user is clinic admin
     */
    isClinicAdmin() {
        return this.roles.has("CLINIC_ADMIN");
    }

    /**
     * Check if user is dentist
     */
    isDentist() {
        return this.roles.has("DENTIST");
    }

    /**
     * Check if user is receptionist
     */
    isReceptionist() {
        return this.roles.has("RECEPTIONIST");
    }

    /**
     * Get current user info
     */
    getCurrentUser() {
        return this.currentUser;
    }

    _normalizeValue(value) {
        return (value || "").trim();
    }

    _getRequiredAccessForCurrentPage() {
        const routeAccessMap = {
            "analytics.html": null,
            "patients.html": { anyPermissions: ["PATIENT_VIEW"] },
            "patient-detail.html": { anyPermissions: ["PATIENT_VIEW"] },
            "appointments.html": { anyPermissions: ["APPOINTMENT_VIEW"] },
            "clinical-notes.html": { anyPermissions: ["CLINICAL_VIEW"] },
            "treatment-plans.html": { anyPermissions: ["CLINICAL_VIEW"] },
            "billing.html": { anyPermissions: ["BILLING_VIEW"] },
            "inventory.html": { anyPermissions: ["INVENTORY_VIEW"] },
            "settings.html": { anyRoles: ["SUPER_ADMIN", "CLINIC_ADMIN"] },
            "dental-assistant.html": { anyRoles: ["SUPER_ADMIN", "CLINIC_ADMIN", "DENTAL_ASSISTANT"] },
        };

        const currentPath = window.location.pathname.split('/').pop() || "index.html";
        return routeAccessMap[currentPath] || null;
    }

    enforceRouteAccess() {
        const requirement = this._getRequiredAccessForCurrentPage();
        if (!requirement) return true;

        const hasPermissionAccess = !requirement.anyPermissions ||
            this.hasAnyPermission(...requirement.anyPermissions);

        const hasRoleAccess = !requirement.anyRoles || this.hasAnyRole(...requirement.anyRoles);

        if (hasPermissionAccess && hasRoleAccess) {
            return true;
        }

        if (window.Toast && typeof window.Toast.show === "function") {
            const reason = !hasPermissionAccess ? "Missing Permissions" : "Missing Roles";
            const details = !hasPermissionAccess ? requirement.anyPermissions : requirement.anyRoles;
            console.warn(`[Security] Access Denied to ${window.location.pathname}: ${reason}. Required:`, details);
            window.Toast.show("You do not have access to this page.", "error");
        }

        // Add a tiny delay so the user can see the error toast before being yanked away
        setTimeout(() => {
            window.location.href = "/index.html";
        }, 500);
        return false;
    }

    /**
     * Helper to show/hide elements based on permission
     */
    applyPermissionFilters() {
        document.querySelectorAll("[data-permission]").forEach((el) => {
            const permission = this._normalizeValue(
                el.getAttribute("data-permission"),
            );
            if (this.hasPermission(permission)) {
                el.style.display = "";
                el.classList.remove("permission-hidden");
            } else {
                el.style.display = "none";
                el.classList.add("permission-hidden");
            }
        });

        document.querySelectorAll("[data-any-permission]").forEach((el) => {
            const permissions = el
                .getAttribute("data-any-permission")
                .split(",")
                .map((permission) => this._normalizeValue(permission))
                .filter(Boolean);

            if (this.hasAnyPermission(...permissions)) {
                el.style.display = "";
                el.classList.remove("permission-hidden");
            } else {
                el.style.display = "none";
                el.classList.add("permission-hidden");
            }
        });

        document.querySelectorAll("[data-role]").forEach((el) => {
            const role = this._normalizeValue(el.getAttribute("data-role"));
            if (this.hasRole(role)) {
                el.style.display = "";
                el.classList.remove("permission-hidden");
            } else {
                el.style.display = "none";
                el.classList.add("permission-hidden");
            }
        });

        document.querySelectorAll("[data-any-role]").forEach((el) => {
            const roles = el
                .getAttribute("data-any-role")
                .split(",")
                .map((role) => this._normalizeValue(role))
                .filter(Boolean);

            if (this.hasAnyRole(...roles)) {
                el.style.display = "";
                el.classList.remove("permission-hidden");
            } else {
                el.style.display = "none";
                el.classList.add("permission-hidden");
            }
        });

        // Hide section labels that have no visible menu items underneath
        this._hiddenEmptySections();
    }

    /**
     * Hide section labels if no visible menu items exist under them
     */
    _hiddenEmptySections() {
        const sectionLabels = document.querySelectorAll(".sidebar__section-label");

        sectionLabels.forEach((label) => {
            let hasVisibleItems = false;
            let nextElement = label.nextElementSibling;

            // Check all following elements until next section label
            while (nextElement && !nextElement.classList.contains("sidebar__section-label")) {
                // Check if this element is a visible link
                if (nextElement.classList.contains("sidebar__link")) {
                    const computedDisplay = window.getComputedStyle(nextElement).display;
                    if (computedDisplay !== "none") {
                        hasVisibleItems = true;
                        break;
                    }
                }
                nextElement = nextElement.nextElementSibling;
            }

            // Hide or show the section label based on whether it has visible items
            if (hasVisibleItems) {
                label.style.display = "";
                label.classList.remove("permission-hidden");
            } else {
                label.style.display = "none";
                label.classList.add("permission-hidden");
            }
        });
    }

    // Alias for backward compatibility or shorter naming
    applyPermissions() {
        this.applyPermissionFilters();
    }
}

// Create global instance
const authService = new AuthService();
window.authService = authService;

// Initialize on page load
document.addEventListener("DOMContentLoaded", async() => {
    await authService.init();
    authService.applyPermissionFilters();
    
    // Redirect dental assistants to their dashboard if on main index.html
    if (authService.hasRole('DENTAL_ASSISTANT') &&
        !authService.hasRole('SUPER_ADMIN') &&
        !authService.hasRole('CLINIC_ADMIN') &&
        window.location.pathname === '/index.html') {
        window.location.href = '/dental-assistant.html';
        return;
    }
    
    authService.enforceRouteAccess();
});