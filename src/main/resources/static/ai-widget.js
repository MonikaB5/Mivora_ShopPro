/* =====================================================================
   Mivora Smart Shopping Assistant (Grounded Live-DB Retrieval + NLP)
   Pure local Java ML/TF-IDF backend — zero external cloud API claims.
   ===================================================================== */
(function initMivoraAssistant() {
  function mount() {
    if (document.getElementById('mvAiFab')) return;
    const fab = document.createElement('button');
    fab.id = 'mvAiFab';
    fab.type = 'button';
    fab.className = 'ai-fab';
    fab.setAttribute('aria-label', 'Open Mivora Smart Assistant');
    fab.innerHTML = '✦ <span>Mivora Assist</span>';

    const panel = document.createElement('aside');
    panel.id = 'mvAiPanel';
    panel.className = 'ai-panel';
    panel.innerHTML = `
      <div class="ai-head">
        <div>
          <strong>✦ Mivora Smart Assistant</strong>
          <small>Live DB · TF-IDF &amp; NLP Search</small>
        </div>
        <button type="button" class="text-btn" style="color:#fff;font-size:18px" id="mvAiClose">✕</button>
      </div>
      <div class="ai-chips">
        <button type="button" data-p="Saree under 6000">Saree &lt; ₹6000</button>
        <button type="button" data-p="Show trending products">Trending</button>
        <button type="button" data-p="Where is my order?">Track order</button>
        <button type="button" data-p="UPI QR payment info">UPI QR info</button>
      </div>
      <div id="mvAiMessages" class="ai-messages">
        <div class="ai-msg bot">Hello! Ask me to search naturally (e.g. <em>"leather shoes size 9 under 3000"</em>), recommend products, track your order, or explain UPI QR payment security.</div>
      </div>
      <form id="mvAiForm" class="ai-input-row">
        <input id="mvAiInput" type="text" placeholder="Ask Mivora Assist…" autocomplete="off" required>
        <button type="submit" class="gold-btn btn-sm">Send</button>
      </form>`;

    document.body.appendChild(fab);
    document.body.appendChild(panel);

    fab.addEventListener('click', () => panel.classList.toggle('open'));
    document.getElementById('mvAiClose').addEventListener('click', () => panel.classList.remove('open'));
    panel.querySelectorAll('[data-p]').forEach(btn => {
      btn.addEventListener('click', () => sendQuery(btn.dataset.p));
    });
    document.getElementById('mvAiForm').addEventListener('submit', e => {
      e.preventDefault();
      const input = document.getElementById('mvAiInput');
      const text = input.value.trim();
      if (!text) return;
      input.value = '';
      sendQuery(text);
    });
  }

  function formatReply(txt) {
    return MV.esc(txt).replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>');
  }

  async function sendQuery(text) {
    const box = document.getElementById('mvAiMessages');
    box.insertAdjacentHTML('beforeend', `<div class="ai-msg user">${MV.esc(text)}</div>`);
    const typing = document.createElement('div');
    typing.className = 'ai-msg bot';
    typing.textContent = 'Thinking…';
    box.appendChild(typing);
    box.scrollTop = box.scrollHeight;

    try {
      const res = await MV.req('/ai/assistant', { method: 'POST', body: JSON.stringify({ message: text }) });
      let html = `<div>${formatReply(res.reply || '')}</div>`;
      if (res.parsedIntent && (res.parsedIntent.category || res.parsedIntent.maxPrice || res.parsedIntent.color || res.parsedIntent.size)) {
        const pills = [];
        if (res.parsedIntent.category) pills.push(`Category: ${res.parsedIntent.category}`);
        if (res.parsedIntent.color) pills.push(`Color: ${res.parsedIntent.color}`);
        if (res.parsedIntent.size) pills.push(`Size: ${res.parsedIntent.size}`);
        if (res.parsedIntent.maxPrice) pills.push(`Max ₹${res.parsedIntent.maxPrice}`);
        html += `<div style="margin-top:6px;display:flex;gap:4px;flex-wrap:wrap">${pills.map(p => `<span class="status status-confirmed">${MV.esc(p)}</span>`).join('')}</div>`;
      }
      if (res.products && res.products.length) {
        html += `<div class="ai-cards">${res.products.map(p => `
          <a class="ai-mini-card" href="/product.html?id=${p.id}">
            <img src="${MV.esc(p.imageUrl || '/product-placeholder.svg')}" onerror="this.src='/product-placeholder.svg'" alt="">
            <div>
              <strong>${MV.esc(p.name)}</strong>
              <div style="color:var(--emerald);font-weight:700">${MV.money(p.price)}</div>
            </div>
          </a>`).join('')}</div>`;
      }
      if (res.actions && res.actions.length) {
        html += `<div style="margin-top:8px;display:flex;gap:6px;flex-wrap:wrap">${res.actions.map(a => `<a class="secondary-btn btn-sm" href="${MV.esc(a.url)}">${MV.esc(a.label)}</a>`).join('')}</div>`;
      }
      typing.innerHTML = html;
    } catch (err) {
      typing.textContent = err.message || 'Assistant temporarily unavailable.';
    }
    box.scrollTop = box.scrollHeight;
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', mount);
  else mount();
})();
