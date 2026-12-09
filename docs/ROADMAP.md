# Roadmap — RateBook (NEXOLVE)

RateBook is split into two distinct product lines so that **RateBook Basic** remains 100% offline-first on a single Android device while **RateBook Business** adds laptop-hosted LAN multi-user sync across Windows, Android, and iOS.

| Edition / Version | Capability | Status |
|---|---|---|
| **Basic v1** | Offline-first single-device Android purchase-price lookup (`com.ratebook.app`), append-only history, auditable corrections, alias search, explicit units, CSV import/export, optional device lock, loadable/removable demo data | **Implemented / Preserved** |
| **Basic v1.1** | Improved CSV templates and bulk onboarding helpers | Planned (Post-pilot) |
| **Business v1 (Product v2)** | **NEXOLVE RateBook Business:** Laptop-hosted Windows local server (`RateBook-Business-Setup.exe`, FastAPI + PostgreSQL + Web Admin Dashboard), Android & native iOS clients, Business 5 / 10 / Enterprise offline-signed licensing, Admin / Edit / View Only roles, QR pairing + manual Server URL, manual Refresh sync, 10k–50k Excel import, audit attribution, nightly encrypted backups + Google Drive sync | **Phase 1: Architecture & PRD Review** |
| **Business v1.1** | Invoice image / PDF extraction with mandatory staff verification before saving | Deferred |
| **Cloud v2 (Product v3)** | NEXOLVE-hosted multi-tenant cloud (`https://api.nexolve.in`) with `business_id` + RLS parity, multi-business management, and SaaS subscription billing | Deferred |

> **Discipline Rules:**
> 1. **Basic Preservation:** Never add mandatory server, account, or internet-sync requirements to RateBook Basic offline users. Existing Basic Room databases must upgrade cleanly without data loss.
> 2. **Sequential Delivery:** Approve Phase 1 architecture & open decisions -> lock OpenAPI/schema & build `ratebook-server` -> integrate Android (`wholesale-price-tracker`) -> build native iOS (`ratebook-ios`) -> execute 7-device E2E QA.
