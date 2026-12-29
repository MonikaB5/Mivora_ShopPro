const API = '/api';
const pageRole = document.body.dataset.portal;
let currentUser = null;
let buyNowItem = null;

async function request(path, options = {}) {
    const headers = new Headers(options.headers || {});
    headers.set('Accept', 'application/json');
    if (!(options.body instanceof FormData)) {
        headers.set('Content-Type', 'application/json');
    }

    let response;
    try {
        response = await fetch(API + path, {
            ...options,
            headers,
            credentials: 'same-origin'
        });
    } catch {
        throw new Error(`Cannot reach MivoraShop at ${location.origin}. Check that the app is running.`);
    }

    const text = await response.text();
    let data = {};
    try {
        data = text ? JSON.parse(text) : {};
    } catch {
        data = { message: text };
    }
    if (!response.ok) {
        const error = new Error(data.detail || data.message || `Request failed (${response.status})`);
        error.status = response.status;
        throw error;
    }
    return data;
}

function escapeHtml(value) {
    return String(value ?? '').replace(/[&<>"']/g, character => ({
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#39;'
    })[character]);
}

function money(value) {
    return '₹' + Number(value || 0).toLocaleString('en-IN', {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    });
}

function message(id, text, isError = false) {
    const element = document.getElementById(id);
    if (!element) return;
    element.textContent = text;
    element.classList.toggle('error-message', isError);
}

function toast(text) {
    const element = document.getElementById('toast');
    if (!element) return;
    element.textContent = text;
    element.style.display = 'block';
    setTimeout(() => element.style.display = 'none', 3200);
}

function showTable(headers, rows) {
    if (!rows.length) return '<p class="muted">No records found.</p>';
    return `<div class="data-table-wrap"><table class="data-table">
        <thead><tr>${headers.map(header => `<th>${escapeHtml(header)}</th>`).join('')}</tr></thead>
        <tbody>${rows.map(row => `<tr>${row.map(cell => `<td>${cell}</td>`).join('')}</tr>`).join('')}</tbody>
    </table></div>`;
}

function rolePage(role) {
    return `/${role.toLowerCase()}.html`;
}

function setAuthenticated(user) {
    currentUser = user;
    const auth = document.getElementById(`${pageRole.toLowerCase()}Auth`);
    const content = document.getElementById(`${pageRole.toLowerCase()}Content`);
    if (auth) auth.classList.add('hidden');
    if (content) content.classList.remove('hidden');
    document.getElementById('logoutButton')?.classList.remove('hidden');
}

function setUnauthenticated() {
    currentUser = null;
    const auth = document.getElementById(`${pageRole.toLowerCase()}Auth`);
    const content = document.getElementById(`${pageRole.toLowerCase()}Content`);
    if (auth) auth.classList.remove('hidden');
    if (content) content.classList.add('hidden');
    document.getElementById('logoutButton')?.classList.add('hidden');
}

function redirectForRole(user) {
    if (pageRole === 'home' || user.role !== pageRole) {
        window.location.assign(rolePage(user.role));
        return true;
    }
    return false;
}

async function login(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const submitButton = form.querySelector('button');
    const messageId = pageRole === 'home' ? 'homeMessage' : 'authMessage';
    const values = Object.fromEntries(new FormData(form));
    if (submitButton) submitButton.disabled = true;
    message(messageId, 'Signing in…');
    try {
        const user = await request('/auth/login', {
            method: 'POST',
            body: JSON.stringify(values)
        });
        if (pageRole !== 'home' && user.role !== pageRole) {
            message('authMessage', `This account is ${user.role.toLowerCase()}. Opening the correct portal…`);
            window.location.assign(rolePage(user.role));
            return;
        }
        if (redirectForRole(user)) return;
        message(messageId, '');
        if (user.role === 'CUSTOMER') {
            await initializeCustomer(user);
        } else if (user.role === 'SELLER') {
            await initializeSeller(user);
        } else if (user.role === 'ADMIN') {
            await initializeAdmin(user);
        }
    } catch (error) {
        const errorMessage = error.status === 401
            ? 'Invalid email or password, or the account is not approved.'
            : error.message;
        message(messageId, errorMessage, true);
    } finally {
        if (submitButton) submitButton.disabled = false;
    }
}

