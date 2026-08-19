/**
 * DentaFlow — Dental Assistant Dashboard
 * Handles inventory metrics for the dental assistant dashboard.
 * NOTE: Sidebar loading is handled by app.js (which detects the DENTAL_ASSISTANT role
 * and loads sidebar-dental-assistant.html automatically).
 */

document.addEventListener("DOMContentLoaded", async () => {
    // Ensure auth service is ready
    if (window.authService) {
        if (!window.authService.initialized) {
            await window.authService.init();
        }

        // Redirect if user is not a dental assistant (or higher admin)
        if (!window.authService.hasRole('DENTAL_ASSISTANT') &&
            !window.authService.hasRole('SUPER_ADMIN') &&
            !window.authService.hasRole('CLINIC_ADMIN')) {
            window.location.href = '/index.html';
            return;
        }
    }

    loadInventoryMetrics();
});

async function loadInventoryMetrics() {
    try {
        const token = localStorage.getItem("dentaflow_jwt");
        if (!token) return;

        const response = await fetch("/api/inventory/stats", {
            headers: { Authorization: `Bearer ${token}` },
        });

        if (response.ok) {
            const data = await response.json();
            updateMetric('totalItems', data.totalItems || 0);
            updateMetric('lowStockItems', data.lowStockCount || 0);
            updateMetric('expiringItems', data.expiringSoonCount || 0);
        } else {
            // Fallback to 0s if endpoint fails
            setDefaultMetrics();
        }
    } catch (error) {
        console.error("Failed to load inventory metrics:", error);
        setDefaultMetrics();
    }
}

function setDefaultMetrics() {
    updateMetric('totalItems', 0);
    updateMetric('lowStockItems', 0);
    updateMetric('expiringItems', 0);
}

function updateMetric(elementId, value) {
    const element = document.getElementById(elementId);
    if (element) {
        element.classList.remove('loading');
        element.textContent = value;
    }
}
