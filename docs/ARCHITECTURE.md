# Cục Nợ — Architecture

This document defines the multi-module architecture, ownership boundaries, and non-negotiable invariants for the Cục Nợ Android MVP (derived from `DebtFlow-MVP-AI.pdf`).

## Module Layout (`android/`)

| Module | Type | Responsibility | Feature Mapping |
|---|---|---|---|
| `:core:domain` | Kotlin JVM | Immutable domain models, VND integer arithmetic, repository interface, and pure business engines (`BillSplitter`, `LedgerCalculator`, `ReconciliationEngine`). | Features 01–06 contracts + 03, 05, 06 engines |
| `:core:data` | Android Library | Room database, entities, DAOs, Keystore-backed face template cipher, dedup logic, transactional `LedgerRepositoryImpl`, and demo scenario seeder. | Feature 06 + persistence for 01, 04, 05 |
| `:feature:nlp` | Kotlin JVM | Reads Vietnamese payment messages with rules (`VietnameseTextParser`) and a 9 MB model trained for this one task (`SecondReader`, run in plain Kotlin); see "Two readers". Marked against `messages-dev.txt` and `messages-unseen.txt`. | Feature 02 |
| `:feature:notification` | Android Library | `NotificationListenerService`, opt-in bank allowlist, bank-specific credit/debit/balance parsers, listener health monitor, ingestion bridge, and simulator. | Feature 04 |
| `:feature:face` | Android Library | Bundled YuNet + InsightFace ResNet-50 (8-bit weights, non-commercial research licence) ONNX assets with SHA-256 verification, OpenCV DNN engine, freed after 30 s without use, L2 embedding matcher with ambiguity & duplicate-person guards, and enrollment manager. | Feature 01 |
| `:feature:scan` | Android Library | Text recognition on a photo of a bill (ML Kit, bundled model) and `BillParser`, which turns the lines into dishes, fees and the stated total. When they do not add up to it, the photo is read once more from an upright copy cut down to the writing. Lines of words are then read again by a Vietnamese recogniser (PP-OCRv5 on the OpenCV used for faces) for their tone marks; figures stay ML Kit's (`AccentReader`). | Bill photo |
| `:feature:voice` | Android Library | Vietnamese speech to text (sherpa-onnx, two Zipformer models checked by SHA-256 at build time). Loaded while listening and kept for 30 s; saved names are given to them as hints. The first model writes the text; the second (the first again when under 1 GB of memory is free) listens a little faster and slower, and a line that does not come out every time becomes a question (`checkedBy`). With a bill open it listens for the dishes on it, and `dishesIn` says which were named for certain and which to ask about. The first model is CC BY-NC-ND 4.0: the app may not earn money with it. | Speaking an order |
| `:app` | Android Application | Jetpack Compose Material 3 UI, navigation, dependency wiring, privacy/backup configuration, and end-to-end flows. | Features 01–06 UI |

## Ownership Boundaries (Stage 1)

- **Track B** owns:
  - `android/core/domain/src/main/kotlin/com/cucno/core/domain/engine/`
  - `android/core/domain/src/test/`
  - `android/feature/nlp/src/`
  - `android/core/data/src/`
- **Track A (Platform)** owns:
  - `android/feature/notification/src/`
  - `android/feature/face/src/`