async function register(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const values = Object.fromEntries(new FormData(form));
    try {
        const registrationPath = pageRole === 'SELLER'
            ? '/auth/seller/register'
            : '/auth/register';
        const user = await request(registrationPath, {
            method: 'POST',
            body: JSON.stringify(values)
        });
        form.reset();
        message('authMessage', user.role === 'SELLER'
            ? 'Seller application submitted. You can log in after admin approval.'
            : 'Customer account created. Please sign in.');
        document.querySelector('[data-auth-tab="login"]')?.click();
    } catch (error) {
        message('authMessage', error.message, true);
    }
}

async function logout() {
    try {
        await request('/auth/logout', { method: 'POST' });
        window.location.assign('/');
    } catch (error) {
        toast(error.message);
    }
}

async function loadCategories(selectId) {
    const select = document.getElementById(selectId);
    if (!select) return;
    const categories = await request('/categories');
    select.innerHTML = '<option value="">All categories</option>' + categories.map(category =>
        `<option value="${category.id}">${escapeHtml(category.name)}</option>`).join('');
}

async function loadCustomerProducts() {
    const form = document.getElementById('productFilterForm');
    if (!form) return;
    const values = Object.fromEntries(new FormData(form));
    const params = new URLSearchParams();
    for (const key of ['q', 'categoryId', 'brand', 'color', 'size', 'maxPrice', 'sort']) {
        if (values[key] && String(values[key]).trim()) params.set(key, String(values[key]).trim());
    }
    const container = document.getElementById('productList');
    container.innerHTML = '<p class="muted">Loading products…</p>';
    try {
        const products = await request(`/products?${params.toString()}`);
        // Populate brand facet dropdown once
        const brandSel = document.getElementById('brandFilter');
        if (brandSel && brandSel.options.length <= 1) {
            const brands = [...new Set(products.map(p => p.brand).filter(Boolean))].sort();
            brands.forEach(b => {
                const opt = document.createElement('option');
                opt.value = b; opt.textContent = b;
                brandSel.appendChild(opt);
            });
        }
        const sumEl = document.getElementById('catalogSummary');
        if (sumEl) sumEl.textContent = `${products.length} product(s) found`;

        container.innerHTML = products.length ? products.map(product => {
            const disc = Number(product.discountPercentage || 0);
            const hasOld = product.originalPrice && Number(product.originalPrice) > Number(product.price);
            return `
            <article class="product">
                <a class="product-img-wrap" href="/product.html?id=${product.id}">
                    <img src="${escapeHtml(product.imageUrl || '/product-placeholder.svg')}" alt="${escapeHtml(product.name)}" loading="lazy" onerror="this.onerror=null;this.src='/product-placeholder.svg'">
                    ${disc > 0 ? `<span class="discount-badge">${disc.toFixed(0)}% OFF</span>` : ''}
                </a>
                <button type="button" class="wish-float" title="Add to wishlist" onclick="window.MV?.quickWish(${product.id}, this)">♡</button>
                <div class="product-info">
                    <p class="eyebrow">${escapeHtml(product.brand || product.shopName || 'MIVORASHOP')}</p>
                    <h3><a href="/product.html?id=${product.id}">${escapeHtml(product.name)}</a></h3>
                    ${Number(product.ratingAvg || 0) > 0 ? `<div><span class="rating-pill">★ ${Number(product.ratingAvg).toFixed(1)} (${product.reviewCount || 0})</span></div>` : ''}
                    <div class="price-row">
                        <span class="price">${money(product.price)}</span>
                        ${hasOld ? `<span class="old-price">${money(product.originalPrice)}</span>` : ''}
                    </div>
                    <p class="muted" style="margin:0">${Number(product.stock || 0) > 0 ? `${product.stock} available` : 'Out of stock'} · ${escapeHtml(product.shopName || product.sellerName)}</p>
                    <div class="action-group">
                        <button class="primary-btn" data-add-cart="${product.id}" ${Number(product.stock || 0) < 1 ? 'disabled' : ''}>Add to Cart</button>
                        <a class="secondary-btn btn-sm" href="/checkout.html?buyNow=${product.id}&qty=1">Buy Now</a>
                        <a class="text-btn btn-sm" href="/product.html?id=${product.id}">Details</a>
                    </div>
                </div>
            </article>`;
        }).join('') : '<div class="empty-state" style="grid-column:1/-1"><h3>No products found</h3><p>Try adjusting your filters or search keyword.</p></div>';
    } catch (error) {
        container.textContent = error.message;
    }
}

