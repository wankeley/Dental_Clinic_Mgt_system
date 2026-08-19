const inventory = {
    currentCategory: null,
    currentSearch: '',
    searchTimeout: null,

    async init() {
        // Ensure auth is initialized first
        if (window.authService && !window.authService.initialized) {
            await window.authService.init();
        }

        // Secondary check before loading data
        if (window.authService && !window.authService.hasPermission('INVENTORY_VIEW')) {
            console.error('[Inventory] Access Denied: Missing INVENTORY_VIEW permission.');
            if (window.Toast) {
                window.Toast.show("You do not have permission to view inventory data. Please refresh your session.", "error");
            }
            return;
        }

        await this.loadStats();
        await this.loadItems();
    },


    async loadStats() {
        try {
            const stats = await API.inventory.getStats();
            
            const els = {
                'statCriticalLow': stats.criticalLowCount,
                'statExpiringThirty': stats.expiringIn30Days,
                'statTotalItems': stats.totalItemsTracked
            };

            for (const [id, val] of Object.entries(els)) {
                const el = document.getElementById(id);
                if (el) el.innerText = val || 0;
            }
        } catch (error) {
            console.error('Error loading stats:', error);
        }
    },

    async loadItems(category = null, search = '') {
        try {
            let items = [];

            if (search) {
                items = await API.inventory.getItems(null, search);
            } else if (category) {
                items = await API.inventory.getItems(category, null);
            } else {
                items = await API.inventory.getItems(null, null);
            }

            const tbody = document.getElementById('inventoryTable');
            tbody.innerHTML = '';

            if (!items || items.length === 0) {
                tbody.innerHTML = '<tr><td colspan="7" style="text-align:center;padding:2rem;color:var(--text-secondary);">No items found</td></tr>';
                return;
            }

            items.forEach(item => {
                const row = this.renderItemRow(item);
                tbody.appendChild(row);
            });
        } catch (error) {
            console.error('Error loading items:', error);
            Toast.show('Failed to load inventory items', 'error');
        }
    },

    renderItemRow(item) {
        const tr = document.createElement('tr');
        const totalStock = item.sumTotalStock || 0;
        const isLowStock = item.isLowStock || false;
        const threshold = item.reorderThreshold || 10;

        // Color coding based on stock level
        let stockColor = 'var(--success)';
        let stockWidth = '85%';
        let healthColor = 'var(--success)';
        if (isLowStock) {
            stockColor = 'var(--danger)';
            stockWidth = '15%';
            healthColor = 'var(--danger)';
        } else if (totalStock < threshold * 1.5) {
            stockColor = 'var(--warning)';
            stockWidth = '50%';
            healthColor = 'var(--warning)';
        }

        const canEdit = window.authService && window.authService.hasPermission('INVENTORY_EDIT');

        const stockControlHtml = canEdit ? `
                <div class="stock-control">
                    <button class="stock-btn" onclick="inventory.adjustStock('${item.id}', -1)">−</button>
                    <input type="number" value="${totalStock}" style="width:40px;text-align:center;border:none;background:transparent;font-weight:600;outline:none;" readonly>
                    <button class="stock-btn" onclick="inventory.adjustStock('${item.id}', 1)">+</button>
                </div>
        ` : `
                <span style="font-weight:600; color:var(--text-secondary)">Read Only</span>
        `;

        const actionsHtml = canEdit ? `
                <div class="table-actions">
                    <button class="table-action-btn" title="Edit Item" onclick="inventory.editItem('${item.id}')">✎</button>
                    <button class="table-action-btn" title="View Batches" onclick="inventory.viewBatches('${item.id}', '${Utils.escapeHtml(item.name)}')">📦</button>
                    <button class="table-action-btn" title="Delete Item" onclick="inventory.deleteItem('${item.id}')">🗑</button>
                </div>
        ` : `
                <span style="color:var(--text-tertiary)">—</span>
        `;

        tr.innerHTML = `
            <td>
                <strong>${item.name || 'N/A'}</strong>
                <div style="font-size:0.75rem;color:var(--text-secondary);">${item.description || ''}</div>
            </td>
            <td><span class="badge badge-neutral">${item.category || 'N/A'}</span></td>
            <td>
                <div style="display:flex;justify-content:space-between;font-size:0.75rem;font-weight:600;color:${healthColor};">
                    <span>${totalStock} units</span>
                    <span>Threshold: ${threshold}</span>
                </div>
                <div class="progress-bar-bg">
                    <div class="progress-bar" style="width:${stockWidth};background:${stockColor};"></div>
                </div>
            </td>
            <td><strong style="font-size:1.1rem;color:${stockColor};">${totalStock}</strong></td>
            <td data-permission="INVENTORY_EDIT">
                ${stockControlHtml}
            </td>
            <td style="text-align:right;" data-permission="INVENTORY_EDIT">
                ${actionsHtml}
            </td>
        `;

        return tr;
    },

    async saveItem() {
        try {
            const name = document.getElementById('itemName').value.trim();
            const description = document.getElementById('itemDescription').value.trim();
            const category = document.getElementById('itemCategory').value;
            const reorderThreshold = parseInt(document.getElementById('itemReorderThreshold').value) || 10;
            const initialQuantity = parseInt(document.getElementById('itemInitialQuantity').value) || 0;
            const expiryDate = document.getElementById('itemExpiryDate').value;

            if (!name) {
                Toast.show('Item name is required', 'error');
                return;
            }

            const payload = {
                name,
                description,
                category,
                reorderThreshold,
                initialQuantity: initialQuantity > 0 ? initialQuantity : null,
                expiryDate: expiryDate || null
            };

            await API.inventory.createItem(payload);

            Modal.close('addItemModal');
            this.clearForm();
            Toast.show('Item added successfully', 'success');

            // Reload data
            await this.loadStats();
            await this.loadItems(this.currentCategory, this.currentSearch);
        } catch (error) {
            console.error('Error saving item:', error);
            Toast.show(error.message || 'Failed to save item', 'error');
        }
    },

    clearForm() {
        document.getElementById('itemName').value = '';
        document.getElementById('itemDescription').value = '';
        document.getElementById('itemCategory').value = 'CONSUMABLE';
        document.getElementById('itemReorderThreshold').value = '10';
        document.getElementById('itemInitialQuantity').value = '0';
        document.getElementById('itemExpiryDate').value = '';
    },

    async adjustStock(itemId, delta) {
        try {
            const reason = delta > 0 ? 'RECEIVING' : 'CONSUMPTION';
            const notes = delta > 0 ?
                `Manual stock addition of ${delta} units` :
                `Manual stock deduction of ${Math.abs(delta)} units`;

            await API.inventory.adjustStock(itemId, delta, reason, notes);

            Toast.show(`Stock adjusted by ${delta > 0 ? '+' : ''}${delta}`, 'success');

            // Reload data
            await this.loadStats();
            await this.loadItems(this.currentCategory, this.currentSearch);
        } catch (error) {
            console.error('Error adjusting stock:', error);
            Toast.show('Failed to adjust stock: ' + (error.message || 'Unknown error'), 'error');
        }
    },

    async editItem(itemId) {
        try {
            const item = await API.inventory.getItem(itemId);
            if (!item) {
                Toast.show('Item not found', 'error');
                return;
            }

            // Pre-populate form with item data
            document.getElementById('itemName').value = item.name || '';
            document.getElementById('itemDescription').value = item.description || '';
            document.getElementById('itemCategory').value = item.category || 'CONSUMABLE';
            document.getElementById('itemReorderThreshold').value = item.reorderThreshold || 10;
            document.getElementById('itemInitialQuantity').value = '0'; // Read-only on update
            document.getElementById('itemExpiryDate').value = '';

            // Change modal title to indicate edit mode
            document.querySelector('.modal__title').innerText = 'Edit Inventory Item';
            document.querySelector('[onclick="inventory.saveItem()"]').onclick = () => inventory.updateItem(itemId);

            Modal.open('addItemModal');
        } catch (error) {
            console.error('Error loading item for edit:', error);
            Toast.show('Failed to load item', 'error');
        }
    },

    async updateItem(itemId) {
        try {
            const name = document.getElementById('itemName').value.trim();
            const description = document.getElementById('itemDescription').value.trim();
            const category = document.getElementById('itemCategory').value;
            const reorderThreshold = parseInt(document.getElementById('itemReorderThreshold').value) || 10;

            if (!name) {
                Toast.show('Item name is required', 'error');
                return;
            }

            const payload = {
                name,
                description,
                category,
                reorderThreshold
            };

            await API.inventory.updateItem(itemId, payload);

            Modal.close('addItemModal');
            this.clearForm();
            document.querySelector('.modal__title').innerText = 'Add Inventory Item';
            document.querySelector('[onclick="inventory.saveItem()"]').onclick = () => inventory.saveItem();

            Toast.show('Item updated successfully', 'success');

            // Reload data
            await this.loadStats();
            await this.loadItems(this.currentCategory, this.currentSearch);
        } catch (error) {
            console.error('Error updating item:', error);
            Toast.show(error.message || 'Failed to update item', 'error');
        }
    },

    async deleteItem(itemId) {
        if (!confirm('Are you sure you want to delete this item?')) {
            return;
        }

        try {
            await API.inventory.deleteItem(itemId);
            Toast.show('Item deleted successfully', 'success');

            // Reload data
            await this.loadStats();
            await this.loadItems(this.currentCategory, this.currentSearch);
        } catch (error) {
            console.error('Error deleting item:', error);
            Toast.show('Failed to delete item', 'error');
        }
    },

    filterByCategory(category) {
        this.currentCategory = category;
        this.currentSearch = '';

        // Update active tab
        document.querySelectorAll('.tab-btn').forEach(btn => {
            btn.classList.remove('active');
        });
        if (category === null) {
            document.querySelector('[data-tab="all"]').classList.add('active');
        } else {
            const tab = document.querySelector(`[data-tab="${category.toLowerCase()}"]`);
            if (tab) tab.classList.add('active');
        }

        // Clear search
        const searchInput = document.getElementById('inventorySearch');
        if (searchInput) searchInput.value = '';

        // Reload items
        this.loadItems(category, '');
    },

    handleSearch(query) {
        this.currentSearch = query;
        this.currentCategory = null;

        // Clear tab active state
        document.querySelectorAll('.tab-btn').forEach(btn => {
            btn.classList.remove('active');
        });

        // Debounce search
        clearTimeout(this.searchTimeout);
        this.searchTimeout = setTimeout(() => {
            this.loadItems(null, query);
        }, 300);
    },

    async viewBatches(itemId, itemName) {
        const tbody = document.getElementById('batchTableBody');
        document.getElementById('batchModalTitle').innerText = `Batches: ${itemName}`;
        tbody.innerHTML = '<tr><td colspan="5" style="text-align:center;padding:1rem;">Loading batches...</td></tr>';
        Modal.open('batchModal');

        try {
            const item = await API.inventory.getItem(itemId);
            const batches = item.batches || [];
            
            if (batches.length === 0) {
                tbody.innerHTML = '<tr><td colspan="5" style="text-align:center;padding:2rem;color:var(--text-tertiary);">No active batches for this item.</td></tr>';
                return;
            }

            tbody.innerHTML = '';
            batches.forEach(b => {
                const tr = document.createElement('tr');
                const expiry = b.expiryDate ? new Date(b.expiryDate).toLocaleDateString() : 'N/A';
                const isExpired = b.expiryDate && new Date(b.expiryDate) < new Date();
                
                tr.innerHTML = `
                    <td style="font-family:monospace;font-size:0.8rem;">${Utils.escapeHtml(b.batchNumber || '—')}</td>
                    <td>${Utils.escapeHtml(b.supplier || '—')}</td>
                    <td style="color:${isExpired ? 'var(--danger)' : 'inherit'}; font-weight:${isExpired ? 'bold' : 'normal'};">
                        ${expiry} ${isExpired ? '(EXPIRED)' : ''}
                    </td>
                    <td style="font-weight:600;">${b.quantity}</td>
                    <td style="font-size:0.8rem;color:var(--text-secondary);">${Utils.escapeHtml(b.uom || 'units')}</td>
                `;
                tbody.appendChild(tr);
            });
        } catch (error) {
            console.error('Error loading batches:', error);
            tbody.innerHTML = '<tr><td colspan="5" style="text-align:center;padding:1rem;color:var(--danger);">Failed to load batches</td></tr>';
        }
    }
};