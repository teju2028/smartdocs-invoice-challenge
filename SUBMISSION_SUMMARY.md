# SmartDocs take-home — submission summary

**Candidate:** Kolli Durga Tejaswani · durgatejaswanikolli@gmail.com
**Project:** Invoice Check — HTML/CSS/JS frontend + Java Spring Boot backend (`backend/`)

## What I built

A side-by-side checker: the trusted **supplier record** on the left, the
**invoice that just arrived** on the right. As you type, it compares bank
account and sort code, sender email domain, supplier name, amount against the
supplier's typical range, invoice dates, PO presence, urgency wording, and
previously seen invoices — then gives one of three verdicts with reasons:

- **PAY** — everything matches the supplier record.
- **HOLD** — a critical mismatch (e.g. bank account changed, duplicate
  invoice number, lookalike sender domain, amount far above typical).
- **SECOND LOOK** — smaller flags that deserve a human check (round amount,
  just under an approval threshold, future date, missing PO…).

Checks are saved to an **audit trail**: the Spring Boot backend
(`POST /api/checks`, `GET /api/audit`, `GET /api/suppliers`) re-runs the
same rules server-side, stores every check in an H2 database via JPA, and
past checks feed the duplicate detection. The frontend calls the API on
save and falls back to `localStorage` (exportable as JSON) if the backend
is not running, so the page still works standalone. Four built-in examples cover a
clean invoice, a £48,000 invoice whose bank account differs by **one digit**
(with a lookalike email domain and “pay today” pressure), a duplicate, and an
odd round amount with a future date. The checking rules live in `logic.js` as
pure functions with Node tests (`node tests/logic.test.js`).

## Approach

I treated this as a fraud-prevention problem, not just a form: the most
expensive invoice mistake is paying the wrong bank account, so bank-detail
changes — especially a single changed digit — are critical and come with
“verify by phone on a known number” guidance. Everything else is graded
(critical vs warning) so the verdict is explainable rather than a mystery
score. The frontend is plain HTML/CSS/JS with no dependencies so it runs anywhere
by double-clicking `index.html`. Behind it is a small Spring Boot service
(Java 17, `mvn spring-boot:run` in `backend/`): a REST controller, a service
layer with the checking rules and SLF4J logging, bean validation, a global
exception handler returning clean JSON errors, and JPA/H2 persistence for
suppliers and audit records. Keeping the same flag codes on both sides means
the page gives instant feedback while the server stays the source of truth.
Tests cover the rules in Node (`node tests/logic.test.js`) and in Java
(`mvn test` - service tests plus MockMvc API tests).

## AI-use disclosure

I used an AI assistant (Muse) to help draft and structure the code (frontend
and the Spring Boot backend), example data, tests and documentation for this
take-home. I reviewed the logic and
wording, and I can explain and modify any part of it. The design decisions
described above — verdict grading, the one-digit bank warning, audit trail —
are the approach I chose and stand behind.