async function showProductDetails(id) {
    try {
        const product = await request(`/products/${id}`);
        document.getElementById('productDetails').innerHTML = `
            <img class="dialog-product-image" src="${escapeHtml(product.imageUrl || 'https://placehold.co/600x420/e9eee7/315342?text=MivoraShop')}" alt="${escapeHtml(product.name)}">
            <p class="eyebrow">${escapeHtml(product.brand || 'MIVORA FIND')}</p>
            <h2>${escapeHtml(product.name)}</h2>
            <p>${escapeHtml(product.description || 'No description provided.')}</p>
            <p><b>${money(product.price)}</b> · ${product.stock} available</p>
            <p>Sold by ${escapeHtml(product.sellerName)}${product.shopName ? ` · ${escapeHtml(product.shopName)}` : ''}</p>
            <button class="primary-btn" data-add-cart="${product.id}">Add to cart</button>
            <button class="text-btn" data-buy-now="${product.id}">Buy now</button>`;
        document.getElementById('productDialog').showModal();
    } catch (error) {
        toast(error.message);
    }
}

async function addToCart(productId) {
    try {
        await request('/cart/items', {
            method: 'POST',
            body: JSON.stringify({ productId: Number(productId), quantity: 1 })
        });
        await loadCart();
        toast('Added to cart');
    } catch (error) {
        toast(error.message);
    }
}

async function loadCart() {
    const container = document.getElementById('cartList');
    try {
        const items = await request('/cart');
        document.getElementById('cartCount').textContent =
            items.reduce((sum, item) => sum + item.quantity, 0);
        container.innerHTML = items.length ? showTable(
            ['Product', 'Unit price', 'Quantity', 'Total', 'Action'],
            items.map(item => [
                escapeHtml(item.name),
                money(item.price),
                `<input class="item-quantity" type="number" min="1" max="99" value="${item.quantity}" data-cart-quantity="${item.cartItemId}" aria-label="Quantity for ${escapeHtml(item.name)}">`,
                money(item.lineTotal),
                `<div class="action-group"><button class="secondary-btn" data-update-cart="${item.cartItemId}" data-product-id="${item.productId}">Update</button><button class="text-btn" data-remove-cart="${item.cartItemId}">Remove</button></div>`
            ])) : '<p class="muted">Your cart is empty. Browse products to add items.</p>';
    } catch (error) {
        container.textContent = error.message;
    }
}

async function updateCartItem(id, productId) {
    const input = document.querySelector(`[data-cart-quantity="${id}"]`);
    try {
        await request(`/cart/items/${id}`, {
            method: 'PUT',
            body: JSON.stringify({ productId: Number(productId), quantity: Number(input.value) })
        });
        await loadCart();
    } catch (error) {
        toast(error.message);
    }
}

async function removeCartItem(id) {
    try {
        await request(`/cart/items/${id}`, { method: 'DELETE' });
        await loadCart();
    } catch (error) {
        toast(error.message);
    }
}

function buyNow(productId) {
    buyNowItem = { productId: Number(productId), quantity: 1 };
    document.getElementById('checkoutForm').scrollIntoView({ behavior: 'smooth' });
    message('checkoutMessage', 'Buy now selected. Enter delivery details and place the order.');
}

async function submitCheckout(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    const payload = { ...values, ...(buyNowItem || {}) };
    try {
        const order = await request('/orders/checkout', {
            method: 'POST',
            body: JSON.stringify(payload)
        });
        buyNowItem = null;
        message('checkoutMessage', `Your order has been successfully confirmed! Order ${order.orderNumber} · ${money(order.totalAmount)} · ${order.paymentStatus}`);
        await Promise.all([loadCart(), loadOrders()]);
    } catch (error) {
        message('checkoutMessage', error.message, true);
    }
}

async function loadOrders() {
    const container = document.getElementById('orderList');
    try {
        const orders = await request('/orders/my-orders');
        container.innerHTML = orders.length ? showTable(
            ['Order', 'Date', 'Total', 'Payment', 'Status', 'Details'],
            orders.map(order => [
                escapeHtml(order.orderNumber),
                escapeHtml(order.createdAt ? new Date(order.createdAt).toLocaleDateString() : ''),
                money(order.totalAmount),
                escapeHtml(order.paymentStatus),
                escapeHtml(order.status),
                `<button class="text-btn" data-order-details="${order.id}">View details</button>`
            ])) : '<p class="muted">No orders yet.</p>';
    } catch (error) {
        container.textContent = error.message;
    }
}

