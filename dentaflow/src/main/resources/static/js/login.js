/**
 * DentaFlow — Login Script
 * Handles form submission, authentication API call, JWT storage, and password visibility toggle.
 */

document.addEventListener('DOMContentLoaded', () => {
    const loginForm = document.getElementById('loginForm');
    const usernameInput = document.getElementById('username');
    const passwordInput = document.getElementById('password');
    const loginBtn = document.getElementById('loginBtn');
    const errorBox = document.getElementById('loginError');
    const passwordToggle = document.getElementById('passwordToggle');

    // If already logged in, redirect
    if (API.getToken()) {
        window.location.href = '/index.html';
        return;
    }

    // Password visibility toggle
    if (passwordToggle) {
        const eyeOpen = document.getElementById('eyeOpen');
        const eyeClosed = document.getElementById('eyeClosed');
        
        passwordToggle.addEventListener('click', (e) => {
            e.preventDefault();
            e.stopPropagation();

            if (passwordInput.type === 'password') {
                passwordInput.type = 'text';
                if (eyeOpen) eyeOpen.style.display = 'none';
                if (eyeClosed) eyeClosed.style.display = 'block';
            } else {
                passwordInput.type = 'password';
                if (eyeOpen) eyeOpen.style.display = 'block';
                if (eyeClosed) eyeClosed.style.display = 'none';
            }
        });
    }

    loginForm.addEventListener('submit', async(e) => {
        e.preventDefault();

        const username = usernameInput.value.trim();
        const password = passwordInput.value;

        if (!username || !password) return;

        // Reset UI
        errorBox.style.display = 'none';
        loginBtn.textContent = 'Signing in...';
        loginBtn.disabled = true;

        try {
            // Unauthenticated POST request
            const res = await fetch('/api/auth/login', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ username, password })
            });

            if (!res.ok) {
                let errorMsg = 'Authentication failed. Please try again.';
                try {
                    const errorData = await res.json();
                    if (errorData && errorData.error) {
                        errorMsg = errorData.error;
                    } else if (errorData && errorData.message) {
                        errorMsg = errorData.message;
                    }
                } catch (e) {
                    if (res.status === 401 || res.status === 403) {
                        errorMsg = 'Invalid username or password';
                    }
                }
                throw new Error(errorMsg);
            }

            const data = await res.json();

            if (data.success && data.data && data.data.token) {
                // Store JWT
                API.setToken(data.data.token);
                // Redirect to dashboard
                window.location.href = '/index.html';
            } else {
                throw new Error(data.message || 'Invalid server response');
            }

        } catch (err) {
            errorBox.textContent = err.message;
            errorBox.style.display = 'block';
        } finally {
            loginBtn.textContent = 'Sign In';
            loginBtn.disabled = false;
        }
    });
});