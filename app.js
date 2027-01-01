'use strict';
const { evaluate, EXAMPLES } = window.InvoiceLogic;
const $ = id => document.getElementById(id);
const SUPPLIER_FIELDS = [
  ['name','Supplier name','text','wide'],['email','Known email','email','wide'],
  ['sortCode','Sort code','text'],['accountNumber','Account number','text'],
  ['typicalMin','Typical min (£)','number'],['typicalMax','Typical max (£)','number'],
  ['currency','Currency','text'],['poRequiredAbove','PO required above (£)','number']];
const INVOICE_FIELDS = [
  ['number','Invoice number','text'],['supplierName','Supplier name on invoice','text'],
  ['email','Sender email','email','wide'],
  ['sortCode','Sort code on invoice','text'],['accountNumber','Account number on invoice','text'],
  ['amount','Amount (£)','number'],['currency','Currency','text'],
  ['date','Invoice date','date'],['dueDate','Due date','date'],
  ['poNumber','PO number','text'],['notes','Notes / email wording','text','wide']];
let history = [];
let lastResult = null, lastInputs = null;
const AUDIT_KEY = 'smartdocs-invoice-audit-v1';
const API = 'http://localhost:8080/api'; // Spring Boot backend, see backend/
let backendUp = false;

function buildForm(form, fields, prefix) {
  form.innerHTML = fields.map(([k,label,type,cls]) =>
    `<label class="${cls||''}">${label}<input id="${prefix}-${k}" name="${k}" type="${type}" ${type==='number'?'step="any" min="0"':''}></label>`).join('');
}
function readForm(prefix, fields) {
  const o = {};
  for (const [k,,type] of fields) { const v = $(prefix+'-'+k).value.trim(); o[k] = type==='number' ? (v===''?'':Number(v)) : v; }
  return o;
}
function fillForm(prefix, fields, data) { for (const [k] of fields) $(prefix+'-'+k).value = data?.[k] ?? ''; }
function loadExample(ex) {
  fillForm('s', SUPPLIER_FIELDS, ex.supplier);
  fillForm('i', INVOICE_FIELDS, ex.invoice);
  history = ex.history || [];
  runCheck();
}
function markMismatches(supplier, invoice) {
  const pairs = [['sortCode'],['accountNumber'],['email']];
  for (const [k] of pairs) {
    const bad = String(supplier[k]||'').replace(/\D/g,'') !== String(invoice[k]||'').replace(/\D/g,'')
      && !(k==='email' && supplier[k].toLowerCase()===invoice[k].toLowerCase());
    $('i-'+k).classList.toggle('mismatch', k==='email' ? supplier[k].toLowerCase()!==invoice[k].toLowerCase() : bad);
  }
}
function runCheck() {
  const supplier = readForm('s', SUPPLIER_FIELDS);
  const invoice = readForm('i', INVOICE_FIELDS);
  lastResult = evaluate(invoice, supplier, history);
  lastInputs = { supplier, invoice };
  markMismatches(supplier, invoice);
  const v = $('verdict');
  v.textContent = lastResult.verdict === 'PAY' ? '✅ PAY' : lastResult.verdict === 'HOLD' ? '⛔ HOLD' : '👀 SECOND LOOK';
  v.className = 'verdict ' + lastResult.verdict.split(' ')[0];
  $('headline').textContent = lastResult.headline +
    ` (${lastResult.counts.critical} critical, ${lastResult.counts.warning} warning, ${lastResult.counts.info} info)`;
  $('flags').innerHTML = lastResult.flags.length
    ? lastResult.flags.map(f => `<li class="${f.level}"><strong>${f.level.toUpperCase()}:</strong> ${f.message}</li>`).join('')
    : '<li class="info">No flags. Bank details, sender, amount and dates all line up with the supplier record.</li>';
}
function getAudit() { try { return JSON.parse(localStorage.getItem(AUDIT_KEY)) || []; } catch { return []; } }
let serverAudit = null; // rows from GET /api/audit when backend is running
function renderAudit() {
  const rows = serverAudit ?? getAudit();
  $('auditList').innerHTML = rows.length ? (serverAudit ? rows : rows.slice().reverse()).map(r =>
    `<div class="audit-item"><b class="${r.verdict.split(' ')[0]}">${r.verdict}</b> · ${r.invoiceNumber || '(no number)'} · ${r.supplier} · £${Number(r.amount||0).toLocaleString('en-GB')} · ${new Date(r.checkedAt).toLocaleString('en-GB')}<br><span class="hint">${r.reasons.join(' | ') || 'No flags'}</span></div>`).join('')
    : '<p class="hint">No checks saved yet.</p>';
}
buildForm($('supplierForm'), SUPPLIER_FIELDS, 's');
buildForm($('invoiceForm'), INVOICE_FIELDS, 'i');
$('exampleSelect').innerHTML = EXAMPLES.map((e,i)=>`<option value="${i}">${e.label}</option>`).join('');
$('exampleSelect').addEventListener('change', e => loadExample(EXAMPLES[Number(e.target.value)]));
document.querySelector('main').addEventListener('input', runCheck);
$('checkBtn').addEventListener('click', runCheck);
$('saveBtn').addEventListener('click', async () => {
  runCheck();
  // Prefer the backend: it re-runs the same rules server-side and saves
  // the check in the DB audit trail. If it is not running, fall back to
  // localStorage so the page still works on its own.
  try {
    const res = await fetch(API + '/checks', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ supplier: lastInputs.supplier, invoice: lastInputs.invoice, history })
    });
    if (!res.ok) throw new Error('backend said ' + res.status);
    const saved = await res.json();
    backendUp = true;
    $('apiStatus').textContent = 'Saved via backend (check #' + saved.id + ', verdict ' + saved.verdict + '). Audit trail below is from the database.';
    await loadServerAudit();
    history = history.concat([{ number: lastInputs.invoice.number,
      supplierName: lastInputs.invoice.supplierName || lastInputs.supplier.name,
      amount: lastInputs.invoice.amount, date: lastInputs.invoice.date }]);
    return;
  } catch (e) {
    backendUp = false;
    $('apiStatus').textContent = 'Mock mode: backend not reachable, saved in this browser only (localStorage). Start it with: cd backend && mvn spring-boot:run';
  }
  const rows = getAudit();
  rows.push({ checkedAt: lastResult.checkedAt, verdict: lastResult.verdict,
    invoiceNumber: lastInputs.invoice.number, supplier: lastInputs.invoice.supplierName || lastInputs.supplier.name,
    amount: lastInputs.invoice.amount, reasons: lastResult.flags.map(f => f.code + ': ' + f.message) });
  localStorage.setItem(AUDIT_KEY, JSON.stringify(rows));
  // A saved invoice joins the history, so re-checking it flags as a duplicate.
  history = history.concat([{ number: lastInputs.invoice.number,
    supplierName: lastInputs.invoice.supplierName || lastInputs.supplier.name,
    amount: lastInputs.invoice.amount, date: lastInputs.invoice.date }]);
  renderAudit();
});
$('clearBtn').addEventListener('click', () => { localStorage.removeItem(AUDIT_KEY); renderAudit(); });
$('exportBtn').addEventListener('click', () => {
  const blob = new Blob([JSON.stringify(getAudit(), null, 2)], { type: 'application/json' });
  const a = document.createElement('a'); a.href = URL.createObjectURL(blob);
  a.download = 'invoice-audit-trail.json'; a.click(); URL.revokeObjectURL(a.href);
});
async function loadServerAudit() {
  try {
    const res = await fetch(API + '/audit');
    if (!res.ok) return;
    serverAudit = await res.json();
    backendUp = true;
    $('apiStatus').textContent = 'Backend connected - audit trail is loaded from the database.';
    renderAudit();
  } catch { /* backend off, localStorage audit still shows */ }
}
loadExample(EXAMPLES[1]); // start on the £48k changed-digit case: the interesting one
$('exampleSelect').value = '1';
renderAudit();
loadServerAudit();
