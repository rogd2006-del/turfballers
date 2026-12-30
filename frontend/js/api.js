/** Shared API client and UI helpers. All business data lives on the server. */

class ApiError extends Error {
  constructor(message, status) { super(message); this.status = status; }
}

// The previous version kept the token in localStorage; remove it if it is still there
['tb_token', 'tb_user'].forEach(k => localStorage.removeItem(k));

// Only the sign-in token is kept in the browser, and only for this tab session
const Auth = {
  token: () => sessionStorage.getItem('tb_token'),
  user: () => JSON.parse(sessionStorage.getItem('tb_user') || 'null'),
  save(session) {
    sessionStorage.setItem('tb_token', session.token);
    sessionStorage.setItem('tb_user', JSON.stringify(session.admin));
  },
  clear() {
    sessionStorage.removeItem('tb_token');
    sessionStorage.removeItem('tb_user');
  }
};

async function send(method, path, body) {
  const headers = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (Auth.token() && !path.startsWith('/public/')) headers.Authorization = 'Bearer ' + Auth.token();
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 45000); // free hosts can take a while to wake
  let response;
  try {
    response = await fetch(window.TB_CONFIG.apiBase + path, {
      method, headers, signal: controller.signal,
      body: body === undefined ? undefined : JSON.stringify(body)
    });
  } catch (e) {
    throw new ApiError('Cannot reach the server. Check your connection and try again.', 0);
  } finally {
    clearTimeout(timer);
  }
  if (response.status === 401 && Auth.token() && !path.startsWith('/auth/login')) {
    Auth.clear();
    window.location.href = 'login.html?expired=1';
  }
  if (!response.ok) {
    let message = 'Request failed (' + response.status + ')';
    try { message = (await response.json()).message || message; } catch (e) { /* not JSON */ }
    throw new ApiError(message, response.status);
  }
  return response;
}

async function call(method, path, body) {
  const response = await send(method, path, body);
  return response.status === 204 ? null : response.json();
}

const query = params => {
  const q = new URLSearchParams(Object.entries(params || {}).filter(([, v]) => v !== '' && v != null)).toString();
  return q ? '?' + q : '';
};

const API = {
  get: (path, params) => call('GET', path + query(params)),
  post: (path, body) => call('POST', path, body ?? {}),
  put: (path, body) => call('PUT', path, body),
  del: (path, body) => call('DELETE', path, body),
  async download(path) {
    const response = await send('GET', path);
    const name = (response.headers.get('Content-Disposition') || '').match(/filename="([^"]+)"/);
    const link = document.createElement('a');
    link.href = URL.createObjectURL(await response.blob());
    link.download = name ? name[1] : 'report';
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 1000);
  }
};

// ---- Formatting. Everything from the server goes through esc() before reaching innerHTML ----
const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const money = v => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 2, minimumFractionDigits: 0 }).format(v || 0);
const isoDate = d => d.toLocaleDateString('en-CA');
const today = () => isoDate(new Date());
const fmtDate = s => s ? new Date(s + 'T00:00:00').toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' }) : '—';
const fmtTime = s => {
  if (!s) return '—';
  const [h, m] = s.split(':').map(Number);
  return new Date(2000, 0, 1, h, m).toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', hour12: true });
};
const label = s => String(s || '').replace(/_/g, ' ');

function badge(value) {
  const colors = {
    ACTIVE: 'success', CONFIRMED: 'success', PAID: 'success', PRESENT: 'success', PAYMENT: 'success',
    COMPLETED: 'info', PARTIALLY_PAID: 'warning', PENDING: 'warning', REFUND: 'warning',
    CANCELLED: 'danger', REJECTED: 'danger', ABSENT: 'danger', UNPAID: 'danger',
    VIP: 'purple', STANDARD: 'info', REFUNDED: 'purple'
  };
  return `<span class="badge badge-${colors[value] || 'neutral'}">${esc(label(value))}</span>`;
}

// ---- Toasts, modals, tables ----
function toast(message, type = 'success') {
  let box = document.querySelector('.toast-container');
  if (!box) {
    box = document.createElement('div');
    box.className = 'toast-container';
    box.setAttribute('aria-live', 'polite');
    document.body.appendChild(box);
  }
  const el = document.createElement('div');
  el.className = 'toast ' + type;
  el.textContent = message;
  box.appendChild(el);
  setTimeout(() => el.remove(), 3400);
}

