'use strict';
const assert = require('node:assert');
const { evaluate, digitDifferences, EXAMPLES } = require('../logic.js');
const TODAY = '2027-01-01';
const byId = id => EXAMPLES.find(e => e.id === id);
const run = ex => evaluate(ex.invoice, ex.supplier, ex.history, TODAY);
const codes = r => r.flags.map(f => f.code);

assert.strictEqual(digitDifferences('73120485', '73120486'), 1, 'one changed digit');
assert.strictEqual(digitDifferences('20-45-77', '204577'), 0, 'formatting ignored');

let r = run(byId('clean'));
assert.strictEqual(r.verdict, 'PAY', 'clean invoice pays: ' + JSON.stringify(r.flags));

r = run(byId('changed-digit-48k'));
assert.strictEqual(r.verdict, 'HOLD');
for (const c of ['bank-account-changed','email-domain-mismatch','just-under-threshold','round-amount','missing-po','pressure-language'])
  assert.ok(codes(r).includes(c), '48k flags ' + c);
assert.ok(r.flags[0].message.includes('ONE digit'), 'explains single-digit change');

r = run(byId('duplicate'));
assert.strictEqual(r.verdict, 'HOLD');
assert.ok(codes(r).includes('duplicate-invoice-number'));

r = run(byId('odd-amount-date'));
assert.strictEqual(r.verdict, 'SECOND LOOK');
for (const c of ['future-date','round-amount','due-before-issue']) assert.ok(codes(r).includes(c), 'odd flags ' + c);

// Same amount, new number = warning only.
const clean = byId('clean');
r = evaluate({ ...clean.invoice, number: 'INV-2099', amount: 6102.44 }, clean.supplier, clean.history, TODAY);
assert.ok(codes(r).includes('duplicate-amount'));
assert.strictEqual(r.verdict, 'SECOND LOOK');

// Amount far above typical = critical even with correct bank details.
r = evaluate({ ...clean.invoice, amount: 40000, poNumber: 'PO-1' }, clean.supplier, [], TODAY);
assert.strictEqual(r.verdict, 'HOLD');
assert.ok(codes(r).includes('amount-far-above-typical'));

console.log('All invoice-logic tests passed ✔');