async function showOrderDetails(id) {
    try {
        const result = await request(`/orders/my-orders/${id}`);
        const detail = document.getElementById('orderDetails');
        detail.innerHTML = `<h3>${escapeHtml(result.order.orderNumber)}</h3>
            <p>${escapeHtml(result.order.shippingName)} · ${escapeHtml(result.order.shippingAddress)}</p>
            ${showTable(['Product', 'Quantity', 'Unit price', 'Line total'], result.items.map(item => [
                escapeHtml(item.productName), item.quantity, money(item.unitPrice), money(item.lineTotal)
            ]))}`;
        detail.classList.remove('hidden');
    } catch (error) {
        toast(error.message);
    }
}

async function saveProfile(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    try {
        currentUser = await request('/auth/profile', {
            method: 'PUT',
            body: JSON.stringify(values)
        });
        message('profileMessage', 'Profile updated.');
    } catch (error) {
        message('profileMessage', error.message, true);
    }
}

async function initializeCustomer(user) {
    setAuthenticated(user);
    document.getElementById('profileForm').elements.fullName.value = user.fullName;
    document.getElementById('profileForm').elements.email.value = user.email;
    document.getElementById('profileForm').elements.phone.value = user.phone || '';
    document.getElementById('profileForm').elements.deliveryAddress.value = user.deliveryAddress || '';
    const checkout = document.getElementById('checkoutForm');
    checkout.elements.shippingName.value = user.fullName || '';
    checkout.elements.shippingPhone.value = user.phone || '';
    checkout.elements.shippingAddress.value = user.deliveryAddress || '';
    try {
        await loadCategories('categoryFilter');
    } catch (error) {
        message('authMessage', error.message, true);
    }
    await Promise.all([loadCustomerProducts(), loadCart(), loadOrders()]);
    if (typeof window.loadDiscovery === 'function') window.loadDiscovery();
    if (typeof window.loadAddressesUI === 'function') window.loadAddressesUI();
    if (window.MV) window.MV.refreshHeaderCounts();
}

async function loadSellerProducts() {
    const products = await request('/seller/products');
    const target = document.getElementById('sellerProducts');
    target.innerHTML = products.length ? showTable(
        ['Product', 'Category', 'Price', 'Stock', 'Status', 'Actions'],
        products.map(product => [
            `<div class="seller-product-cell"><img class="seller-product-thumb" src="${escapeHtml(product.imageUrl || '/product-placeholder.svg')}" alt=""><span>${escapeHtml(product.name)}</span></div>`,
            escapeHtml(product.categoryId ?? '—'),
            money(product.price),
            product.stock,
            escapeHtml(product.status),
            `<div class="action-group"><button class="secondary-btn" data-edit-product="${product.id}">Edit</button><button class="text-btn" data-unpublish-product="${product.id}">Unpublish</button></div>`
        ])) : '<p class="muted">No products yet. Add your first product above.</p>';
    document.getElementById('sellerStock').textContent =
        products.reduce((sum, product) => sum + Number(product.stock || 0), 0);
}

async function loadSellerDashboard() {
    try {
        const data = await request('/seller/dashboard');
        document.getElementById('sellerTotalProducts').textContent = data.totalProducts;
        document.getElementById('sellerProductsSold').textContent = data.productsSold;
        document.getElementById('sellerTotalOrders').textContent = data.totalOrders;
        document.getElementById('sellerTotalSales').textContent = money(data.totalSales);
        document.getElementById('sellerCommission').textContent = money(data.commission);
        document.getElementById('sellerNetEarnings').textContent = money(data.netEarnings);
        document.getElementById('sellerPendingOrders').textContent = data.pendingOrders;
        const shop = data.shop || {};
        document.getElementById('sellerProfile').innerHTML = `<h2>${escapeHtml(shop.shopName || 'My shop')}</h2>
            <p>Owner: ${escapeHtml(shop.ownerName || '')}</p><p>Address: ${escapeHtml(shop.shopAddress || '')}</p>
            <p>Approval status: ${escapeHtml(shop.approvalStatus || '')}</p>`;
    } catch (error) {
        toast(error.message);
    }
}

