/**
 * DentaFlow — Document Management Module
 */
const docs = (() => {
    let allDocs = [];
    let currentPatientId = null;
    let currentCategory = 'ALL';
    let showArchived = false;
    let searchQuery = '';

    async function init() {
        await loadPatients();
        initDragDrop();
    }

    async function loadPatients() {
        try {
            const patients = await API.get('/patients');
            const list = Array.isArray(patients) ? patients : (patients.content || []);
            const opts = list.map(p =>
                `<option value="${p.id}">${p.firstName} ${p.lastName}</option>`
            ).join('');
            document.getElementById('docPatient').innerHTML =
                '<option value="">-- Select a patient --</option>' + opts;
            document.getElementById('uploadPatient').innerHTML = opts;
        } catch (e) {
            console.error('Failed to load patients:', e);
        }
    }

    async function loadForPatient(patientId) {
        if (!patientId) {
            allDocs = [];
            renderGrid();
            return;
        }
        currentPatientId = patientId;
        try {
            const archived = showArchived ? '' : '?archived=false';
            allDocs = await API.get(`/documents/patient/${patientId}${archived}`);
            updateCategoryCounts();
            renderGrid();
        } catch (e) {
            console.error('Failed to load documents:', e);
            allDocs = [];
            renderGrid();
        }
    }

    function updateCategoryCounts() {
        document.getElementById('catCountAll').textContent = allDocs.length;
    }

    function filterCategory(cat) {
        currentCategory = cat;
        document.querySelectorAll('.cat-item').forEach(el => {
            el.classList.toggle('active', el.dataset.cat === cat);
        });
        renderGrid();
    }

    function handleSearch(query) {
        searchQuery = query.toLowerCase();
        renderGrid();
    }

    function toggleArchived() {
        showArchived = document.getElementById('showArchived').checked;
        if (currentPatientId) loadForPatient(currentPatientId);
    }

    function renderGrid() {
        const grid = document.getElementById('docGrid');

        let filtered = allDocs;

        if (currentCategory !== 'ALL') {
            filtered = filtered.filter(d => (d.category === currentCategory || d.documentCategory === currentCategory));
        }

        if (searchQuery) {
            filtered = filtered.filter(d =>
                (d.originalFilename || '').toLowerCase().includes(searchQuery) ||
                (d.description || '').toLowerCase().includes(searchQuery)
            );
        }

        if (!currentPatientId) {
            grid.innerHTML = `<div style="grid-column:1/-1;text-align:center;padding:80px 20px;color:var(--text-tertiary);">
                <i class="fas fa-folder-open" style="font-size:3rem;display:block;margin-bottom:16px;opacity:0.2;"></i>
                Select a patient to view their documents.
            </div>`;
            return;
        }

        if (filtered.length === 0) {
            grid.innerHTML = `<div style="grid-column:1/-1;text-align:center;padding:60px 20px;color:var(--text-tertiary);">
                <i class="fas fa-file-alt" style="font-size:2.5rem;display:block;margin-bottom:12px;opacity:0.2;"></i>
                No documents found${currentCategory !== 'ALL' ? ' in this category' : ''}.
            </div>`;
            return;
        }

        grid.innerHTML = filtered.map(d => {
            const icon = getFileIcon(d.fileType, d.originalFilename);
            const badges = [];
            const docCat = d.category || d.documentCategory;
            if (docCat) {
                badges.push(`<span class="doc-badge doc-badge-cat">${formatCategory(docCat)}</span>`);
            }
            if (d.versionNumber > 1) {
                badges.push(`<span class="doc-badge doc-badge-ver">v${d.versionNumber}</span>`);
            }
            if (d.signedByUserId) {
                badges.push(`<span class="doc-badge doc-badge-signed"><i class="fas fa-check"></i> Signed</span>`);
            }
            if (d.archived) {
                badges.push(`<span class="doc-badge doc-badge-archived">Archived</span>`);
            }

            const size = d.sizeBytes ? formatSize(d.sizeBytes) : '';

            return `<div class="doc-card" ${d.archived ? 'style="opacity:0.6;"' : ''}>
                <div class="doc-card-icon ${icon.class}"><i class="fas ${icon.icon}"></i></div>
                <div class="doc-card-title" title="${Utils.escapeHtml(d.originalFilename)}">${Utils.escapeHtml(d.originalFilename || 'Untitled')}</div>
                <div class="doc-card-meta">
                    ${Utils.formatDate(d.createdAt)} ${size ? '&bull; ' + size : ''}
                    ${d.description ? '<br>' + Utils.escapeHtml(d.description) : ''}
                </div>
                <div class="doc-card-badges">${badges.join('')}</div>
                <div class="doc-card-actions">
                    <button class="doc-action-btn" onclick="docs.download('${d.id}')"><i class="fas fa-download"></i></button>
                    <button class="doc-action-btn" onclick="docs.showVersions('${d.id}')" title="Version History"><i class="fas fa-history"></i></button>
                    ${!d.signedByUserId ? `<button class="doc-action-btn" onclick="docs.sign('${d.id}')" title="Sign"><i class="fas fa-signature"></i></button>` : ''}
                    <button class="doc-action-btn" onclick="docs.uploadNewVersion('${d.id}')" title="New Version"><i class="fas fa-upload"></i></button>
                    ${!d.archived ? `<button class="doc-action-btn danger" onclick="docs.archive('${d.id}')" title="Archive"><i class="fas fa-archive"></i></button>` : ''}
                </div>
            </div>`;
        }).join('');
    }

    function getFileIcon(fileType, filename) {
        if (fileType && fileType.includes('pdf')) return { icon: 'fa-file-pdf', class: 'doc-icon-pdf' };
        if (fileType && fileType.includes('image')) return { icon: 'fa-file-image', class: 'doc-icon-img' };
        if (fileType && (fileType.includes('word') || fileType.includes('document'))) return { icon: 'fa-file-word', class: 'doc-icon-doc' };
        if (filename) {
            const ext = filename.split('.').pop().toLowerCase();
            if (['pdf'].includes(ext)) return { icon: 'fa-file-pdf', class: 'doc-icon-pdf' };
            if (['jpg', 'jpeg', 'png', 'gif', 'bmp'].includes(ext)) return { icon: 'fa-file-image', class: 'doc-icon-img' };
            if (['doc', 'docx'].includes(ext)) return { icon: 'fa-file-word', class: 'doc-icon-doc' };
        }
        return { icon: 'fa-file', class: 'doc-icon-other' };
    }

    function formatCategory(cat) {
        return (cat || '').replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, c => c.toUpperCase());
    }

    function formatSize(bytes) {
        if (bytes < 1024) return bytes + ' B';
        if (bytes < 1048576) return (bytes / 1024).toFixed(1) + ' KB';
        return (bytes / 1048576).toFixed(1) + ' MB';
    }

    // ── Actions ──

    function fileSelected(input) {
        if (input.files.length === 0) {
            document.getElementById('uploadFileName').textContent = 'PDF, PNG, JPG, DOCX — Max 10MB (Multiple files supported)';
        } else if (input.files.length === 1) {
            document.getElementById('uploadFileName').textContent = input.files[0].name;
        } else {
            document.getElementById('uploadFileName').textContent = `${input.files.length} files selected`;
        }
    }

    function initDragDrop() {
        const zone = document.getElementById('uploadZone');
        if (!zone) return;
        zone.addEventListener('dragover', e => { e.preventDefault(); zone.classList.add('dragover'); });
        zone.addEventListener('dragleave', () => zone.classList.remove('dragover'));
        zone.addEventListener('drop', e => {
            e.preventDefault();
            zone.classList.remove('dragover');
            const fileInput = document.getElementById('uploadFile');
            fileInput.files = e.dataTransfer.files;
            fileSelected(fileInput);
        });
    }

    async function upload() {
        const fileInput = document.getElementById('uploadFile');
        if (!fileInput.files || fileInput.files.length === 0) {
            Toast.show('Please select a file.', 'error');
            return;
        }
        const patientId = document.getElementById('uploadPatient').value;
        if (!patientId) {
            Toast.show('Please select a patient.', 'error');
            return;
        }

        const category = document.getElementById('uploadCategory').value;
        const desc = document.getElementById('uploadDescription').value;

        let successCount = 0;
        let failCount = 0;

        for (let i = 0; i < fileInput.files.length; i++) {
            const formData = new FormData();
            formData.append('file', fileInput.files[i]);
            formData.append('patientId', patientId);
            if (category) formData.append('category', category);
            if (desc) formData.append('description', desc);

            try {
                const result = await API.upload('/documents/upload', formData);
                if (result.success === false) {
                    failCount++;
                } else {
                    successCount++;
                }
            } catch (e) {
                failCount++;
            }
        }

        if (successCount > 0) {
            Toast.show(`${successCount} document(s) uploaded successfully!${failCount > 0 ? ` (${failCount} failed)` : ''}`, failCount > 0 ? 'warning' : 'success');
            Modal.close('uploadModal');
            loadDocuments();
        } else {
            Toast.show('Upload failed.', 'error');
        }
        
        document.getElementById('uploadFileName').textContent = 'PDF, PNG, JPG, DOCX — Max 10MB (Multiple files supported)';
    }

    async function download(id) {
        try {
            await API.downloadBlob(`/documents/${id}/download`, `document-${id}`);
        } catch (e) { /* Toast handled */ }
    }

    async function sign(id) {
        if (!confirm('Sign this document? This action cannot be undone.')) return;
        try {
            await API.put(`/documents/${id}/sign`);
            Toast.show('Document signed!', 'success');
            if (currentPatientId) loadForPatient(currentPatientId);
        } catch (e) { /* Toast handled */ }
    }

    async function archive(id) {
        if (!confirm('Archive this document?')) return;
        try {
            await API.put(`/documents/${id}/archive`);
            Toast.show('Document archived.', 'success');
            if (currentPatientId) loadForPatient(currentPatientId);
        } catch (e) { /* Toast handled */ }
    }

    function uploadNewVersion(id) {
        const input = document.createElement('input');
        input.type = 'file';
        input.onchange = async () => {
            if (!input.files[0]) return;
            const formData = new FormData();
            formData.append('file', input.files[0]);
            try {
                const result = await API.upload(`/documents/${id}/new-version`, formData);
                if (result.success === false) {
                    Toast.show(result.message || 'Upload failed', 'error');
                    return;
                }
                Toast.show('New version uploaded!', 'success');
                if (currentPatientId) loadForPatient(currentPatientId);
            } catch (e) {
                Toast.show('Version upload failed.', 'error');
            }
        };
        input.click();
    }

    async function showVersions(id) {
        document.getElementById('drawerOverlay').classList.add('open');
        document.getElementById('versionDrawer').classList.add('open');

        const container = document.getElementById('versionList');
        container.innerHTML = '<div style="padding:40px;text-align:center;color:var(--text-tertiary);">Loading...</div>';

        try {
            const versions = await API.get(`/documents/${id}/versions`);
            if (versions.length === 0) {
                container.innerHTML = '<div style="padding:40px;text-align:center;color:var(--text-tertiary);">No version history available.</div>';
                return;
            }

            container.innerHTML = versions.map(v => `
                <div class="version-item">
                    <div class="version-num">v${v.versionNumber || 1}</div>
                    <div style="flex:1;min-width:0;">
                        <div style="font-weight:700;font-size:0.85rem;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">
                            ${Utils.escapeHtml(v.originalFilename || 'File')}
                        </div>
                        <div style="font-size:0.78rem;color:var(--text-secondary);margin-top:2px;">
                            ${Utils.formatDate(v.createdAt)} &bull; ${formatSize(v.sizeBytes || 0)}
                            ${v.signedByUserId ? ' &bull; <span style="color:var(--success);">Signed</span>' : ''}
                        </div>
                    </div>
                    <button class="doc-action-btn" onclick="docs.download('${v.id}')" title="Download"><i class="fas fa-download"></i></button>
                </div>
            `).join('');
        } catch (e) {
            container.innerHTML = '<div style="padding:40px;text-align:center;color:var(--text-tertiary);">Failed to load versions.</div>';
        }
    }

    function closeDrawer() {
        document.getElementById('drawerOverlay').classList.remove('open');
        document.getElementById('versionDrawer').classList.remove('open');
    }

    function openUploadModal() {
        const select = document.getElementById('uploadPatient');
        if (select) {
            select.value = currentPatientId || '';
        }
        Modal.open('uploadModal');
    }

    return {
        init, loadForPatient, filterCategory, handleSearch, toggleArchived,
        upload, download, sign, archive, uploadNewVersion,
        showVersions, closeDrawer, fileSelected, openUploadModal
    };
})();