- **Frozen Contracts** (do not modify during Stage 1):
  - `android/core/domain/src/main/kotlin/com/cucno/core/domain/model/`
  - `android/core/domain/src/main/kotlin/com/cucno/core/domain/repository/`
  - All Gradle build scripts (`settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, module `build.gradle.kts`).

## Non-Negotiable Financial & Privacy Invariants

1. **Integer VND Arithmetic**: All money amounts are `Long` in VND (never `Float`/`Double`). Addition/subtraction must be overflow-checked.
2. **Human Confirmation Required**: Neither bank notifications nor AI suggestions may auto-close or auto-subtract an obligation without explicit user confirmation.
3. **On-Device Privacy**:
   - Bank notifications, raw notification text, OTPs, account balances, and face photos/embeddings stay 100% on-device.
   - The network is used for one thing: finding and fetching new versions of the app (`Updater`). `network_security.xml` trusts no address but GitHub's, so TLS to anywhere else fails for every library in the app, and the manifest removes the service ML Kit reports its use through. The request carries nothing about the user, not even the phone's model. With "Tự cập nhật" off, nothing is asked until the user taps "Tìm bản mới".
   - Android refuses an update that is not signed with the release key, and `Updater.install` refuses a file that is another app or an older version.
   - Camera frames of the scan screen stay in memory and are dropped one by one. The camera permission is asked when that screen or the bill camera is first used, and both have a way on without it.
   - Photos and speech are read and dropped. A face is remembered only after the user turns the switch on and saves the order.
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
   - Requires at least `minEnrolledPeople` (default 2) enrolled profiles, cosine score `>= 0.40f`, and margin `top1 - top2 >= 0.10f` (`FaceRecognitionConfig`, measured in `feature/face/CALIBRATION.md`).
   - Without a clear face in the photo the detector looks again at half size, because it misses a face that fills the picture.
   - Live, on the scan screen (`LiveFaces`): a face is named after the same suggestion in 3 frames, asked about after 8 clear frames without one, and vectors are only made for faces not yet named or due a check. A face that differs from the last clear view in the same place (cosine under 0.30; on LFW 1 in 50,000 pairs of two people gets above it) starts anew, so swinging the phone to the next person never hands them the name of the one before.
   - If two or more faces in the same photo match the same person, none are auto-assigned to that person (`AMBIGUOUS_DUPLICATE_IN_PHOTO`).
8. **Draft Anti-Overwrite Guard**:
   - Each parsed draft line carries a monotonic `rowVersion`. Late results must be discarded if `rowVersion` changed while waiting.
9. **Notification Parsing & Dedup**:
   - Check `packageName` against opt-in allowlist before reading notification extras.
   - Separate credit transaction amount from balance (`Số dư` / `SD` / `Balance`), debits, OTPs, promos, and masked content.
   - Deduplicate by `notificationKey`, `(bankPackage, accountMask, txnCode)` with conflict flagging, and mark missing-code near-matches as `SUSPECT_DUPLICATE`.
   - Money out never touches the ledger by itself. A debit of at least 100.000đ with a certain amount (not cash taken out) asks once who it was for ("Vừa trả tiền"); the same amount within 5 minutes is the same payment, and one first seen after 30 minutes is left alone. One tap on a name, in the notification, writes the order.

10. **Knowing whose money it is**:
   - `payCode(sessionId, personId)` is a short code (`CN` + 5 letters or digits) that reminders and VietQR codes put in the transfer note. It is computed, not stored, so it needs no table and survives a backup. A code in the note outweighs a name or an amount.
   - Without a code: the full sender name, then a sender name that ends with a saved name ("NGUYEN THI LAN" for Lan), then the note, then the amount. All but the first two ask a question.
   - `guessOrder` looks through every order and stays quiet when only the amount fits or two fits are equal. The user's tap is still the confirmation of rule 2.
   - One transfer for several people is suggested only when their debts add up to exactly that amount.
   - Account numbers for VietQR live in the app's private preferences, never in the ledger backup, logs or notifications.
11. **Several people who paid**:
   - The phone's owner is a person like any other, with the fixed id `ME` ("me") and the name "Tôi". `Obligation.creditorId` null means the money is owed to them, `Payment.receiverId` null means they got it, so everything written before version 2 of the database keeps its meaning.
   - The payer's own part is stored too (`personId == creditorId`, or `ME` when the owner paid) and nobody owes it.
   - An order only the owner paid for is counted by `LedgerCalculator`. As soon as somebody else paid for something, `SessionLedgerSummary.group` holds a `GroupLedger`: what everybody paid minus what they had, settled with the fewest transfers that make it even (exact up to 14 people, close to it above). `personSummaries` then has only those who owe the owner.
   - Ticking a transfer and setting off debts write ordinary payments with ids that start with `settled:`. All payments of one tap are undone together, in every order it touched.
   - The database is at version 2 (`AutoMigration` 1 to 2, checked by updating an installed 1.7.0 in place). Backups are written as version 2 and read as 1 or 2.
12. **Names the app has learned** are ordinary aliases of a person. One is only written after the user said who it is, and an alias belongs to one person at a time.

## Two readers of messages

`VietnameseTextParser` reads a message with rules, then `SecondReader` reads it again: a small text encoder (4 layers of multilingual-e5-small, trained on 2,800 labelled messages, no network). It never sees names or figures, only where they stand, so it cannot invent either. For every amount it says whose it is and whether it is one person's, shared, a unit price or already paid.

- One saved person and one amount in every part, and no word that changes the meaning: the rules are enough and the model is not run.
- The model is sure (0.9): its answer. Not sure: the rules' answer, as a question. Contradictions, such as more people named than counted, are always a question.
- "Huy giống Lan", messages over 160 words, and what somebody owed, sent and has left (the three check each other): rules only.
- Common given names with a capital count as people before anybody is saved.
- What the writer had and what the payer had are nobody's debt, so they are not lines: `ownShareVnd` and `payerShareVnd` carry them, and the app shows them as rows of "Tôi" and of the payer.

Marked on messages neither had been trained or tuned on (right / asks / silently wrong):

| Messages | Rules alone | Both |
|---|---|---|
| 40 written last (`messages-test7`) | 24 / 9 / 7 | 33 / 7 / 0 |
| the same, with nobody saved in the app | 18 / 9 / 13 | 27 / 13 / 0 |
| 180 kept out of the training, but used to choose the rules above | 70 / 72 / 38 | 105 / 61 / 14 |

All of them were written by language models asked to write like people, not taken from real chats. Training: `android/tools/second-reader/README.md`.

## Why there is no general language model

Three models that run on a phone were marked on the 70 messages of the first unseen set, against the rules (December 2026, desktop CPU, answers forced into a fixed JSON shape):

| Reader | Fully right | Median time | Memory | File |
|---|---|---|---|---|
| Rules | 62 of 70 | under 1 ms | none | none |
| Gemma 4 E2B | 39 of 70 | 4.1 s | 1.7 GB | 2.5 GB |
| Qwen3 0.6B | 24 of 70 | 4.4 s | 1.2 GB | 343 MB |
| Qwen3.5 0.8B | 23 of 70 | 3.6 s | 2.2 GB | 791 MB |

They also answered where the rules ask ("Nam bằng Hùng" became 50.000đ each), which is the worst kind of mistake for money. Try again when a small model beats the rules on `messages-unseen.txt`.
