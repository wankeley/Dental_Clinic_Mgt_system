const ClinicalNotesPage = (() => {
            let currentPage = 0;
            const pageSize = 10;

            document.addEventListener('DOMContentLoaded', () => {
                loadStats();
                loadNotes();
                initSearch();

                // Add listener for modal open to fetch appointments
                const originalOpen = Modal.open;
                Modal.open = function(id) {
                    originalOpen(id);
                    if (id === 'newNoteModal') {
                        loadAppointmentsForDropdown();
                        // Reset contenteditable with bold headers
                        const nc = document.getElementById('noteContent');
                        if (nc) nc.innerText = "Presenting Complaint:\n\nExamination:\n\nImpression / Diagnosis:\n\nTreatment Plan:\n\nTreatment Done:\n";
                    }
                };

                const saveBtn = document.getElementById('saveNoteBtn');
                if (saveBtn) {
                    saveBtn.addEventListener('click', saveNote);
                }

                const updateBtn = document.getElementById('updateNoteBtn');
                if (updateBtn) {
                    updateBtn.addEventListener('click', updateNote);
                }
            });

            async function loadStats() {
                try {
                    const stats = await API.get('/clinical/notes/stats');
                    if (!stats) return;

                    const totalNotesEl = document.getElementById('statTotalNotes');
                    const thisMonthEl = document.getElementById('statThisMonth');
                    const withAttachmentsEl = document.getElementById('statWithAttachments');

                    if (totalNotesEl) totalNotesEl.textContent = stats.totalNotes || 0;
                    if (thisMonthEl) thisMonthEl.textContent = stats.thisMonth || 0;
                    if (withAttachmentsEl) withAttachmentsEl.textContent = stats.withAttachments || 0;
                    // notesToday is computed from loaded notes data in renderNotesList
                } catch (e) {
                    console.error('Error loading stats:', e);
                }
            }

            function countNotesToday(notes) {
                const today = new Date().toISOString().split('T')[0]; // "YYYY-MM-DD"
                return notes.filter(n => {
                    const dateStr = n.createdAt || n.startTime || n.appointmentDate;
                    if (!dateStr) return false;
                    return dateStr.startsWith(today);
                }).length;
            }

            async function loadNotes(keyword = '', dateFrom = '', dateTo = '') {
                try {
                    const params = new URLSearchParams();
                    params.append('page', currentPage);
                    params.append('size', pageSize);
                    if (keyword) params.append('keyword', keyword);
                    if (dateFrom) params.append('dateFrom', dateFrom);
                    if (dateTo) params.append('dateTo', dateTo);

                    const pagedData = await API.get(`/clinical/notes?${params.toString()}`);
                    renderNotesList(pagedData.content || []);
                    renderPagination(pagedData);
                } catch (err) {
                    console.error('Failed to load notes', err);
                }
            }

            function renderNotesList(notes) {
                const listDiv = document.getElementById('notesList');

                // Update "Notes Today" stat from loaded data
                const notesTodayEl = document.getElementById('statNotesToday');
                if (notesTodayEl) {
                    notesTodayEl.textContent = countNotesToday(notes);
                }

                if (!notes.length) {
                    listDiv.innerHTML = `<div class="empty-state" style="margin-top: 2rem; text-align: center;"><div class="empty-state__icon">📝</div><div class="empty-state__title">No clinical notes found</div><div class="empty-state__desc">Create a new note or try a different search.</div></div>`;
                    return;
                }

                listDiv.innerHTML = notes.map((n, i) => `
            <div class="card soap-card ${i === 0 ? 'expanded' : ''}" data-id="${n.id}">
                <div class="soap-card__header" onclick="toggleSoap(this)">
                    <div class="soap-card__left">
                        <div class="header-avatar" style="width:36px;height:36px;font-size:0.75rem;">${n.patientInitials}</div>
                        <div>
                            <div class="soap-card__patient">${Utils.escapeHtml(n.patientName)}</div>
                            <div class="soap-card__date">${Utils.formatDateTime(n.startTime)} · Dr. ${Utils.escapeHtml(n.dentistName)}</div>
                        </div>
                    </div>
                    <div style="display:flex;align-items:center;gap:8px;">
                        ${Utils.statusBadge(n.appointmentStatus)}
                        <svg class="soap-card__chevron" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg>
                    </div>
                </div>
                <div class="soap-card__body">
                    <div class="soap-section">
                        <div class="soap-section__text" style="white-space: pre-wrap; font-family: inherit;">${Utils.formatClinicalNote(n.notesContent)}</div>
                    </div>
                    ${n.attachments && n.attachments.length > 0 ? `
                    <div style="border-top:1px solid rgba(0,0,0,0.04);padding-top:var(--space-md);margin-top:var(--space-sm);">
                        <div class="soap-section__label" style="margin-bottom:6px;">📎 Attachments</div>
                        <div class="attachments-list">
                            ${n.attachments.map(att => `<div class="attachment-chip"><span class="attachment-chip__icon">📄</span> ${Utils.escapeHtml(att)}</div>`).join('')}
                        </div>
                    </div>` : ''}
                    <div style="margin-top: var(--space-md); border-top: 1px solid rgba(0,0,0,0.04); padding-top: var(--space-md); display: flex; justify-content: flex-end; gap: 8px;">
                        ${n.appointmentStatus !== 'COMPLETED_LOCKED' ? `
                        <button class="btn btn-ghost btn-sm btn-edit-note" 
                            data-id="${n.id}" 
                            data-patient="${Utils.escapeHtml(n.patientName)}"
                            data-nc="${encodeURIComponent(n.notesContent || '')}"
                            data-appt="${n.appointmentId || ''}">
                            ✏️ Edit
                        </button>
                        ` : ''}
                        <button class="btn btn-secondary btn-sm" onclick="API.downloadBlob('/clinical/notes/${n.id}/pdf', 'clinical-note-${n.id}.pdf')">
                            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" style="margin-right: 6px;"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"></path><polyline points="7 10 12 15 17 10"></polyline><line x1="12" y1="15" x2="12" y2="3"></line></svg>
                            Download PDF
                        </button>
                    </div>
                </div>
            </div>
        `).join('');

        // Attach listeners for Edit and Delete
        listDiv.querySelectorAll('.btn-edit-note').forEach(btn => {
            btn.addEventListener('click', (e) => {
                e.stopPropagation();
                openEditNote(btn.dataset);
            });
        });

        listDiv.querySelectorAll('.btn-delete-note').forEach(btn => {
            btn.addEventListener('click', (e) => {
                e.stopPropagation();
                deleteNote(btn.dataset.id);
            });
        });
    }

    function renderPagination(pagedData) {
        const info = document.getElementById('paginationInfo');
        const controls = document.getElementById('paginationControls');
        const total = pagedData.totalElements || 0;
        const pages = pagedData.totalPages || 1;

        if (info) {
             info.textContent = `Showing ${Math.min((currentPage * pageSize) + 1, total)}–${Math.min((currentPage + 1) * pageSize, total)} of ${total} notes`;
        }

        let html = '';
        for (let i = 0; i < pages && i < 7; i++) {
            html += `<button class="pagination__btn ${i === currentPage ? 'active' : ''}" onclick="ClinicalNotesPage.goToPage(${i})">${i + 1}</button>`;
        }
        if (controls) controls.innerHTML = html;
    }

    function goToPage(page) {
        currentPage = page;
        performSearch();
    }

    function initSearch() {
        const searchInput = document.getElementById('noteSearchInput');
        const dateFromInput = document.getElementById('noteDateFrom');
        const dateToInput = document.getElementById('noteDateTo');
        const clearBtn = document.getElementById('clearFiltersBtn');

        // Search input listener
        if (searchInput) {
            searchInput.addEventListener('input', Utils.debounce((e) => {
                currentPage = 0;
                performSearch();
            }, 400));
        }

        // Date range listeners
        if (dateFromInput) {
            dateFromInput.addEventListener('change', () => {
                currentPage = 0;
                performSearch();
            });
        }

        if (dateToInput) {
            dateToInput.addEventListener('change', () => {
                currentPage = 0;
                performSearch();
            });
        }

        // Clear filters button
        if (clearBtn) {
            clearBtn.addEventListener('click', () => {
                clearFilters();
            });
        }
    }

    function performSearch() {
        const keyword = document.getElementById('noteSearchInput')?.value || '';
        const dateFrom = document.getElementById('noteDateFrom')?.value || '';
        const dateTo = document.getElementById('noteDateTo')?.value || '';
        loadNotes(keyword, dateFrom, dateTo);
    }

    function clearFilters() {
        const searchInput = document.getElementById('noteSearchInput');
        const dateFromInput = document.getElementById('noteDateFrom');
        const dateToInput = document.getElementById('noteDateTo');

        if (searchInput) searchInput.value = '';
        if (dateFromInput) dateFromInput.value = '';
        if (dateToInput) dateToInput.value = '';

        currentPage = 0;
        loadNotes();
    }

    async function loadAppointmentsForDropdown() {
        try {
            const select = document.getElementById('notePatient');
            if (!select) return;

            const appointments = await API.get('/clinical/notes/appointments/without-note');
            
            // Filter appointments specifically for DENTISTs (same dentist only - show all their appointments)
            let filteredAppointments = appointments;
            const currentUser = window.authService ? window.authService.getCurrentUser() : null;
            const isDentist = window.authService && window.authService.hasRole('DENTIST');
            
            if (isDentist && currentUser) {
                filteredAppointments = appointments.filter(a => {
                    const isSameDentist = a.dentistId === currentUser.id;
                    return isSameDentist;
                });
            }
            
            let html = '<option value="">Select appointment…</option>';
            filteredAppointments.forEach(a => {
                html += `<option value="${a.id}">${Utils.escapeHtml(a.patientName)} — Dr. ${Utils.escapeHtml(a.dentistName || 'Unknown')} - ${Utils.formatDateTime(a.startTime)}</option>`;
            });
            select.innerHTML = html;
        } catch (err) {
            console.error('Failed to load appointments', err);
        }
    }

    function getNoteContent(elId) {
        const el = document.getElementById(elId);
        if (!el) return '';
        // Get text content, stripping HTML but preserving line breaks
        return el.innerText || '';
    }

    function plainTextToRichContent(text) {
        // Convert plain text with bold headers into HTML with <b> tags
        const headers = ['Presenting complaint:', 'Examination:', 'Impression / Diagnosis:', 'Impression:', 'Diagnosis:', 'Treatment Plan:', 'Treatment Done:'];
        let html = text;
        headers.forEach(h => {
            html = html.replace(new RegExp(h.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'g'), '<b>' + h + '</b>');
        });
        // Convert newlines to <br>
        html = html.replace(/\n/g, '<br>');
        return html;
    }

    async function saveNote(e) {
        e.preventDefault();
        const appointmentId = document.getElementById('notePatient').value;
        const notesContent = getNoteContent('noteContent');

        if (!appointmentId) {
            Toast.show('Please select an appointment', 'error');
            return;
        }
        
        if (notesContent.trim().length < 10) {
            Toast.show('Please fill out the clinical notes', 'error');
            return;
        }

        try {
            const note = await API.post('/clinical/notes', {
                appointmentId, notesContent
            });

            const fileInput = document.getElementById('noteAttachments');
            if (fileInput && fileInput.files.length > 0) {
                const formData = new FormData();
                for (let i = 0; i < fileInput.files.length; i++) {
                    formData.append('files', fileInput.files[i]);
                }
                
                try {
                    await API.upload(`/clinical/notes/${note.id}/attachments`, formData);
                } catch (err) {
                    console.error('Failed to upload attachments', err);
                    Toast.show('Note saved, but failed to upload some attachments', 'warning');
                }
            }

            Toast.show('Note saved! Appointment marked as complete \u2014 receptionist has been notified for billing.', 'success');
            Modal.close('newNoteModal');
            
            // clear form
            document.getElementById('notePatient').value = '';
            const nc = document.getElementById('noteContent');
            if (nc) nc.innerText = "Presenting Complaint:\n\nExamination:\n\nImpression / Diagnosis:\n\nTreatment Plan:\n\nTreatment Done:\n";

            loadNotes();
            loadStats();
        } catch (err) {}
    }


    function openEditNote(data) {
        document.getElementById('editNoteId').value = data.id;
        document.getElementById('editNoteAppointmentId').value = data.appt;
        document.getElementById('editNotePatientInfo').textContent = `Patient: ${data.patient}`;
        
        const rawText = decodeURIComponent(data.nc || '');
        const enc = document.getElementById('editNoteContent');
        if (enc) enc.innerText = rawText;
        
        Modal.open('editNoteModal');
    }

    async function updateNote(e) {
        e.preventDefault();
        const noteId = document.getElementById('editNoteId').value;
        const appointmentId = document.getElementById('editNoteAppointmentId').value;
        const notesContent = getNoteContent('editNoteContent');

        if (notesContent.trim().length < 10) {
            Toast.show('Please fill out the clinical notes', 'error');
            return;
        }

        try {
            await API.put(`/clinical/notes/${noteId}`, { appointmentId, notesContent });
            Toast.show('Note updated successfully!', 'success');
            Modal.close('editNoteModal');
            loadNotes();
        } catch (err) {}
    }

    async function deleteNote(id) {
        if (!confirm('Are you sure you want to delete this clinical note? This action cannot be undone.')) return;

        try {
            await API.delete(`/clinical/notes/${id}`);
            Toast.show('Note deleted successfully!', 'success');
            loadNotes();
            loadStats();
        } catch (err) {
            // Error already displayed by API
        }
    }

    // Toggle SOAP card expansion
    window.toggleSoap = function(header) {
        const card = header.closest('.soap-card');
        const chevron = header.querySelector('.soap-card__chevron');
        card.classList.toggle('expanded');

        if (chevron) {
            chevron.style.transform = card.classList.contains('expanded') ? 'rotate(180deg)' : 'rotate(0deg)';
        }
    };

    // Public API
    return {
        goToPage,
        init: () => {
            loadStats();
            loadNotes();
            initSearch();
        }
    };
})();

// Initialize on load
document.addEventListener('DOMContentLoaded', () => {
    if (typeof ClinicalNotesPage !== 'undefined') {
        // Page already initialized via DOMContentLoaded in IIFE
    }
});

// Expose to global for inline handlers
window.ClinicalNotesPage = ClinicalNotesPage;