/** A modal built on demand. Returns the overlay; close with overlay.remove(). */
function modal(title, bodyHtml, footerHtml = '') {
  document.querySelector('.modal-overlay')?.remove();
  const overlay = document.createElement('div');
  overlay.className = 'modal-overlay open';
  overlay.innerHTML = `<div class="modal" role="dialog" aria-modal="true">
    <div class="modal-header"><h3>${esc(title)}</h3><button type="button" class="modal-close" data-close aria-label="Close">✕</button></div>
    <div class="modal-body">${bodyHtml}</div>
    ${footerHtml ? `<div class="modal-footer">${footerHtml}</div>` : ''}</div>`;
  overlay.addEventListener('click', e => { if (e.target.closest('[data-close]')) overlay.remove(); });
  document.body.appendChild(overlay);
  return overlay;
}

/** A form in a modal. onSubmit gets the field values; the modal stays open if it throws. */
function formModal(title, fieldsHtml, saveLabel, onSubmit) {
  const overlay = modal(title, `<form id="modalForm">${fieldsHtml}</form>`,
    `<button type="button" class="btn btn-secondary" data-close>Cancel</button>
     <button type="submit" form="modalForm" class="btn btn-primary">${esc(saveLabel)}</button>`);
  const form = overlay.querySelector('form');
  form.addEventListener('submit', async e => {
    e.preventDefault();
    const data = Object.fromEntries([...new FormData(form)].map(([k, v]) => [k, v.trim() === '' ? null : v.trim()]));
    await busy(overlay.querySelector('[type=submit]'), async () => {
      await onSubmit(data);
      overlay.remove();
    });
  });
  return overlay;
}

/** Disables the button while the action runs and reports any error. */
async function busy(button, action) {
  if (button) button.disabled = true;
  try {
    await action();
  } catch (e) {
    toast(e.message, 'error');
  } finally {
    if (button) button.disabled = false;
  }
}

function field(name, text, attrs = 'type="text"', value = '') {
  return `<div class="form-group"><label class="form-label" for="f_${name}">${esc(text)}</label>
    <input class="form-control" id="f_${name}" name="${name}" ${attrs} value="${esc(value)}"></div>`;
}

function select(name, text, options, selected = '') {
  return `<div class="form-group"><label class="form-label" for="f_${name}">${esc(text)}</label>
    <select class="form-control" id="f_${name}" name="${name}">${options.map(o => {
      const [v, t] = Array.isArray(o) ? o : [o, label(o)];
      return `<option value="${esc(v)}" ${String(v) === String(selected) ? 'selected' : ''}>${esc(t)}</option>`;
    }).join('')}</select></div>`;
}

const row = (cols, text) => `<tr><td colspan="${cols}" class="table-message">${esc(text)}</td></tr>`;

/** Shows loading, empty and error states around a table body. */
async function fillTable(tbody, cols, load, render, emptyText) {
  tbody.innerHTML = row(cols, 'Loading…');
  try {
    const items = await load();
    tbody.innerHTML = items.length ? items.map(render).join('') : row(cols, emptyText);
  } catch (e) {
    tbody.innerHTML = row(cols, e.message);
  }
}

function pager(container, result, go) {
  container.innerHTML = '';
  if (result.totalPages <= 1) return;
  const button = (text, page, disabled) => {
    const b = document.createElement('button');
    b.className = 'page-btn';
    b.textContent = text;
    b.disabled = disabled;
    b.onclick = () => go(page);
    container.appendChild(b);
  };
  button('‹', result.page - 1, result.page === 0);
  const info = document.createElement('span');
  info.className = 'text-muted text-sm';
  info.textContent = `Page ${result.page + 1} of ${result.totalPages}`;
  container.appendChild(info);
  button('›', result.page + 1, result.page >= result.totalPages - 1);
}

const debounce = (fn, ms = 350) => { let t; return () => { clearTimeout(t); t = setTimeout(fn, ms); }; };

/** Delegated clicks: <button data-action="x" data-id="1"> */
function actions(root, handlers) {
  root.addEventListener('click', e => {
    const el = e.target.closest('[data-action]');
    if (el && handlers[el.dataset.action]) handlers[el.dataset.action](el.dataset.id, el);
  });
}

