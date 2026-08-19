/**
 * DentaFlow — Queue Kiosk Display (Public, No Auth)
 */
const kiosk = (() => {
    let refreshTimer = null;

    async function init() {
        await loadKioskData();
        startRefreshCycle();
    }

    async function loadKioskData() {
        try {
            const res = await fetch('/api/public/queue/kiosk');
            if (!res.ok) throw new Error('Failed to fetch kiosk data');
            const json = await res.json();
            const entries = json.data || [];
            render(entries);
        } catch (e) {
            console.error('Kiosk fetch error:', e);
            document.getElementById('queueEntries').innerHTML =
                '<div class="empty-queue">Unable to load queue data. Will retry shortly.</div>';
        }
    }

    function render(entries) {
        // Find "now serving" — the first CALLED or IN_PROGRESS entry
        const nowServing = entries.find(e => e.status === 'CALLED' || e.status === 'IN_PROGRESS');
        const nowServingEl = document.getElementById('nowServingName');

        if (nowServing) {
            nowServingEl.className = 'now-serving-name';
            nowServingEl.textContent = nowServing.displayName || 'Patient';
        } else {
            nowServingEl.className = 'now-serving-none';
            nowServingEl.textContent = 'No patient being served';
        }

        // Queue entries — only CHECKED_IN (waiting)
        const waiting = entries.filter(e => e.status === 'CHECKED_IN');
        const container = document.getElementById('queueEntries');

        if (waiting.length === 0) {
            container.innerHTML = '<div class="empty-queue">No patients currently waiting.<br>The queue is clear!</div>';
            return;
        }

        container.innerHTML = waiting.map((entry, idx) => {
            const estWait = entry.estimatedWaitMinutes != null
                ? `~${entry.estimatedWaitMinutes} min`
                : `~${(idx + 1) * 15} min`;

            return `<div class="queue-entry" style="animation-delay: ${idx * 0.05}s;">
                <div class="queue-pos">${entry.position || idx + 1}</div>
                <div class="queue-name">${escapeHtml(entry.displayName || 'Patient')}</div>
                <div class="queue-wait">
                    <span class="wait-icon">&#9202;</span> ${estWait}
                </div>
            </div>`;
        }).join('');
    }

    function startRefreshCycle() {
        const bar = document.getElementById('refreshBar');

        function cycle() {
            // Reset bar
            bar.style.transition = 'none';
            bar.style.width = '0%';

            // Trigger reflow
            void bar.offsetWidth;

            // Start fill animation
            bar.style.transition = 'width 15s linear';
            bar.style.width = '100%';
        }

        cycle();
        setInterval(() => {
            loadKioskData();
            cycle();
        }, 15000);
    }

    function escapeHtml(str) {
        const d = document.createElement('div');
        d.textContent = str || '';
        return d.innerHTML;
    }

    return { init };
})();