async function saveProduct(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const formData = new FormData(form);
    const productId = formData.get('id');
    const imageFile = formData.get('imageFile');
    const values = Object.fromEntries(formData);
    delete values.id;
    delete values.imageFile;
    values.price = Number(values.price);
    values.stock = Number(values.stock);
    values.categoryId = values.categoryId ? Number(values.categoryId) : null;
    values.originalPrice = values.originalPrice ? Number(values.originalPrice) : null;
    values.discountPercentage = values.discountPercentage ? Number(values.discountPercentage) : 0;
    values.lowStockThreshold = values.lowStockThreshold ? Number(values.lowStockThreshold) : 5;

    try {
        if (imageFile instanceof File && imageFile.size) {
            const upload = new FormData();
            upload.append('file', imageFile);
            const result = await request('/seller/product-images', {
                method: 'POST',
                body: upload
            });
            values.imageUrl = result.imageUrl;
        }
        const saved = await request(productId
            ? `/seller/products/${productId}`
            : '/seller/products', {
            method: productId ? 'PUT' : 'POST',
            body: JSON.stringify(values)
        });
        form.reset();
        form.elements.id.value = '';
        document.getElementById('productSubmit').textContent = 'Publish product';
        message('productMessage', `${productId ? 'Updated' : 'Published'} ${saved.name}.`);
        await Promise.all([loadSellerProducts(), loadSellerDashboard()]);
    } catch (error) {
        message('productMessage', error.message, true);
    }
}

async function editProduct(id) {
    try {
        const product = await request(`/seller/products/${id}`);
        const form = document.getElementById('productForm');
        for (const [key, value] of Object.entries(product)) {
            if (form.elements[key]) form.elements[key].value = value ?? '';
        }
        form.elements.id.value = product.id;
        document.getElementById('productSubmit').textContent = 'Update product';
        form.scrollIntoView({ behavior: 'smooth' });
    } catch (error) {
        toast(error.message);
    }
}

async function unpublishProduct(id) {
    if (!confirm('Unpublish this product?')) return;
    try {
        await request(`/seller/products/${id}`, { method: 'DELETE' });
        await Promise.all([loadSellerProducts(), loadSellerDashboard()]);
    } catch (error) {
        toast(error.message);
    }
}

async function loadSellerOrders() {
    const items = await request('/seller/orders');
    document.getElementById('sellerOrderList').innerHTML = showTable(
        ['Order', 'Customer', 'Products and unit prices', 'Quantity', 'Sales', 'Commission', 'Status', 'Actions'],
        items.map(item => {
            const nextStatus = {
                PLACED: 'PROCESSING',
                PROCESSING: 'SHIPPED',
                SHIPPED: 'DELIVERED'
            }[item.status];
            const action = !item.canManageStatus
                ? 'Admin-managed multi-seller order'
                : nextStatus
                    ? `<button class="text-btn" data-seller-order-status="${item.orderId}" data-status="${nextStatus}">Mark ${nextStatus}</button>`
                    : 'No further updates';
            return [
                escapeHtml(item.orderNumber), escapeHtml(item.customerName),
                (item.items || []).map(line =>
                    `${escapeHtml(line.productName)} × ${line.quantity} · ${money(line.unitPrice)} each · ${money(line.lineTotal)} total`
                ).join('<br>'),
                item.quantity, money(item.amount),
                money(item.commission), escapeHtml(item.status), action
            ];
        }));
}

async function updateSellerOrderStatus(id, status) {
    try {
        await request(`/seller/orders/${id}/status`, {
            method: 'PUT',
            body: JSON.stringify({ status })
        });
        await Promise.all([loadSellerOrders(), loadSellerDashboard(), loadSellerReport()]);
    } catch (error) {
        toast(error.message);
    }
}

async function loadSellerReport() {
    const report = await request('/seller/reports/sales');
    document.getElementById('sellerReport').innerHTML = [
        ['Today', report.todaySales], ['Last 7 days', report.weeklySales],
        ['Last 30 days', report.monthlySales], ['Gross sales', report.totalSales],
        ['Commission', report.commission], ['Net earnings', report.netEarnings]
    ].map(([label, amount]) => `<div class="stat-card"><span>${label}</span><h2>${money(amount)}</h2></div>`).join('');
}