// ---- Admin layout: sidebar and top bar around <main id="page"> ----
function adminLayout(title, subtitle, topButtons = '') {
  if (!Auth.token()) { window.location.replace('login.html'); throw new Error('Not signed in'); }
  const page = window.location.pathname.split('/').pop().replace(/\.html$/, '') || 'index';
  const nav = [['index', '📊', 'Dashboard'], ['members', '👥', 'Members'], ['bookings', '📅', 'Bookings'],
    ['payments', '💳', 'Payments'], ['attendance', '✅', 'Attendance'], ['expenses', '🧾', 'Expenses'],
    ['reports', '📈', 'Reports'], ['settings', '⚙️', 'Settings']];
  const user = Auth.user() || {};
  const main = document.getElementById('page');
  const layout = document.createElement('div');
  layout.className = 'app-layout';
  layout.innerHTML = `
    <aside class="sidebar">
      <div class="sidebar-logo"><div class="logo-icon">⚽</div><div><h1>TURF-BALLERS</h1><p>Facility Management</p></div></div>
      <nav class="sidebar-nav"><div class="nav-section-title">Main</div>
        ${nav.map(([p, icon, text]) => `<a class="nav-item ${p === page ? 'active' : ''}" href="${p}.html"><span class="nav-icon">${icon}</span> ${text}</a>`).join('')}
        <a class="nav-item" href="book.html" target="_blank"><span class="nav-icon">🌐</span> Public booking page</a>
      </nav>
      <div class="sidebar-footer">
        <div class="sidebar-user"><div class="avatar">${esc((user.fullName || 'A')[0].toUpperCase())}</div>
          <div class="user-info"><div class="name">${esc(user.fullName || 'Admin')}</div><div class="role">Administrator</div></div></div>
        <button class="btn btn-secondary btn-sm w-full mt-16" id="logoutBtn" style="justify-content:center">🚪 Logout</button>
      </div>
    </aside>
    <div class="main-content">
      <header class="topbar">
        <div class="topbar-left"><h2>${esc(title)}</h2><p id="subtitle">${esc(subtitle)}</p></div>
        <div class="topbar-right">${topButtons}<button class="btn btn-icon btn-secondary menu-toggle" aria-label="Menu">☰</button></div>
      </header>
    </div>`;
  main.classList.add('page-body');
  layout.querySelector('.main-content').appendChild(main);
  document.body.prepend(layout);
  layout.querySelector('.menu-toggle').onclick = () => layout.querySelector('.sidebar').classList.toggle('open');
  layout.querySelector('#logoutBtn').onclick = async () => {
    try { await API.post('/auth/logout'); } catch (e) { /* the token is dropped either way */ }
    Auth.clear();
    window.location.href = 'login.html';
  };
}

// ---- Shared pieces used by the bookings and payments pages ----
function paymentForm(booking, type, done) {
  const refund = type === 'REFUND';
  formModal(`${refund ? 'Refund' : 'Payment'} · ${booking.reference}`,
    `<p class="mb-16 text-muted">${esc(booking.memberName)} · amount ${money(booking.amount)} · paid ${money(booking.paid)}</p>
     <div class="grid-2">${field('amount', 'Amount (₹)', `type="number" step="0.01" min="0.01" max="${refund ? booking.paid : booking.amount - booking.paid}" required`, refund ? booking.paid : booking.balance || booking.amount - booking.paid)}
     ${select('method', 'Method', ['CASH', 'UPI', 'CARD', 'BANK_TRANSFER', 'OTHER'])}</div>
     <div class="grid-2">${field('paidOn', 'Date', `type="date" max="${today()}" required`, today())}
     ${field('referenceNumber', 'Reference number', 'type="text" maxlength="100"')}</div>
     ${field('notes', refund ? 'Reason for refund' : 'Notes', `type="text" maxlength="500" ${refund ? 'required' : ''}`)}`,
    refund ? 'Record refund' : 'Record payment',
    async data => {
      await API.post('/payments', { ...data, bookingId: booking.id, type });
      toast(refund ? 'Refund recorded' : 'Payment recorded');
      done();
    });
}

async function showReceipt(paymentId) {
  const r = await API.get(`/payments/${paymentId}/receipt`);
  const p = r.payment, b = r.booking;
  const line = (k, v) => `<tr><td>${k}</td><td>${v}</td></tr>`;
  const overlay = modal(p.type === 'REFUND' ? 'Refund receipt' : 'Payment receipt',
    `<div class="receipt"><h2>${esc(r.turfName)}</h2><p>${p.type === 'REFUND' ? 'Refund' : 'Receipt'} #${p.id}</p>
     <table>${line('Booking', esc(b.reference))}${line('Customer', esc(b.memberName))}
     ${line('Slot', `${fmtDate(b.date)}, ${fmtTime(b.startTime)} – ${fmtTime(b.endTime)}`)}
     ${line(p.type === 'REFUND' ? 'Refunded' : 'Received', money(p.amount))}
     ${line('Method', esc(label(p.method)))}${line('Date', fmtDate(p.paidOn))}
     ${p.referenceNumber ? line('Reference', esc(p.referenceNumber)) : ''}
     ${line('Booking amount', money(b.amount))}${line('Total paid to date', money(b.paid))}${line('Balance', money(b.balance))}</table></div>`,
    `<button type="button" class="btn btn-secondary" data-close>Close</button><button type="button" class="btn btn-primary" id="printBtn">🖨️ Print</button>`);
  overlay.querySelector('#printBtn').onclick = () => window.print();
}
