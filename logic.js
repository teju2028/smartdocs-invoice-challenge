/* SmartDocs take-home: pure invoice-checking logic.
   Works in the browser (window.InvoiceLogic) and Node (module.exports). */
(function (root, factory) {
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  root.InvoiceLogic = api;
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';
  const digits = v => String(v ?? '').replace(/\D/g, '');
  const norm = v => String(v ?? '').trim().toLowerCase().replace(/[^a-z0-9@.]+/g, ' ').replace(/\s+/g, ' ').trim();
  const domain = v => { const m = String(v ?? '').trim().toLowerCase().match(/@([a-z0-9.-]+)/); return m ? m[1] : ''; };
  const money = n => '£' + Number(n || 0).toLocaleString('en-GB', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

  function digitDifferences(a, b) {
    a = digits(a); b = digits(b);
    if (a.length !== b.length) return Math.max(a.length, b.length);
    let d = 0; for (let i = 0; i < a.length; i++) if (a[i] !== b[i]) d++;
    return d;
  }
  function levenshtein(a, b) {
    a = norm(a); b = norm(b);
    const dp = Array.from({ length: a.length + 1 }, (_, i) => [i, ...Array(b.length).fill(0)]);
    for (let j = 0; j <= b.length; j++) dp[0][j] = j;
    for (let i = 1; i <= a.length; i++) for (let j = 1; j <= b.length; j++)
      dp[i][j] = Math.min(dp[i-1][j]+1, dp[i][j-1]+1, dp[i-1][j-1] + (a[i-1] === b[j-1] ? 0 : 1));
    return dp[a.length][b.length];
  }
  const similarName = (a, b) => {
    const x = norm(a).replace(/\b(ltd|limited|plc|llp|inc|company|co)\b/g, '').trim();
    const y = norm(b).replace(/\b(ltd|limited|plc|llp|inc|company|co)\b/g, '').trim();
    return x === y || levenshtein(x, y) <= Math.max(1, Math.floor(Math.max(x.length, y.length) * 0.15));
  };

  /**
   * supplier: {name,email,sortCode,accountNumber,typicalMin,typicalMax,currency,poRequiredAbove}
   * invoice:  {number,supplierName,email,sortCode,accountNumber,amount,currency,date,dueDate,poNumber,notes}
   * history:  [{number,supplierName,amount,date}] previously seen invoices
   * today:    optional Date/ISO string (injectable for tests)
   */
  function evaluate(invoice, supplier, history = [], today = new Date()) {
    const flags = [];
    const add = (level, code, message) => flags.push({ level, code, message });
    const amount = Number(invoice.amount);
    const now = new Date(today); now.setHours(0,0,0,0);
    const invDate = invoice.date ? new Date(invoice.date + 'T00:00:00') : null;

    // --- Bank details: the classic invoice-fraud signal ---
    const acctDiff = digitDifferences(invoice.accountNumber, supplier.accountNumber);
    if (digits(invoice.accountNumber) !== digits(supplier.accountNumber)) {
      add('critical', 'bank-account-changed',
        acctDiff === 1
          ? `Bank account differs from the supplier record by ONE digit (${supplier.accountNumber} → ${invoice.accountNumber}). A single changed digit is a classic fraud / misdirection pattern — verify by phone using a known number, never the number on this invoice.`
          : `Bank account on the invoice (${invoice.accountNumber}) does not match the supplier record (${supplier.accountNumber}).`);
    }
    if (digits(invoice.sortCode) !== digits(supplier.sortCode)) {
      add('critical', 'sort-code-changed',
        `Sort code differs from the supplier record (${supplier.sortCode} → ${invoice.sortCode}).`);
    }

    // --- Sender identity ---
    if (domain(invoice.email) && domain(supplier.email) && domain(invoice.email) !== domain(supplier.email)) {
      const lookalike = levenshtein(domain(invoice.email), domain(supplier.email)) <= 2;
      add('critical', 'email-domain-mismatch',
        `Invoice came from ${invoice.email}, but the supplier record is ${supplier.email}` +
        (lookalike ? ' — the domains are near-identical, which suggests a lookalike/spoofed sender.' : '.'));
    }
    if (invoice.supplierName && supplier.name && !similarName(invoice.supplierName, supplier.name)) {
      add('warning', 'name-mismatch',
        `Supplier name on invoice (“${invoice.supplierName}”) does not closely match the record (“${supplier.name}”).`);
    }

    // --- Duplicates ---
    const dupNumber = history.find(h => norm(h.number) === norm(invoice.number) && similarName(h.supplierName, invoice.supplierName || supplier.name));
    if (dupNumber) add('critical', 'duplicate-invoice-number',
      `Invoice number ${invoice.number} has been seen before for this supplier (${money(dupNumber.amount)}, ${dupNumber.date || 'date unknown'}). Possible duplicate payment.`);
    const dupAmount = history.find(h => norm(h.number) !== norm(invoice.number) &&
      Math.abs(Number(h.amount) - amount) < 0.005 && similarName(h.supplierName, invoice.supplierName || supplier.name));
    if (dupAmount) add('warning', 'duplicate-amount',
      `Same amount (${money(amount)}) as earlier invoice ${dupAmount.number} from this supplier under a different invoice number.`);

    // --- Amount sanity ---
    if (!Number.isFinite(amount) || amount <= 0) add('critical', 'invalid-amount', 'Amount is missing or not positive.');
    const min = Number(supplier.typicalMin), max = Number(supplier.typicalMax);
    if (Number.isFinite(amount) && max > 0 && amount > max * 3)
      add('critical', 'amount-far-above-typical', `${money(amount)} is more than 3× this supplier's typical maximum (${money(max)}).`);
    else if (Number.isFinite(amount) && max > 0 && amount > max)
      add('warning', 'amount-above-typical', `${money(amount)} is above this supplier's typical range (${money(min)}–${money(max)}).`);
    if (amount >= 10000 && amount % 1000 === 0)
      add('warning', 'round-amount', `${money(amount)} is an unusually round amount for a supplier invoice.`);
    if (amount >= 45000 && amount < 50000)
      add('warning', 'just-under-threshold', `${money(amount)} sits just under a £50,000 approval threshold — a pattern used to avoid extra sign-off.`);
    const poAbove = Number(supplier.poRequiredAbove || 10000);
    if (amount > poAbove && !String(invoice.poNumber || '').trim())
      add('warning', 'missing-po', `No PO number, although amounts over ${money(poAbove)} normally need one.`);
    if (invoice.currency && supplier.currency && invoice.currency !== supplier.currency)
      add('warning', 'currency-mismatch', `Invoice currency (${invoice.currency}) differs from supplier record (${supplier.currency}).`);

    // --- Dates ---
    if (invDate && !isNaN(invDate)) {
      if (invDate > now) add('warning', 'future-date', `Invoice date ${invoice.date} is in the future.`);
      const ageDays = Math.floor((now - invDate) / 86400000);
      if (ageDays > 90) add('warning', 'old-invoice', `Invoice is ${ageDays} days old — check it has not already been paid or superseded.`);
      if ([0, 6].includes(invDate.getDay())) add('info', 'weekend-date', 'Invoice is dated on a weekend (weak signal on its own).');
    } else add('warning', 'missing-date', 'Invoice date is missing or invalid.');
    if (invoice.dueDate && invDate && new Date(invoice.dueDate + 'T00:00:00') < invDate)
      add('warning', 'due-before-issue', 'Due date is before the invoice date.');

    // --- Pressure language ---
    if (/\b(urgent|immediately|today only|final notice|overdue|pay now|bank details (have )?changed|new bank|updated bank)\b/i.test(invoice.notes || ''))
      add('warning', 'pressure-language', 'Notes use urgency / “bank details changed” language — slow down and verify out of band.');

    const critical = flags.filter(f => f.level === 'critical');
    const warnings = flags.filter(f => f.level === 'warning');
    let verdict, headline;
    if (critical.length) { verdict = 'HOLD'; headline = 'Do not pay yet — critical mismatch found.'; }
    else if (warnings.length >= 2) { verdict = 'SECOND LOOK'; headline = 'Several smaller flags add up — get a second pair of eyes.'; }
    else if (warnings.length === 1) { verdict = 'SECOND LOOK'; headline = 'One flag to check before paying.'; }
    else { verdict = 'PAY'; headline = 'Matches the supplier record; no flags raised.'; }

    return { verdict, headline, flags,
      counts: { critical: critical.length, warning: warnings.length, info: flags.length - critical.length - warnings.length },
      checkedAt: new Date().toISOString() };
  }

  const EXAMPLES = [
    { id: 'clean', label: '✅ Clean invoice — should PAY',
      supplier: { name: 'Northgate Facilities Ltd', email: 'accounts@northgatefacilities.co.uk', sortCode: '20-45-77', accountNumber: '48291356', typicalMin: 2000, typicalMax: 9000, currency: 'GBP', poRequiredAbove: 10000 },
      invoice: { number: 'INV-2041', supplierName: 'Northgate Facilities Ltd', email: 'accounts@northgatefacilities.co.uk', sortCode: '20-45-77', accountNumber: '48291356', amount: 6340.18, currency: 'GBP', date: '2026-12-18', dueDate: '2027-01-17', poNumber: '', notes: 'December cleaning contract.' },
      history: [{ number: 'INV-1987', supplierName: 'Northgate Facilities Ltd', amount: 6102.44, date: '2026-11-18' }] },
    { id: 'changed-digit-48k', label: '🚨 Changed bank digit, £48,000 — should HOLD',
      supplier: { name: 'Harbour IT Services Ltd', email: 'billing@harbourit.co.uk', sortCode: '30-96-54', accountNumber: '73120485', typicalMin: 8000, typicalMax: 30000, currency: 'GBP', poRequiredAbove: 10000 },
      invoice: { number: 'HIT-881', supplierName: 'Harbour IT Services Ltd', email: 'billing@harbour-it.co.uk', sortCode: '30-96-54', accountNumber: '73120486', amount: 48000, currency: 'GBP', date: '2026-12-30', dueDate: '2027-01-06', poNumber: '', notes: 'URGENT: our bank details have changed, please pay today.' },
      history: [{ number: 'HIT-842', supplierName: 'Harbour IT Services Ltd', amount: 21450.00, date: '2026-11-30' }] },
    { id: 'duplicate', label: '🚨 Duplicate invoice number — should HOLD',
      supplier: { name: 'Northgate Facilities Ltd', email: 'accounts@northgatefacilities.co.uk', sortCode: '20-45-77', accountNumber: '48291356', typicalMin: 2000, typicalMax: 9000, currency: 'GBP', poRequiredAbove: 10000 },
      invoice: { number: 'INV-1987', supplierName: 'Northgate Facilities Ltd', email: 'accounts@northgatefacilities.co.uk', sortCode: '20-45-77', accountNumber: '48291356', amount: 6102.44, currency: 'GBP', date: '2026-12-28', dueDate: '2027-01-27', poNumber: '', notes: 'Resent copy.' },
      history: [{ number: 'INV-1987', supplierName: 'Northgate Facilities Ltd', amount: 6102.44, date: '2026-11-18' }] },
    { id: 'odd-amount-date', label: '⚠️ Odd round amount + future date — SECOND LOOK',
      supplier: { name: 'Meadow Print Co', email: 'hello@meadowprint.co.uk', sortCode: '40-12-09', accountNumber: '90551127', typicalMin: 500, typicalMax: 6000, currency: 'GBP', poRequiredAbove: 10000 },
      invoice: { number: 'MP-317', supplierName: 'Meadow Print Co', email: 'hello@meadowprint.co.uk', sortCode: '40-12-09', accountNumber: '90551127', amount: 12000, currency: 'GBP', date: '2027-02-14', dueDate: '2027-02-01', poNumber: '', notes: 'Brochure run.' },
      history: [] },
  ];

  return { evaluate, digitDifferences, levenshtein, similarName, EXAMPLES, money };
});