async function initializeSeller(user) {
    setAuthenticated(user);
    document.getElementById('sellerWelcome').textContent = `Welcome, ${user.fullName}`;
    await loadCategories('sellerCategory');
    await Promise.all([
        loadSellerDashboard(), loadSellerProducts(), loadSellerOrders(), loadSellerReport()
    ]);
    if (typeof window.loadSellerEnterprise === 'function') window.loadSellerEnterprise();
}

async function adminAction(path, options = {}) {
    try {
        await request(path, options);
        await loadAdminData();
    } catch (error) {
        toast(error.message);
    }
}

async function loadAdminData() {
    const [dashboard, customers, sellers, products, categories, orders, sellerReport, customerReport, recent] =
        await Promise.all([
            request('/admin/dashboard'), request('/admin/customers'),
            request('/admin/sellers'), request('/admin/products'),
            request('/admin/categories'), request('/admin/orders'),
            request('/admin/reports/sellers'), request('/admin/reports/customers'),
            request('/admin/transactions/recent')
        ]);

    document.getElementById('adminCustomers').textContent = dashboard.totalCustomers;
    document.getElementById('adminSellers').textContent = dashboard.totalSellers;
    document.getElementById('adminProducts').textContent = dashboard.totalProducts;
    document.getElementById('adminOrdersCount').textContent = dashboard.totalOrders;
    document.getElementById('adminProductsSold').textContent = dashboard.productsSold;
    document.getElementById('adminRevenue').textContent = money(dashboard.totalRevenue);
    document.getElementById('adminCommission').textContent = money(dashboard.totalCommission);
    document.getElementById('adminCommissionRate').textContent = dashboard.commissionRate;
    document.getElementById('adminPendingSellersCount').textContent = dashboard.pendingSellers;

    document.getElementById('customerTable').innerHTML = showTable(
        ['Name', 'Email', 'Phone', 'Orders', 'Status', 'Action'],
        customers.map(customer => [
            escapeHtml(customer.fullName), escapeHtml(customer.email),
            escapeHtml(customer.phone || '—'), customer.totalOrders,
            escapeHtml(customer.status),
            `<button class="text-btn" data-customer-status="${customer.id}" data-status="${customer.status === 'ACTIVE' ? 'BLOCKED' : 'ACTIVE'}">${customer.status === 'ACTIVE' ? 'Block' : 'Unblock'}</button>`
        ]));

    document.getElementById('sellerTable').innerHTML = showTable(
        ['Seller', 'Email', 'Shop', 'Status', 'Action'],
        sellers.map(seller => [
            escapeHtml(seller.fullName), escapeHtml(seller.email),
            escapeHtml(seller.shopName || '—'), escapeHtml(seller.status),
            seller.status === 'PENDING'
                ? `<div class="action-group"><button class="text-btn" data-seller-status="${seller.id}" data-status="APPROVED">Approve</button><button class="text-btn" data-seller-status="${seller.id}" data-status="REJECTED">Reject</button></div>`
                : `<button class="text-btn" data-seller-status="${seller.id}" data-status="${seller.status === 'APPROVED' ? 'REJECTED' : 'APPROVED'}">${seller.status === 'APPROVED' ? 'Suspend' : 'Approve'}</button>`
        ]));

    document.getElementById('productTable').innerHTML = showTable(
        ['Product', 'Seller ID', 'Category ID', 'Price', 'Stock', 'Status'],
        products.map(product => [
            escapeHtml(product.name), escapeHtml(product.sellerId ?? '—'),
            escapeHtml(product.categoryId ?? '—'), money(product.price),
            product.stock, `${escapeHtml(product.status)} <button class="text-btn" data-product-status="${product.id}" data-status="${product.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE'}">${product.status === 'ACTIVE' ? 'Unlist' : 'List'}</button>`
        ]));

    document.getElementById('categoryTable').innerHTML = showTable(
        ['Category', 'Description', 'Action'],
        categories.map(category => [
            escapeHtml(category.name), escapeHtml(category.description || ''),
            `<button class="text-btn" data-delete-category="${category.id}">Delete</button>`
        ]));

    document.getElementById('orderTable').innerHTML = showTable(
        ['Order', 'Customer', 'Delivery address', 'Date', 'Total', 'Commission', 'Payment', 'Status'],
        orders.map(order => [
            escapeHtml(order.orderNumber), escapeHtml(order.customerName),
            escapeHtml(order.shippingAddress || ''),
            escapeHtml(order.createdAt ? new Date(order.createdAt).toLocaleDateString() : ''),
            money(order.totalAmount), money(order.commissionAmount),
            escapeHtml(order.paymentStatus),
            `<select data-order-status="${order.id}" aria-label="Status for ${escapeHtml(order.orderNumber)}">
                ${['PLACED', 'PROCESSING', 'SHIPPED', 'DELIVERED', 'CANCELLED'].map(status =>
                    `<option ${order.status === status ? 'selected' : ''}>${status}</option>`).join('')}
            </select><button class="text-btn" data-save-order-status="${order.id}">Save</button>`
        ]));

    document.getElementById('sellerReport').innerHTML = showTable(
        ['Seller', 'Orders', 'Products sold', 'Gross sales', 'Commission', 'Net earnings'],
        sellerReport.map(row => [
            escapeHtml(row.sellerName), row.totalOrders, row.productsSold,
            money(row.totalSales), money(row.commission), money(row.netEarnings)
        ]));
    document.getElementById('customerReport').innerHTML = showTable(
        ['Customer', 'Email', 'Orders', 'Total spent'],
        customerReport.map(row => [
            escapeHtml(row.customerName), escapeHtml(row.email), row.orders, money(row.totalSpent)
        ]));
    document.getElementById('recentTransactions').innerHTML =
        `<h2>Recent transactions</h2>${recent.length
            ? showTable(['Order', 'Customer', 'Total', 'Status'], recent.map(order => [
                escapeHtml(order.orderNumber), escapeHtml(order.customerName),
                money(order.totalAmount), escapeHtml(order.status)
            ]))
            : '<p class="muted">No transactions yet.</p>'}`;
}

