/**
 * Global Appointment Notification System
 * Shows persistent notifications for appointments due in 5 minutes
 * Notifications appear on all pages and don't auto-dismiss
 */
const AppointmentNotifications = (() => {
    let checkInterval = null;
    let currentNotifications = [];
    let stompClient = null;

    function init() {
        // Load the banner component
        loadBanner();
        
        // Start checking for due appointments every 30 seconds
        checkInterval = setInterval(checkDueAppointments, 30000);
        
        // Check immediately on load
        checkDueAppointments();
        
        // Setup WebSocket for real-time dismissal sync
        setupWebSocket();
        
        // Setup event listeners
        setupEventListeners();
    }

    function loadBanner() {
        // Check if banner already exists
        if (document.getElementById('appointmentNotificationBanner')) {
            return;
        }

        // Load the banner HTML
        fetch('/components/appointment-notification-banner.html')
            .then(r => r.text())
            .then(html => {
                document.body.insertAdjacentHTML('afterbegin', html);
            })
            .catch(err => console.error('Failed to load notification banner:', err));
    }

    async function checkDueAppointments() {
        try {
            const response = await API.get('/notifications/due-appointments');
            currentNotifications = response || [];
            
            if (currentNotifications.length > 0) {
                showNotification(currentNotifications[0]);
            } else {
                hideNotification();
            }
        } catch (err) {
            console.error('Failed to check due appointments:', err);
        }
    }

    function showNotification(notification) {
        const banner = document.getElementById('appointmentNotificationBanner');
        const title = document.getElementById('notificationTitle');
        const message = document.getElementById('notificationMessage');
        const dismissBtn = document.getElementById('dismissNotificationBtn');
        const dismissGlobalBtn = document.getElementById('dismissGlobalBtn');

        if (!banner) return;

        // Update content
        const timeStr = formatTime(notification.startTime);
        title.textContent = `Appointment Due in ${notification.minutesUntilDue} Minute${notification.minutesUntilDue !== 1 ? 's' : ''}`;
        message.textContent = `${notification.patientName} - ${notification.reason || 'No reason'} at ${timeStr} with ${notification.dentistName}`;

        // Show banner
        banner.style.display = 'block';

        // Show/hide global dismiss button based on user role
        if (window.authService && (window.authService.hasRole('SUPER_ADMIN') || window.authService.hasRole('CLINIC_ADMIN'))) {
            dismissGlobalBtn.style.display = 'inline-block';
        } else {
            dismissGlobalBtn.style.display = 'none';
        }

        // Store current appointment ID for dismissal
        banner.dataset.appointmentId = notification.appointmentId;
    }

    function hideNotification() {
        const banner = document.getElementById('appointmentNotificationBanner');
        if (banner) {
            banner.style.display = 'none';
        }
    }

    function formatTime(dateTimeStr) {
        const date = new Date(dateTimeStr);
        return date.toLocaleTimeString('en-US', { 
            hour: 'numeric', 
            minute: '2-digit',
            hour12: true 
        });
    }

    async function dismissNotification() {
        const banner = document.getElementById('appointmentNotificationBanner');
        if (!banner) return;

        const appointmentId = banner.dataset.appointmentId;
        if (!appointmentId) return;

        try {
            await API.post(`/notifications/dismiss/${appointmentId}`);
            hideNotification();
            // Refresh to get updated list
            checkDueAppointments();
        } catch (err) {
            console.error('Failed to dismiss notification:', err);
            Toast.show('Failed to dismiss notification', 'error');
        }
    }

    async function dismissGlobalNotification() {
        const banner = document.getElementById('appointmentNotificationBanner');
        if (!banner) return;

        const appointmentId = banner.dataset.appointmentId;
        if (!appointmentId) return;

        if (!confirm('Are you sure you want to dismiss this notification for all users?')) {
            return;
        }

        try {
            await API.post(`/notifications/dismiss-global/${appointmentId}`);
            hideNotification();
            // Refresh to get updated list
            checkDueAppointments();
            Toast.show('Notification dismissed for all users', 'success');
        } catch (err) {
            console.error('Failed to dismiss notification globally:', err);
            Toast.show('Failed to dismiss notification globally', 'error');
        }
    }

    function setupEventListeners() {
        // Wait for banner to be loaded
        const checkAndSetup = setInterval(() => {
            const dismissBtn = document.getElementById('dismissNotificationBtn');
            const dismissGlobalBtn = document.getElementById('dismissGlobalBtn');
            
            if (dismissBtn && dismissGlobalBtn) {
                clearInterval(checkAndSetup);
                
                dismissBtn.addEventListener('click', dismissNotification);
                dismissGlobalBtn.addEventListener('click', dismissGlobalNotification);
            }
        }, 100);

        // Stop checking after 5 seconds
        setTimeout(() => clearInterval(checkAndSetup), 5000);
    }

    function setupWebSocket() {
        // Connect to WebSocket using STOMP for real-time dismissal sync
        const socket = new SockJS('/ws');
        stompClient = Stomp.over(socket);
        
        stompClient.connect({}, (frame) => {
            console.log('Connected to WebSocket for appointment notifications');
            
            // Subscribe to appointment notification dismissal topic
            stompClient.subscribe('/topic/appointment-notification-dismissed', (message) => {
                const dismissedAppointmentId = message.body;
                const banner = document.getElementById('appointmentNotificationBanner');
                
                if (banner && banner.dataset.appointmentId === dismissedAppointmentId) {
                    hideNotification();
                    checkDueAppointments();
                }
            });
        }, (error) => {
            console.error('WebSocket connection error:', error);
            // Reconnect after 5 seconds
            setTimeout(setupWebSocket, 5000);
        });
    }

    function destroy() {
        if (checkInterval) {
            clearInterval(checkInterval);
        }
        if (stompClient) {
            stompClient.disconnect();
        }
    }

    // Public API
    return {
        init,
        destroy
    };
})();

// Auto-initialize when DOM is ready
if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', () => AppointmentNotifications.init());
} else {
    AppointmentNotifications.init();
}
