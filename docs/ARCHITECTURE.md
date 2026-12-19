# DebtFlow Android — Architecture

This document defines the multi-module architecture, ownership boundaries, and non-negotiable invariants for the DebtFlow Android MVP (derived from `DebtFlow-MVP-AI.pdf`).

## Module Layout (`android/`)

| Module | Type | Responsibility | Feature Mapping |
|---|---|---|---|
| `:core:domain` | Kotlin JVM | Immutable domain models, VND integer arithmetic, repository interface, and pure business engines (`BillSplitter`, `LedgerCalculator`, `ReconciliationEngine`). | Features 01–06 contracts + 03, 05, 06 engines |
| `:core:data` | Android Library | Room database, entities, DAOs, Keystore-backed face template cipher, dedup logic, transactional `LedgerRepositoryImpl`, and demo scenario seeder. | Feature 06 + persistence for 01, 04, 05 |
| `:feature:nlp` | Kotlin JVM | On-device Vietnamese text parser, PII redactor, strict LLM relation JSON validator, optional Groq proxy client (3 s timeout), and `DraftVersionGuard`. | Feature 02 |
| `:feature:notification` | Android Library | `NotificationListenerService`, opt-in bank allowlist, bank-specific credit/debit/balance parsers, listener health monitor, ingestion bridge, and simulator. | Feature 04 |
| `:feature:face` | Android Library | Bundled YuNet + SFace INT8 ONNX assets with SHA-256 verification, OpenCV DNN engine, L2 embedding matcher with ambiguity & duplicate-person guards, and enrollment manager. | Feature 01 |
| `:app` | Android Application | Jetpack Compose Material 3 UI, navigation, dependency wiring, privacy/backup configuration, and end-to-end flows. | Features 01–06 UI |

## Ownership Boundaries (Stage 1)

- **Track B** owns:
  - `android/core/domain/src/main/kotlin/com/debtflow/core/domain/engine/`
  - `android/core/domain/src/test/`
  - `android/feature/nlp/src/`
  - `android/core/data/src/`
- **Track A (Platform)** owns:
  - `android/feature/notification/src/`
  - `android/feature/face/src/`
- **Frozen Contracts** (do not modify during Stage 1):
  - `android/core/domain/src/main/kotlin/com/debtflow/core/domain/model/`
  - `android/core/domain/src/main/kotlin/com/debtflow/core/domain/repository/`
  - All Gradle build scripts (`settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, module `build.gradle.kts`).

## Non-Negotiable Financial & Privacy Invariants

1. **Integer VND Arithmetic**: All money amounts are `Long` in VND (never `Float`/`Double`). Addition/subtraction must be overflow-checked.
2. **Human Confirmation Required**: Neither bank notifications nor AI suggestions may auto-close or auto-subtract an obligation without explicit user confirmation.
3. **On-Device Privacy**:
   - Bank notifications, raw notification text, OTPs, account balances, and face photos/embeddings stay 100% on-device.
   - Never send notification or face data to any external API.
   - Never log raw notification content, OTPs, or balances.
   - `android:allowBackup="false"` with explicit backup and data-extraction exclusion rules.
4. **Optimistic Concurrency & Idempotency**:
   - Ledger mutations validate `expectedRevision` and reject stale writes with `RevisionConflict`.
   - Every mutation carries an `actionId`; duplicates return `AlreadyProcessed` without double-writing.
5. **Atomic Reassignment & Undo**:
   - Reassigning a payment (e.g., Huy -> Lan) reverses old allocations and creates new ones inside a single Room transaction while preserving the original `Payment` record.
   - Any ledger mutation invalidates existing `ReminderDraft` records for that session.
6. **Group Remaining vs. Overpayment Math**:
   - `groupRemainingVnd = max(0, totalObligationsVnd - allocatedTotalVnd - pendingScopeUnallocatedVnd)` where `pendingScopeUnallocatedVnd` counts ONLY scope-verified, non-overpayment payments.
   - Overpayment surplus from one person is tracked in `overpaymentSurplusVnd` and never offsets another person's remaining debt.
   - Ambiguous payments keep candidate people in `AMBIGUOUS_PENDING` with `canRemindIndividually = false`.
7. **Face Recognition Safety**:
   - Requires at least `minEnrolledPeople` (default 2) enrolled profiles, cosine score `>= 0.65f`, and margin `top1 - top2 >= 0.10f`.
   - If two or more faces in the same photo match the same person, none are auto-assigned to that person (`AMBIGUOUS_DUPLICATE_IN_PHOTO`).
8. **Draft Anti-Overwrite Guard**:
   - Each parsed draft line carries a monotonic `rowVersion`. Late AI results must be discarded if `rowVersion` changed while waiting.
9. **Notification Parsing & Dedup**:
   - Check `packageName` against opt-in allowlist before reading notification extras.
   - Separate credit transaction amount from balance (`Số dư` / `SD` / `Balance`), debits, OTPs, promos, and masked content.
   - Deduplicate by `notificationKey`, `(bankPackage, accountMask, txnCode)` with conflict flagging, and mark missing-code near-matches as `SUSPECT_DUPLICATE`.