async function initializeAdmin(user) {
    setAuthenticated(user);
    await loadAdminData();
    if (typeof window.loadAdminEnterprise === 'function') window.loadAdminEnterprise();
}

function bindPortalEvents() {
    document.getElementById('loginForm')?.addEventListener('submit', login);
    document.getElementById('registerForm')?.addEventListener('submit', register);
    document.getElementById('homeLoginForm')?.addEventListener('submit', login);
    document.getElementById('logoutButton')?.addEventListener('click', logout);

    document.querySelectorAll('[data-auth-tab]').forEach(button => {
        button.addEventListener('click', () => {
            document.querySelectorAll('[data-auth-tab]').forEach(tab => tab.classList.toggle('active', tab === button));
            document.getElementById('loginForm')?.classList.toggle('hidden', button.dataset.authTab !== 'login');
            document.getElementById('registerForm')?.classList.toggle('hidden', button.dataset.authTab !== 'register');
        });
    });

    document.getElementById('productFilterForm')?.addEventListener('submit', event => {
        event.preventDefault();
        loadCustomerProducts();
    });
    document.getElementById('clearFilters')?.addEventListener('click', () => {
        document.getElementById('productFilterForm').reset();
        loadCustomerProducts();
    });
    document.getElementById('productList')?.addEventListener('click', event => {
        const details = event.target.closest('[data-product-details]');
        const add = event.target.closest('[data-add-cart]');
        const buy = event.target.closest('[data-buy-now]');
        if (details) showProductDetails(details.dataset.productDetails);
        if (add) addToCart(add.dataset.addCart);
        if (buy) buyNow(buy.dataset.buyNow);
    });
    document.getElementById('productDetails')?.addEventListener('click', event => {
        const add = event.target.closest('[data-add-cart]');
        const buy = event.target.closest('[data-buy-now]');
        if (add) addToCart(add.dataset.addCart);
        if (buy) {
            buyNow(buy.dataset.buyNow);
            document.getElementById('productDialog').close();
        }
    });
    document.getElementById('closeProductDialog')?.addEventListener('click', () =>
        document.getElementById('productDialog').close());
    document.getElementById('cartList')?.addEventListener('click', event => {
        const remove = event.target.closest('[data-remove-cart]');
        const update = event.target.closest('[data-update-cart]');
        if (remove) removeCartItem(remove.dataset.removeCart);
        if (update) updateCartItem(update.dataset.updateCart, update.dataset.productId);
    });
    document.getElementById('checkoutForm')?.addEventListener('submit', submitCheckout);
    document.getElementById('orderList')?.addEventListener('click', event => {
        const button = event.target.closest('[data-order-details]');
        if (button) showOrderDetails(button.dataset.orderDetails);
    });
    document.getElementById('profileForm')?.addEventListener('submit', saveProfile);

    document.getElementById('productForm')?.addEventListener('submit', saveProduct);
    document.getElementById('resetProduct')?.addEventListener('click', () => {
        const form = document.getElementById('productForm');
        form.reset();
        form.elements.id.value = '';
        document.getElementById('productSubmit').textContent = 'Publish product';
    });
    document.getElementById('sellerProducts')?.addEventListener('click', event => {
        const edit = event.target.closest('[data-edit-product]');
        const unpublish = event.target.closest('[data-unpublish-product]');
        if (edit) editProduct(edit.dataset.editProduct);
        if (unpublish) unpublishProduct(unpublish.dataset.unpublishProduct);
    });
    document.getElementById('sellerOrderList')?.addEventListener('click', event => {
        const button = event.target.closest('[data-seller-order-status]');
        if (button) {
            updateSellerOrderStatus(
                button.dataset.sellerOrderStatus,
                button.dataset.status
            );
        }
    });
    document.getElementById('refreshSeller')?.addEventListener('click', () =>
        Promise.all([loadSellerDashboard(), loadSellerProducts(), loadSellerOrders(), loadSellerReport()]));
    document.getElementById('categoryForm')?.addEventListener('submit', async event => {
        event.preventDefault();
        try {
            await request('/admin/categories', {
                method: 'POST',
                body: JSON.stringify(Object.fromEntries(new FormData(event.currentTarget)))
            });
            event.currentTarget.reset();
            message('categoryMessage', 'Category created.');
            await loadAdminData();
        } catch (error) {
            message('categoryMessage', error.message, true);
        }
    });
    document.getElementById('customerTable')?.addEventListener('click', event => {
        const button = event.target.closest('[data-customer-status]');
        if (button) adminAction(`/admin/customers/${button.dataset.customerStatus}/status`, {
            method: 'PUT', body: JSON.stringify({ status: button.dataset.status })
        });
    });
    document.getElementById('sellerTable')?.addEventListener('click', event => {
        const button = event.target.closest('[data-seller-status]');
        if (button) adminAction(`/admin/sellers/${button.dataset.sellerStatus}/status`, {
            method: 'PUT', body: JSON.stringify({ status: button.dataset.status })
        });
    });
    document.getElementById('productTable')?.addEventListener('click', event => {
        const button = event.target.closest('[data-product-status]');
        if (button) adminAction(`/admin/products/${button.dataset.productStatus}/status`, {
            method: 'PUT', body: JSON.stringify({ status: button.dataset.status })
        });
    });
    document.getElementById('categoryTable')?.addEventListener('click', event => {
        const button = event.target.closest('[data-delete-category]');
        if (button && confirm('Delete this category?')) {
            adminAction(`/admin/categories/${button.dataset.deleteCategory}`, { method: 'DELETE' });
        }
    });
    document.getElementById('orderTable')?.addEventListener('click', event => {
        const button = event.target.closest('[data-save-order-status]');
        if (!button) return;
        const select = document.querySelector(`[data-order-status="${button.dataset.saveOrderStatus}"]`);
        adminAction(`/admin/orders/${button.dataset.saveOrderStatus}/status`, {
            method: 'PUT', body: JSON.stringify({ status: select.value })
        });
    });
    for (const [buttonId, loader] of [
        ['refreshAdmin', loadAdminData], ['refreshCustomers', loadAdminData],
        ['refreshSellers', loadAdminData], ['refreshProducts', loadAdminData],
        ['refreshOrders', loadAdminData]
    ]) {
        document.getElementById(buttonId)?.addEventListener('click', loader);
    }
}

async function initialize() {
    bindPortalEvents();
    try {
        const user = await request('/auth/me');
        if (redirectForRole(user)) return;
        if (pageRole === 'home') return;
        if (pageRole === 'CUSTOMER') await initializeCustomer(user);
        if (pageRole === 'SELLER') await initializeSeller(user);
        if (pageRole === 'ADMIN') await initializeAdmin(user);
    } catch (error) {
        setUnauthenticated();
        if (pageRole !== 'home' && error.status !== 401) {
            message('authMessage', error.message, true);
        }
    }
}

initialize();
