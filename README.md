# Invoice Check — SmartDocs take-home

A small web app (plain HTML/CSS/JS frontend + Java Spring Boot backend) that compares an incoming invoice against the
supplier record you already trust, and gives a plain-English verdict:
**PAY**, **HOLD**, or **SECOND LOOK**, with the reasons listed.

## Run it

Frontend only (quick look):

1. Unzip the folder.
2. Open `index.html` in any modern browser (double-click it).
   Checks run in the page, audit trail is kept in `localStorage`.

With the backend (the full version):

```bash
cd backend
mvn spring-boot:run        # needs JDK 17+ and Maven
# API on http://localhost:8080  (H2 console at /h2-console)
```

Then open `index.html` as above. “Save check” now calls the backend,
which re-runs the same rules server-side and saves the check in the
database; the audit trail on the page is loaded from `GET /api/audit`.
If the backend is off, the page says so and falls back to localStorage.

### API

| Endpoint | What it does |
|---|---|
| `POST /api/checks` | Body `{supplier, invoice, history}` → verdict + flags, saved to audit (201). Bad input → 400 with field details. |
| `GET /api/audit` | Past checks, newest first. |
| `GET /api/suppliers` | Seeded supplier records. |

Example:

```bash
curl -X POST localhost:8080/api/checks -H 'Content-Type: application/json' -d '{
  "supplier": {"name":"Harbour IT Services Ltd","email":"billing@harbourit.co.uk",
    "sortCode":"30-96-54","accountNumber":"73120485",
    "typicalMin":8000,"typicalMax":30000,"currency":"GBP","poRequiredAbove":10000},
  "invoice": {"number":"HIT-881","supplierName":"Harbour IT Services Ltd",
    "email":"billing@harbour-it.co.uk","sortCode":"30-96-54",
    "accountNumber":"73120486","amount":48000,"currency":"GBP",
    "date":"2026-12-30","dueDate":"2027-01-06","poNumber":"",
    "notes":"URGENT: our bank details have changed, please pay today."},
  "history": []}'
# -> {"verdict":"HOLD", ... bank-account-changed ...}
```

Backend tests: `cd backend && mvn test`
(service rules are unit-tested with a Mockito-mocked repository;
API tests use MockMvc against the real app + H2.)

### Mock data / trying the API

Seeded on startup (`config/DataSeeder.java`, also the `mock` profile:
`mvn spring-boot:run -Dspring-boot.run.profiles=mock`): 3 suppliers
(Northgate, Harbour IT, Meadow Print) and 2 past paid invoices
(`INV-1987`, `HIT-842`) so duplicate checks work straight away.
If the backend is down, the page switches to mock mode automatically
(local rules + localStorage audit) and says so on screen.

Sample payloads in `samples/` (`check-48k-hold.json`,
`check-clean-pay.json`, `check-duplicate-hold.json`) plus a Postman
collection (`samples/invoice-check.postman_collection.json`):

```bash
curl -X POST localhost:8080/api/checks -H 'Content-Type: application/json' \
  -d @samples/check-48k-hold.json
curl localhost:8080/api/audit
curl localhost:8080/api/suppliers
```

Optionally, serve it locally instead:

```bash
cd smartdocs-invoice-challenge
python3 -m http.server 8000   # then open http://localhost:8000
```

## Try it

Use the **“Try an example”** dropdown (the app opens on the interesting one):

| Example | Expected verdict |
|---|---|
| Clean invoice | ✅ PAY |
| Changed bank digit, £48,000, lookalike email, “pay today” | ⛔ HOLD |
| Duplicate invoice number | ⛔ HOLD |
| Round £12,000 amount + future date | 👀 SECOND LOOK |

Edit any field — the verdict updates as you type, and mismatched bank/email
fields are highlighted in red. **Save check to audit trail** records the
decision in `localStorage` (this browser only); saved invoices also join the
duplicate-check history, so checking the same invoice twice flags it.
The audit trail can be exported as JSON.

## What it checks

- **Bank details** — account/sort code vs supplier record, with a specific
  warning when the account differs by exactly **one digit**.
- **Sender identity** — email domain vs record (including lookalike domains),
  supplier-name similarity.
- **Duplicates** — same invoice number, or same amount under a new number.
- **Amount sanity** — vs the supplier's typical range, unusually round
  amounts, amounts just under a £50,000 approval threshold, missing PO.
- **Dates** — future-dated, very old, due-before-issue, weekend-dated.
- **Pressure language** — “urgent”, “bank details have changed”, etc.

Any critical flag → **HOLD**. Warnings → **SECOND LOOK**. No flags → **PAY**.
The tool never auto-pays anything; it only advises. If bank details differ,
verify by phoning a number you already had — never one printed on the invoice.

## Files

- `index.html` / `styles.css` / `app.js` — the page and UI wiring.
  `app.js` calls the backend on save, falls back to localStorage.
- `logic.js` — checking rules as pure functions (also loadable in Node).
- `tests/logic.test.js` — logic tests: `node tests/logic.test.js`
- `backend/` — Spring Boot 3 / Java 17 service:
  `controller/ApiController` (REST), `service/InvoiceCheckService`
  (same rules as `logic.js`, SLF4J logging), JPA entities + H2 database
  for suppliers and the audit trail, bean validation on requests, and a
  `GlobalExceptionHandler` so errors always come back as clean JSON.
  Tests in `backend/src/test` (service rules + MockMvc API tests).
- `SUBMISSION_SUMMARY.md` — summary of approach and AI-use disclosure.

## Design choices / trade-offs

- **Frontend stays dependency-free** so a reviewer can open it anywhere;
  the **Spring Boot backend** is where checks are saved properly
  (H2 for the take-home, would swap for Postgres in real life - only the
  datasource config changes). Rules exist on both sides with the same flag
  codes: instant feedback in the page, server as the source of truth.
- **Rules are transparent and explainable** rather than a black-box score —
  in finance, “why was this held?” matters as much as the verdict.
- Amount thresholds (£50k, 3× typical max) are heuristics, clearly labelled
  as warnings vs criticals, and easy to tune in `logic.js`.
- Known limits: single-currency formatting (£), no OCR/PDF parsing of real
  invoices, Next steps would be PDF extraction,
  login/roles for finance officers, and an approval workflow.
