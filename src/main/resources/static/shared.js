/* =====================================================================
   Shared MivoraShop Frontend Utilities
   Dark/Light Mode · 3D Card Tilt · Cart Drawer · Quick-View · Reveal
   ===================================================================== */
(function applySavedThemeEarly() {
  try {
    const saved = localStorage.getItem('mv_theme') || 'light';
    document.documentElement.setAttribute('data-theme', saved);
  } catch {}
})();

const MV = {
  API: '/api',
  async req(path, opts = {}) {
    const headers = new Headers(opts.headers || {});
    headers.set('Accept', 'application/json');
    if (!(opts.body instanceof FormData) && !headers.has('Content-Type')) {
      headers.set('Content-Type', 'application/json');
    }
    const res = await fetch(this.API + path, { ...opts, headers, credentials: 'same-origin' });
    const text = await res.text();
    let data = {};
    try { data = text ? JSON.parse(text) : {}; } catch { data = { message: text }; }
    if (!res.ok) {
      const err = new Error(data.detail || data.message || `Request failed (${res.status})`);
      err.status = res.status;
      throw err;
    }
    return data;
  },
  esc(v) {
    return String(v ?? '').replace(/[&<>"']/g, c => ({
      '&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'
    })[c]);
  },
  money(v) {
    return '₹' + Number(v || 0).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  },
  badge(status) {
    const s = String(status || 'UNKNOWN');
    const cls = s.toLowerCase().replace(/[^a-z0-9_]/g, '_');
    return `<span class="status status-${cls}">${this.esc(s.replaceAll('_', ' '))}</span>`;
  },
  toast(msg) {
    let el = document.getElementById('toast');
    if (!el) {
      el = document.createElement('div');
      el.id = 'toast';
      document.body.appendChild(el);
    }
    el.textContent = msg;
    el.style.display = 'block';
    clearTimeout(el._t);
    el._t = setTimeout(() => el.style.display = 'none', 3200);
  },
  setMsg(id, text, isError = false) {
    const el = document.getElementById(id);
    if (!el) return;
    el.textContent = text;
    el.classList.toggle('error-message', isError);
  },
  /* ---- Light / Dark Theme Toggle (persisted) ---- */
  toggleTheme() {
    const cur = document.documentElement.getAttribute('data-theme') === 'dark' ? 'dark' : 'light';
    const next = cur === 'dark' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-theme', next);
    try { localStorage.setItem('mv_theme', next); } catch {}
    document.querySelectorAll('.theme-toggle').forEach(btn => {
      btn.textContent = next === 'dark' ? '☀ Light' : '☾ Dark';
    });
  },
  themeButtonHtml() {
    const isDark = document.documentElement.getAttribute('data-theme') === 'dark';
    return `<button type="button" class="theme-toggle" onclick="MV.toggleTheme()" aria-label="Toggle color theme">${isDark ? '☀ Light' : '☾ Dark'}</button>`;
  },
  /* ---- Tables & Charts ---- */
  table(headers, rows) {
    if (!rows || !rows.length) return '<div class="empty-state"><p>No records found yet.</p></div>';
    return `<div class="data-table-wrap"><table class="data-table"><thead><tr>${headers.map(h => `<th>${this.esc(h)}</th>`).join('')}</tr></thead><tbody>${rows.map(r => `<tr>${r.map(c => `<td>${c}</td>`).join('')}</tr>`).join('')}</tbody></table></div>`;
  },
  barChart(entries, valueFmt = v => this.money(v)) {
    if (!entries || !entries.length) return '<p class="muted">No data available for this range yet.</p>';
    const max = Math.max(...entries.map(e => Number(e[1] || 0)), 1);
    return `<div class="chart-box">${entries.map(([label, val]) => {
      const pct = Math.max(2, Math.round((Number(val || 0) / max) * 100));
      return `<div class="bar-row"><span>${this.esc(label)}</span><div class="bar-track"><div class="bar-fill" style="width:${pct}%"></div></div><strong style="text-align:right">${this.esc(valueFmt(val))}</strong></div>`;
    }).join('')}</div>`;
  },
  /* ---- Product Card with 3D tilt, Image Zoom, Quick-View, Heart Pop ---- */
  productCard(p, showWish = true) {
    const img = this.esc(p.imageUrl || '/product-placeholder.svg');
    const disc = Number(p.discountPercentage || 0);
    const hasOld = p.originalPrice && Number(p.originalPrice) > Number(p.price);
    const compareIds = this.getCompareIds();
    const inCmp = compareIds.includes(Number(p.id));
    return `
      <article class="product mv-tilt">
        <div class="product-img-wrap">
          <a href="/product.html?id=${p.id}" style="display:block;height:100%">
            <img src="${img}" alt="${this.esc(p.name)}" loading="lazy" onerror="this.onerror=null;this.src='/product-placeholder.svg'">
          </a>
          ${disc > 0 ? `<span class="discount-badge">${disc.toFixed(0)}% OFF</span>` : ''}
          <button type="button" class="quick-view-btn" onclick="MV.openQuickView(${p.id})">Quick View</button>
        </div>
        ${showWish ? `<button type="button" class="wish-float" title="Add to wishlist" onclick="MV.quickWish(${p.id}, this)">♡</button>` : ''}
        <div class="product-info">
          <p class="eyebrow">${this.esc(p.brand || p.shopName || 'MIVORASHOP')}</p>
          <h3><a href="/product.html?id=${p.id}">${this.esc(p.name)}</a></h3>
          <div>
            ${Number(p.ratingAvg || 0) > 0 ? `<span class="rating-pill">★ ${Number(p.ratingAvg).toFixed(1)} (${p.reviewCount || 0})</span>` : `<span class="muted">${this.esc(p.categoryName || 'Curated')}</span>`}
          </div>
          <div class="price-row">
            <span class="price">${this.money(p.price)}</span>
            ${hasOld ? `<span class="old-price">${this.money(p.originalPrice)}</span>` : ''}
          </div>
          <p class="muted" style="margin:0">${Number(p.stock || 0) > 0 ? `${p.stock} in stock` : '<strong style="color:#B42318">Out of stock</strong>'} · ${this.esc(p.shopName || p.sellerName || '')}</p>
          <div class="action-group">
            <button type="button" class="primary-btn" onclick="MV.quickCart(${p.id}, this)" ${Number(p.stock || 0) < 1 ? 'disabled' : ''}>Add to Cart</button>
            <a class="secondary-btn btn-sm" href="/checkout.html?buyNow=${p.id}&qty=1">Buy Now</a>
            <button type="button" class="text-btn btn-sm" onclick="MV.toggleCompare(${p.id}, this)">${inCmp ? '✓ Compare' : '⇄'}</button>
          </div>
        </div>
      </article>`;
  },
  async quickCart(productId, btn) {
    try {
      await this.req('/cart/items', { method: 'POST', body: JSON.stringify({ productId: Number(productId), quantity: 1 }) });
      if (btn) {
        const prev = btn.textContent;
        btn.textContent = '✓ Added!';
        setTimeout(() => btn.textContent = prev, 1100);
      }
      const badge = document.getElementById('cartCount');
      if (badge) { badge.classList.remove('cart-bump'); void badge.offsetWidth; badge.classList.add('cart-bump'); }
      this.toast('Added to cart');
      this.refreshHeaderCounts();
    } catch (e) {
      if (e.status === 401) window.location.assign('/customer.html');
      else this.toast(e.message);
    }
  },
  async quickWish(productId, btn) {
    try {
      await this.req(`/wishlist/${productId}`, { method: 'POST' });
      if (btn) {
        btn.classList.add('active'); btn.textContent = '♥';
        btn.classList.remove('pop'); void btn.offsetWidth; btn.classList.add('pop');
      }
      this.toast('Saved to wishlist');
    } catch (e) {
      if (e.status === 401) window.location.assign('/customer.html');
      else this.toast(e.message);
    }
  },
  /* ---- Slide-Over Cart Drawer ---- */
  ensureCartDrawer() {
    if (document.getElementById('mvCartDrawer')) return;
    const wrap = document.createElement('div');
    wrap.innerHTML = `
      <div id="mvCartBackdrop" class="cart-drawer-backdrop" onclick="MV.closeCartDrawer()"></div>
      <aside id="mvCartDrawer" class="cart-drawer" aria-label="Shopping cart drawer">
        <div class="cart-drawer-head">
          <h3>Your Shopping Cart</h3>
          <button type="button" class="text-btn" style="color:#fff;font-size:20px" onclick="MV.closeCartDrawer()">✕</button>
        </div>
        <div id="mvCartDrawerBody" class="cart-drawer-body"><p class="muted">Loading cart…</p></div>
        <div class="cart-drawer-foot">
          <div style="display:flex;justify-content:space-between;font-size:17px;margin-bottom:12px">
            <strong>Subtotal</strong><strong id="mvDrawerSubtotal" class="price">₹0.00</strong>
          </div>
          <a class="gold-btn full" href="/checkout.html">Proceed to Checkout →</a>
        </div>
      </aside>`;
    document.body.appendChild(wrap);
  },
  async openCartDrawer(e) {
    if (e) e.preventDefault();
    this.ensureCartDrawer();
    document.getElementById('mvCartBackdrop').classList.add('open');
    document.getElementById('mvCartDrawer').classList.add('open');
    await this.loadCartDrawerItems();
  },
  closeCartDrawer() {
    document.getElementById('mvCartBackdrop')?.classList.remove('open');
    document.getElementById('mvCartDrawer')?.classList.remove('open');
  },
  async loadCartDrawerItems() {
    const body = document.getElementById('mvCartDrawerBody');
    const subEl = document.getElementById('mvDrawerSubtotal');
    try {
      const items = await this.req('/cart');
      if (!items.length) {
        body.innerHTML = '<div class="empty-state"><h3>Cart is empty</h3><p>Explore curated products across 30 verified sellers.</p></div>';
        subEl.textContent = '₹0.00';
        return;
      }
      const total = items.reduce((s, i) => s + Number(i.lineTotal || 0), 0);
      subEl.textContent = this.money(total);
      body.innerHTML = items.map(i => `
        <div class="drawer-item">
          <img src="${this.esc(i.imageUrl || '/product-placeholder.svg')}" onerror="this.src='/product-placeholder.svg'" alt="">
          <div style="flex:1">
            <strong style="font-size:13.5px">${this.esc(i.name)}</strong>
            <div class="muted" style="font-size:12px">${this.money(i.price)} × ${i.quantity}</div>
            <div style="display:flex;gap:6px;margin-top:6px">
              <button class="secondary-btn btn-sm" onclick="MV.drawerQty(${i.cartItemId},${i.productId},${Math.max(1, i.quantity - 1)})">−</button>
              <button class="secondary-btn btn-sm" onclick="MV.drawerQty(${i.cartItemId},${i.productId},${i.quantity + 1})">+</button>
              <button class="text-btn btn-sm" style="color:var(--danger)" onclick="MV.drawerRemove(${i.cartItemId})">Remove</button>
            </div>
          </div>
          <strong>${this.money(i.lineTotal)}</strong>
        </div>`).join('');
    } catch (err) {
      if (err.status === 401) {
        body.innerHTML = '<div class="empty-state"><p>Sign in to view your saved cart.</p><a class="primary-btn btn-sm" href="/customer.html">Sign In</a></div>';
      } else {
        body.innerHTML = `<p class="muted">${this.esc(err.message)}</p>`;
      }
    }
  },
  async drawerQty(id, productId, qty) {
    try {
      await this.req(`/cart/items/${id}`, { method: 'PUT', body: JSON.stringify({ productId, quantity: qty }) });
      await this.loadCartDrawerItems(); this.refreshHeaderCounts();
    } catch (e) { this.toast(e.message); }
  },
  async drawerRemove(id) {
    await this.req(`/cart/items/${id}`, { method: 'DELETE' });
    await this.loadCartDrawerItems(); this.refreshHeaderCounts();
  },
  /* ---- Product Quick-View Modal ---- */
  ensureQuickViewDialog() {
    let dlg = document.getElementById('mvQuickViewDlg');
    if (dlg) return dlg;
    dlg = document.createElement('dialog');
    dlg.id = 'mvQuickViewDlg';
    dlg.innerHTML = `<button type="button" class="text-btn dialog-close" onclick="this.closest('dialog').close()">Close ✕</button><div id="mvQuickViewBody"></div>`;
    document.body.appendChild(dlg);
    return dlg;
  },
  async openQuickView(id) {
    const dlg = this.ensureQuickViewDialog();
    const body = document.getElementById('mvQuickViewBody');
    body.innerHTML = '<div class="skeleton" style="height:260px"></div>';
    dlg.showModal();
    try {
      const data = await this.req(`/catalog/products/${id}/full`);
      const p = data.product;
      body.innerHTML = `
        <div class="detail-grid" style="gap:22px;margin-top:8px">
          <img class="gallery-main" src="${this.esc(p.imageUrl || '/product-placeholder.svg')}" onerror="this.src='/product-placeholder.svg'" alt="${this.esc(p.name)}">
          <div>
            <p class="eyebrow">${this.esc(p.brand || data.category?.name || 'MIVORASHOP')}</p>
            <h2 style="margin:4px 0 8px;font-size:24px">${this.esc(p.name)}</h2>
            <span class="rating-pill">★ ${Number(p.ratingAvg || 0).toFixed(1)} (${p.reviewCount || 0} reviews)</span>
            <div class="price-row"><span class="price" style="font-size:24px">${this.money(p.price)}</span>${p.originalPrice ? `<span class="old-price">${this.money(p.originalPrice)}</span>` : ''}</div>
            <p class="muted">${this.esc(p.description || '')}</p>
            <p class="muted"><strong>Seller:</strong> ${this.esc(data.seller?.shopName || data.seller?.name || '')}</p>
            <div class="action-group" style="margin-top:16px">
              <button class="primary-btn" onclick="MV.quickCart(${p.id}, this)">Add to Cart</button>
              <a class="gold-btn btn-sm" href="/checkout.html?buyNow=${p.id}&qty=1">Buy Now</a>
              <a class="secondary-btn btn-sm" href="/product.html?id=${p.id}">Full Details →</a>
            </div>
          </div>
        </div>`;
    } catch (e) { body.innerHTML = `<p class="muted">${this.esc(e.message)}</p>`; }
  },
  /* ---- Subtle 3D Tilt & Scroll Reveal ---- */
  bindCardTilt() {
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    if (window.matchMedia('(hover: none)').matches) return;
    document.querySelectorAll('.mv-tilt:not([data-tilt-bound])').forEach(card => {
      card.dataset.tiltBound = '1';
      card.addEventListener('mousemove', e => {
        const rect = card.getBoundingClientRect();
        const x = (e.clientX - rect.left) / rect.width - 0.5;
        const y = (e.clientY - rect.top) / rect.height - 0.5;
        card.style.transform = `perspective(900px) rotateX(${(-y * 5).toFixed(2)}deg) rotateY(${(x * 5).toFixed(2)}deg) translateY(-4px)`;
      });
      card.addEventListener('mouseleave', () => { card.style.transform = ''; });
    });
  },
  initReveal() {
    if (!('IntersectionObserver' in window)) return;
    const obs = new IntersectionObserver(entries => {
      entries.forEach(en => { if (en.isIntersecting) { en.target.classList.add('visible'); obs.unobserve(en.target); } });
    }, { threshold: 0.08 });
    document.querySelectorAll('.mv-reveal').forEach(el => obs.observe(el));
  },
  getCompareIds() {
    try { return JSON.parse(localStorage.getItem('mv_compare') || '[]').map(Number); } catch { return []; }
  },
  toggleCompare(id, btn) {
    id = Number(id);
    let ids = this.getCompareIds();
    if (ids.includes(id)) {
      ids = ids.filter(x => x !== id);
      if (btn) btn.textContent = '⇄';
      this.toast('Removed from comparison');
    } else {
      if (ids.length >= 4) return this.toast('Compare up to 4 products at a time');
      ids.push(id);
      if (btn) btn.textContent = '✓ Compare';
      this.toast('Added to comparison');
    }
    localStorage.setItem('mv_compare', JSON.stringify(ids));
    const el = document.getElementById('compareCount');
    if (el) el.textContent = ids.length;
  },
  async refreshHeaderCounts() {
    this.populateHeaderCategories();
    this.bindCardTilt();
    this.initReveal();
    const cmpEl = document.getElementById('compareCount');
    if (cmpEl) cmpEl.textContent = this.getCompareIds().length;
    try {
      const n = await this.req('/notifications/unread-count');
      const nb = document.getElementById('notifCount');
      if (nb) nb.textContent = n.unread || 0;
    } catch {}
    try {
      const cart = await this.req('/cart');
      const cb = document.getElementById('cartCount');
      if (cb) cb.textContent = cart.reduce((s, i) => s + Number(i.quantity || 0), 0);
    } catch {}
  },
  async logout() {
    try { await this.req('/auth/logout', { method: 'POST' }); } catch {}
    window.location.assign('/');
  },
  customerHeader(active = '') {
    const cmp = this.getCompareIds().length;
    return `
    <header class="amz-header">
      <div class="amz-nav-main">
        <a class="amz-logo" href="/"><span class="brand-mark">M</span><span>Mivora<span>Shop</span></span></a>
        <a class="amz-deliver" href="/customer.html#profile"><small>Deliver to</small><strong>India · Express</strong></a>
        <form class="amz-search" onsubmit="return MV.submitHeaderSearch(event)">
          <select id="hdrCatSelect" aria-label="Category"><option value="">All</option></select>
          <input id="hdrSearchInput" type="search" placeholder="Search MivoraShop sarees, sneakers, watches, electronics…">
          <button type="submit" aria-label="Search">⌕</button>
        </form>
        <div class="amz-links">
          ${this.themeButtonHtml()}
          <a class="amz-link" href="/customer.html"><small>Hello, Shopper</small><strong>Account &amp; Lists</strong></a>
          <a class="amz-link" href="/orders.html"><small>Returns</small><strong>&amp; Orders</strong></a>
          <a class="amz-link" href="/wishlist.html"><small>Saved</small><strong>Wishlist</strong></a>
          <a class="amz-cart-link" href="/checkout.html" onclick="return MV.openCartDrawer(event)">Cart <span id="cartCount" class="amz-cart-count">0</span></a>
          <button id="logoutBtn" class="amz-link" type="button" onclick="MV.logout()"><small>Session</small><strong>Logout</strong></button>
        </div>
      </div>
      <nav class="amz-nav-sub" aria-label="Departments">
        <a href="/customer.html" class="${active==='shop'?'active':''}">All Products</a>
        <a href="/customer.html?discounted=true">Today's Deals</a>
        <a href="/customer.html?q=Saree">Sarees</a>
        <a href="/customer.html?q=Shoes">Shoes</a>
        <a href="/customer.html?q=Shirt">Clothing</a>
        <a href="/customer.html?q=Bag">Accessories</a>
        <a href="/customer.html?q=Headphones">Electronics</a>
        <a href="/compare.html" class="${active==='compare'?'active':''}">Compare (<span id="compareCount">${cmp}</span>)</a>
        <a href="/support.html" class="${active==='support'?'active':''}">Alerts (<span id="notifCount">0</span>)</a>
        <a href="/seller.html">Sell on MivoraShop</a>
        <a href="/admin.html">Admin Console</a>
        <a href="/about.html" class="${active==='about'?'active':''}">About</a>
      </nav>
    </header>`;
  },
  submitHeaderSearch(e) {
    e.preventDefault();
    const q = (document.getElementById('hdrSearchInput')?.value || '').trim();
    const cat = document.getElementById('hdrCatSelect')?.value || '';
    const params = new URLSearchParams();
    if (q) params.set('q', q);
    if (cat) params.set('categoryId', cat);
    location.assign('/customer.html' + (params.toString() ? '?' + params.toString() : '#products'));
    return false;
  },
  async populateHeaderCategories() {
    try {
      const sel = document.getElementById('hdrCatSelect');
      if (!sel || sel.options.length > 1) return;
      const cats = await this.req('/categories');
      cats.forEach(c => {
        const o = document.createElement('option');
        o.value = c.id; o.textContent = c.name;
        sel.appendChild(o);
      });
    } catch {}
  },
  footer() {
    return `
      <a class="amz-back-top" onclick="window.scrollTo({top:0,behavior:'smooth'})">Back to top</a>
      <footer class="amz-footer">
        <div class="amz-footer-grid">
          <div>
            <h4>Get to Know Us</h4>
            <a href="/about.html">About &amp; Developer Credits</a>
            <a href="/">Storefront Home</a>
            <a href="/customer.html">Shop the Marketplace</a>
            <a href="/compare.html">Product Comparison</a>
          </div>
          <div>
            <h4>Make Money with Us</h4>
            <a href="/seller.html">Sell on MivoraShop</a>
            <a href="/seller.html#analytics">Seller Analytics Studio</a>
            <a href="/seller.html#inventory">Inventory Management</a>
            <a href="/seller.html#reachMap">Business Reach Map</a>
          </div>
          <div>
            <h4>MivoraShop Payment Products</h4>
            <a href="/checkout.html">Dynamic UPI QR Payment</a>
            <a href="/checkout.html">Official Merchant QR</a>
            <a href="/checkout.html">Cash on Delivery (COD)</a>
            <a href="/orders.html">Invoices &amp; Refunds</a>
          </div>
          <div>
            <h4>Let Us Help You</h4>
            <a href="/customer.html#profile">Your Account</a>
            <a href="/orders.html">Track Your Orders</a>
            <a href="/wishlist.html">Wishlist &amp; Price Alerts</a>
            <a href="/support.html">Customer Support &amp; Tickets</a>
            <a href="/forgot-password.html">Reset Password</a>
          </div>
        </div>
        <div class="amz-footer-bottom">
          <div style="display:flex;align-items:center;gap:10px">
            <span class="brand-mark" style="width:30px;height:30px;font-size:16px">M</span>
            <strong style="color:var(--gold);font-family:'Outfit',sans-serif;font-size:18px">MivoraShop</strong>
          </div>
          <span><a href="/about.html" style="color:var(--gold);text-decoration:none;font-weight:600">Crafted by Monika B.</a> · Secure Multi-Vendor Marketplace</span>
          <span>© 2026 MivoraShop</span>
        </div>
      </footer>`;
  }
};
