# Prompt: Build the "Claims AI" Adjuster Web UI

> Copy everything below this line into your AI coding assistant (Claude Code, Cursor, v0, Lovable, etc.).

---

## Role & Goal

You are a senior frontend engineer. Build a production-quality, single-page web application called **Claims AI – Adjuster Workbench**. It is the frontend for an existing Spring Boot REST backend ("Claims AI") that ingests auto-insurance claims, accepts photo and document uploads, runs an asynchronous AI pipeline (image quality check → damage detection → document classification/OCR → field extraction → validation → fraud checks → report generation → push to claim system), and asks human adjusters to review low-confidence results.

The UI must let an adjuster:
1. Create and browse claims (FNOL – first notice of loss).
2. Upload vehicle photos and supporting documents to a claim.
3. Trigger AI processing and watch progress live.
4. Inspect AI results: damage findings (with bounding boxes drawn on photos), extracted document fields, fraud signals, and the processing timeline.
5. Confirm / correct / reject individual AI findings and extracted fields (human-in-the-loop).
6. Review and approve the generated claim report.
7. Work through a queue of review tasks.

Do **not** change the backend. Build only the frontend, matching the API contract below exactly.

---

## Tech Stack (use exactly this unless told otherwise)

- **React 18 + TypeScript + Vite** (dev server on port **5173** – this origin is already allowed by backend CORS; port 3000 is also allowed).
- **React Router v6** for routing.
- **TanStack Query (React Query) v5** for all server state, caching, polling and mutations.
- **Axios** with a single configured instance (`src/api/client.ts`).
- **Tailwind CSS** + **shadcn/ui** (Radix) components for UI. **lucide-react** for icons.
- **react-hook-form + zod** for forms and validation.
- **react-dropzone** for drag-and-drop uploads.
- **date-fns** for date formatting.
- **Recharts** only if needed for small charts (confidence/cost).
- **Vitest + React Testing Library + MSW** for tests.
- ESLint + Prettier. Strict TypeScript (`"strict": true`).

Configuration: read the backend base URL from `import.meta.env.VITE_API_BASE_URL`, defaulting to `http://localhost:8081`. All endpoints are under `/api/v1`. Provide a `.env.example`.

There is **no authentication** on the backend yet. Add a simple "Adjuster ID" setting (stored in `localStorage`, editable from the header user menu, required on first launch) — it is sent as `adjusterId` in review actions and `assignedTo` when completing tasks, and as `uploadedBy` on uploads. Structure the Axios client so a Bearer token interceptor can be added later.

---

## Backend API Contract

Base: `{VITE_API_BASE_URL}/api/v1`. JSON everywhere except uploads (multipart) and file content (binary). IDs are UUID strings. Timestamps are ISO-8601 UTC strings (`Instant`). Decimals (`BigDecimal`) arrive as JSON numbers. Confidence values are 0..1.

### Pagination
List endpoints accept Spring pageable query params: `page` (0-based), `size`, `sort` (e.g. `sort=createdAt,desc`). They return:
```ts
interface PageResponse<T> { content: T[]; page: number; size: number; totalElements: number; totalPages: number; }
```

### Errors
All errors return:
```ts
interface ErrorResponse { timestamp: string; status: number; error: string; message: string; path: string; details: string[]; }
```
Status codes used: `400` (validation failed / malformed – `details` has field messages like `"policyNumber: must not be blank"`), `404` not found, `409` conflict (e.g. invalid status transition, report already approved), `413` upload too large, `500` storage/unexpected. Show `message` in a toast; map `details` onto form fields where possible.

### Claims — `ClaimController` (`/api/v1/claims`)

| Method | Path | Body / Params | Response |
|---|---|---|---|
| POST | `/claims` | `CreateClaimRequest` | `201` `ClaimResponse` |
| GET | `/claims` | `?status=ClaimStatus&page&size&sort` (default size 20, sort createdAt) | `PageResponse<ClaimResponse>` |
| GET | `/claims/{id}` | – | `ClaimResponse` |
| PATCH | `/claims/{id}` | `UpdateClaimRequest` (partial; null = unchanged) | `ClaimResponse` |
| POST | `/claims/{id}/files` | `multipart/form-data`, part name **`files`** (repeatable, multiple files), optional query `?uploadedBy=` | `201` `UploadResponse` |
| POST | `/claims/{id}/process` | – | `202` `ProcessResponse` |
| GET | `/claims/{id}/files` | page params (default size 50, sort uploadedAt) | `PageResponse<ClaimFileResponse>` |
| GET | `/claims/{id}/findings` | page params (default 50) | `PageResponse<DamageFindingResponse>` |
| GET | `/claims/{id}/documents` | page params (default 50) | `PageResponse<DocumentExtractionResponse>` |
| GET | `/claims/{id}/fraud-signals` | page params (default 50) | `PageResponse<FraudSignalResponse>` |
| GET | `/claims/{id}/reports` | page params (default 20, sort version DESC) | `PageResponse<ClaimReportResponse>` |
| GET | `/claims/{id}/timeline` | – | `ProcessingRunResponse[]` (plain array, not paged) |

### Files — `FileController` (`/api/v1/files`)

| Method | Path | Response |
|---|---|---|
| GET | `/files/{fileId}` | `ClaimFileResponse` |
| GET | `/files/{fileId}/content` | Raw bytes with the file's real `Content-Type`, `Content-Disposition: inline`. Use directly as `<img src>` for images, `<iframe>`/new tab for PDFs, download link for others. |

### Reports — `ReportController` (`/api/v1/reports`)

| Method | Path | Response |
|---|---|---|
| GET | `/reports/{id}` | `ClaimReportResponse` |
| POST | `/reports/{id}/approve` | `ClaimReportResponse` (may return `409` if not approvable) |

### Review tasks — `ReviewTaskController` (`/api/v1/review-tasks`)

| Method | Path | Body / Params | Response |
|---|---|---|---|
| GET | `/review-tasks` | `?status=ReviewTaskStatus` (default `OPEN`) `&page&size&sort` (default 20, sort createdAt) | `PageResponse<ReviewTaskResponse>` |
| POST | `/review-tasks/{id}/complete` | optional `{ "assignedTo": string }` | `ReviewTaskResponse` |

### Human review — `ReviewController` (`/api/v1`)

| Method | Path | Body | Response |
|---|---|---|---|
| POST | `/findings/{id}/review` | `ReviewActionRequest` | `204 No Content` |
| POST | `/fields/{id}/review` | `ReviewActionRequest` | `204 No Content` |

`ReviewActionRequest`:
- `action`: `"CONFIRM" | "CORRECT" | "REJECT"` (required)
- `adjusterId`: string (required, non-blank)
- `correctedValue`: object, required when action = `CORRECT`:
  - for a **finding**: `{ "part": string, "damageType": DamageType, "severity": Severity }`
  - for a **field**: `{ "value": string }`
- `comment`: optional string

After a 204, invalidate the relevant claim queries (findings/documents/reports/review-tasks) and refetch.

### TypeScript models (generate in `src/api/types.ts` exactly)

```ts
export type UUID = string;
export type ISODate = string;

export type ClaimStatus = 'OPEN' | 'AWAITING_CUSTOMER' | 'PROCESSING' | 'PENDING_REVIEW' | 'REPORT_READY' | 'SENT_TO_CLAIM_SYSTEM' | 'CLOSED' | 'FAILED';
export type LineOfBusiness = 'AUTO' | 'HOME';
export type FileKind = 'IMAGE' | 'DOCUMENT';
export type FileStatus = 'UPLOADED' | 'REJECTED' | 'QUEUED' | 'PROCESSING' | 'PROCESSED' | 'NEEDS_REVIEW' | 'FAILED';
export type DocType = 'POLICE_REPORT' | 'REPAIR_ESTIMATE' | 'INVOICE' | 'DRIVER_LICENSE' | 'REGISTRATION' | 'OTHER' | 'UNKNOWN';
export type DamageType = 'DENT' | 'SCRATCH' | 'CRACK' | 'SHATTER' | 'BROKEN' | 'MISSING' | 'DEFORMED' | 'PAINT_DAMAGE' | 'OTHER';
export type Severity = 'MINOR' | 'MODERATE' | 'SEVERE' | 'TOTAL';
export type FindingReviewStatus = 'PENDING' | 'CONFIRMED' | 'CORRECTED' | 'REJECTED';
export type DocumentValidationStatus = 'PENDING' | 'PASSED' | 'FAILED' | 'NEEDS_REVIEW';
export type FieldValidationStatus = 'PENDING' | 'VALID' | 'INVALID' | 'MISSING';
export type FieldReviewStatus = 'PENDING' | 'CONFIRMED' | 'CORRECTED';
export type FraudSignalType = 'DUPLICATE_IMAGE' | 'EXIF_DATE_MISMATCH' | 'EXIF_LOCATION_MISMATCH' | 'EDITED_IMAGE' | 'AI_GENERATED_IMAGE' | 'PRE_EXISTING_DAMAGE' | 'STORY_MISMATCH' | 'VIN_MISMATCH' | 'DOCUMENT_INCONSISTENCY' | 'OTHER';
export type ReportStatus = 'DRAFT' | 'PENDING_REVIEW' | 'APPROVED' | 'SENT' | 'SUPERSEDED';
export type TriageCategory = 'FAST_TRACK' | 'STANDARD' | 'COMPLEX' | 'SIU_REVIEW';
export type ProcessingStage = 'QUALITY_CHECK' | 'IMAGE_ANALYSIS' | 'DOC_CLASSIFY' | 'TEXT_EXTRACT' | 'FIELD_EXTRACT' | 'VALIDATION' | 'FRAUD_CHECK' | 'REPORT_GENERATION' | 'CLAIM_SYSTEM_PUSH';
export type RunStatus = 'RUNNING' | 'SUCCEEDED' | 'FAILED';
export type ReviewTaskType = 'LOW_CONFIDENCE' | 'POOR_IMAGE_QUALITY' | 'VALIDATION_FAILED' | 'FRAUD_REVIEW' | 'REPORT_APPROVAL';
export type ReviewTaskStatus = 'OPEN' | 'IN_PROGRESS' | 'DONE';
export type FeedbackAction = 'CONFIRM' | 'CORRECT' | 'REJECT';

export interface CreateClaimRequest {
  policyNumber: string;        // required, max 100
  lossDate?: ISODate | null;   // send as full ISO instant, e.g. "2026-10-30T14:00:00Z"
  lossLocation?: string;       // max 500
  lossDescription?: string;    // max 5000
  reportedBy?: string;         // max 200
}
export type UpdateClaimRequest = Partial<Omit<CreateClaimRequest, 'policyNumber'>>; // policyNumber is NOT editable

export interface ClaimResponse {
  id: UUID; claimNumber: string; policyNumber: string; lineOfBusiness: LineOfBusiness;
  lossDate: ISODate | null; lossLocation: string | null; lossDescription: string | null; reportedBy: string | null;
  status: ClaimStatus; externalClaimId: string | null; createdAt: ISODate; updatedAt: ISODate;
}

export interface ClaimFileResponse {
  id: UUID; claimId: UUID; fileKind: FileKind; docType: DocType | null; docTypeConfidence: number | null;
  originalFilename: string; mimeType: string; sizeBytes: number; sha256: string;
  status: FileStatus; rejectionReason: string | null; uploadedAt: ISODate;
}
export interface FileUploadResult { originalFilename: string; accepted: boolean; fileId: UUID | null; reason: string | null; }
export interface UploadResponse { results: FileUploadResult[]; files: ClaimFileResponse[]; }
export interface ProcessResponse { claimId: UUID; queuedFiles: number; }

export interface BBox { x: number; y: number; w: number; h: number; } // fractions 0..1 of image size, x,y = top-left
export interface DamageFindingResponse {
  id: UUID; claimId: UUID; fileId: UUID; vehicleId: UUID | null; part: string; zone: string | null;
  damageType: DamageType; severity: Severity; confidence: number;
  bbox: BBox | null; description: string | null; preExistingSuspected: boolean;
  reviewStatus: FindingReviewStatus; createdAt: ISODate;
}

export interface ExtractedFieldResponse {
  id: UUID; documentId: UUID; fieldName: string; rawValue: string | null; normalizedValue: string | null;
  confidence: number | null; pageNumber: number | null; validationStatus: FieldValidationStatus;
  reviewStatus: FieldReviewStatus; correctedValue: string | null;
}
export interface DocumentExtractionResponse {
  id: UUID; fileId: UUID; pageCount: number | null; ocrUsed: boolean; language: string | null;
  validationStatus: DocumentValidationStatus; createdAt: ISODate; fields: ExtractedFieldResponse[];
}

export interface FraudSignalResponse {
  id: UUID; claimId: UUID; fileId: UUID | null; signalType: FraudSignalType; score: number;
  details: Record<string, unknown>; createdAt: ISODate;
}

export interface ReportJson {
  vehicle?: Record<string, unknown>;
  damageFindings?: Array<Record<string, unknown>>;
  fraudSignals?: Array<Record<string, unknown>>;
  consistencyIssues?: Array<{ category: string; description: string; confidence: number }>;
  estimatedCostMin?: number; estimatedCostMax?: number; totalLossLikely?: boolean;
  triageCategory?: TriageCategory; generatedAt?: ISODate;
  [key: string]: unknown;
}
export interface ClaimReportResponse {
  id: UUID; claimId: UUID; version: number; status: ReportStatus; narrative: string | null;
  reportJson: ReportJson; overallConfidence: number | null; triageCategory: TriageCategory | null;
  estimatedCostMin: number | null; estimatedCostMax: number | null; totalLossLikely: boolean | null; createdAt: ISODate;
}

export interface ProcessingRunResponse {
  id: UUID; claimId: UUID; fileId: UUID | null; stage: ProcessingStage; modelProvider: string | null;
  modelName: string | null; promptVersion: string | null; status: RunStatus; errorMessage: string | null;
  usage: Record<string, unknown> | null; startedAt: ISODate; finishedAt: ISODate | null;
}

export interface ReviewTaskResponse {
  id: UUID; claimId: UUID; reportId: UUID | null; fileId: UUID | null; taskType: ReviewTaskType;
  reason: string | null; status: ReviewTaskStatus; assignedTo: string | null; createdAt: ISODate; completedAt: ISODate | null;
}

export interface ReviewActionRequest {
  action: FeedbackAction; adjusterId: string; correctedValue?: Record<string, unknown>; comment?: string;
}
```
Treat any field as possibly `null` defensively; never crash on missing optional data or unknown enum values (render them as a neutral badge with the raw text).

### Upload constraints (enforce client-side too)
- Accepted types: any `image/*` (jpeg, png, heic, webp…), `application/pdf`, `application/msword`, `.docx` (`application/vnd.openxmlformats-officedocument.wordprocessingml.document`), `text/plain`.
- Max **20 MB per file**, **100 MB per request**. Split larger batches into multiple requests automatically.
- Backend may still reject individual files (e.g. duplicate, unsupported, too small/blurry). Always render `UploadResponse.results` per file: green "Accepted" or red "Rejected: {reason}".
- Image quality rules on the server: min 640×480, blur and brightness checks. Show a hint in the dropzone: "Photos should be at least 640×480, in focus and well lit."

---

## Information Architecture & Screens

App shell: left sidebar (Dashboard, Claims, Review Queue, Settings), top header with global claim search box (by claim number / policy number – filter the claims list client-side on the loaded page for now), adjuster ID chip, light/dark mode toggle. Responsive down to tablet width (1024px); mobile is nice-to-have.

### 1. Dashboard (`/`)
- KPI cards: count of claims per key status (fetch `GET /claims?status=X&size=1` and read `totalElements` for each of OPEN, PROCESSING, PENDING_REVIEW, REPORT_READY, FAILED), and open review tasks (`GET /review-tasks?status=OPEN&size=1`).
- "Recent claims" table (latest 10, `sort=createdAt,desc`).
- "My open review tasks" preview (latest 5).
- Clicking a card navigates to the filtered list.

### 2. Claims list (`/claims`)
- Server-paginated table: Claim #, Policy #, LOB, Loss date, Location, Reported by, Status badge, Created, Updated.
- Status filter dropdown (maps to `?status=`), sortable columns (maps to `sort=`), page size selector (10/20/50). Keep filters/page in URL query string so links are shareable.
- "New Claim" primary button → create dialog/page.
- Row click → claim detail.
- Empty state with CTA; skeleton loaders while fetching.

### 3. New claim (`/claims/new` or modal)
- Form: Policy number (required), Loss date + time (date-time picker → convert local time to ISO UTC instant), Loss location, Loss description (textarea with live char count / 5000), Reported by.
- zod schema mirrors backend limits. On `400`, map `details` ("field: message") onto fields.
- On success, navigate to the new claim's detail page on the **Upload** step.

### 4. Claim detail (`/claims/:id`) — the core screen
Header: claim number, policy number, status badge, LOB, loss date, created/updated, external claim ID (if pushed). Actions: **Edit** (PATCH; policy number read-only), **Process with AI** (POST `/process`), link to latest report.

A horizontal **status stepper** derived from `ClaimStatus`: OPEN → PROCESSING → PENDING_REVIEW → REPORT_READY → SENT_TO_CLAIM_SYSTEM → CLOSED (show FAILED/AWAITING_CUSTOMER as red/amber states).

Tabs:

**a) Overview** – loss details, quick stats (files count, findings count, fraud signals count, latest report triage + cost range), open review tasks for this claim (filter review-tasks result by `claimId`).

**b) Files & Upload**
- Drag-and-drop zone (multi-file) with per-file client validation, progress bar (Axios `onUploadProgress`), and per-file server result.
- Files grid: image thumbnails (from `/files/{id}/content`), document icons for non-images. Each card shows filename, size (human readable), kind, doc type + confidence (for documents), file status badge, rejection reason (if REJECTED).
- Click an image → **Image viewer** modal: full image with **damage bounding boxes overlaid** (from findings where `fileId` matches; bbox fractions × rendered image size, color by severity, label "part · damageType · 87%"). Hover a box highlights the finding in a side list and vice versa.
- Click a PDF → open in an embedded viewer / new tab. Others → download.
- "Process with AI" button here too; disabled if no files in UPLOADED status. After `202`, toast "Queued N files for AI processing" (`queuedFiles`).

**c) Damage Findings**
- Table/cards grouped by file (with thumbnail) or by part/zone (toggle).
- Columns: part, zone, damage type, severity (colored: MINOR green, MODERATE amber, SEVERE orange, TOTAL red), confidence (progress bar; < 0.6 highlighted as "Low confidence"), "Pre-existing suspected" warning badge, description, review status.
- Row actions: **Confirm**, **Correct** (dialog with part text input, damageType select, severity select, optional comment), **Reject** (with optional comment). Calls `POST /findings/{id}/review`. Disable actions once reviewStatus ≠ PENDING (allow re-review via a "Change" menu item).
- Filter chips: severity, review status, low-confidence only.

**d) Documents**
- One card per `DocumentExtractionResponse`: linked file name (look up `fileId` in the files list), doc type, page count, "OCR used" badge, language, validation status.
- Extracted fields table: field name (humanize snake/camel case), raw value, normalized value, confidence, page number, validation status (VALID green / INVALID red / MISSING grey), review status, corrected value.
- Row actions: **Confirm**, **Correct** (dialog with single `value` input prefilled with normalized/raw value), via `POST /fields/{id}/review`. (Fields have no REJECT state in the backend — only show Confirm and Correct for fields.)
- Side-by-side: document preview (iframe of `/files/{fileId}/content`) next to its fields.

**e) Fraud Signals**
- List of signals with icon per type, human label (e.g. `EXIF_DATE_MISMATCH` → "Photo date doesn't match loss date"), score as a risk meter (≥ 0.8 red "High risk"), linked file thumbnail if `fileId`, and a collapsible pretty-printed `details` JSON viewer.
- Banner at top if any score ≥ 0.8 or latest report triage = `SIU_REVIEW`: "Flagged for Special Investigations review".

**f) Report**
- Version selector (reports list is version DESC; latest first; SUPERSEDED versions greyed).
- Report view: status badge, triage category badge (FAST_TRACK green, STANDARD blue, COMPLEX amber, SIU_REVIEW red), overall confidence, estimated cost range formatted as USD (`$1,200 – $2,800`), "Total loss likely" warning, narrative (render with preserved line breaks / markdown), vehicle summary key-value table, damage findings summary, fraud signals summary, consistency issues list, generated-at.
- **Approve report** button (`POST /reports/{id}/approve`), only enabled when status is DRAFT or PENDING_REVIEW; confirm dialog first; handle `409` gracefully. After approve, invalidate claim + reports + review tasks.
- "Download JSON" (raw `reportJson`) and "Print" (print-friendly CSS) buttons.

**g) Timeline**
- Vertical timeline from `GET /claims/{id}/timeline`: stage (humanized), file name if `fileId`, status (RUNNING spinner / SUCCEEDED check / FAILED x with `errorMessage`), model provider + model name + prompt version, duration (`finishedAt - startedAt`), token usage from `usage` (show keys like prompt/completion/total tokens if present).
- Group by file, with a "claim-level" group for runs where `fileId` is null.

### Live progress (polling)
The pipeline is asynchronous. While claim status is `PROCESSING` **or** any file is `QUEUED`/`PROCESSING` **or** any timeline run is `RUNNING`, poll every **3 seconds** with React Query `refetchInterval` for: claim, files, timeline. When processing settles, stop polling and refetch findings, documents, fraud signals, reports and review tasks once. Show a subtle "AI is processing… (n of m files done)" progress banner on the claim page. Stop polling when the tab is hidden (`refetchIntervalInBackground: false`).

### 5. Review Queue (`/review`)
- Tabs for status OPEN / IN_PROGRESS / DONE (`?status=`), paginated.
- Columns: task type (badge + human label), reason, claim (fetch & show claim number; cache claims by id), file (thumbnail if `fileId`), created, assigned to, completed at.
- Filter by task type (client-side on current page).
- Row click → deep link into the claim detail on the relevant tab:
  - `LOW_CONFIDENCE` / `POOR_IMAGE_QUALITY` → Findings or Files tab focused on `fileId`
  - `VALIDATION_FAILED` → Documents tab focused on `fileId`
  - `FRAUD_REVIEW` → Fraud tab
  - `REPORT_APPROVAL` → Report tab on `reportId`
- **Complete** button → `POST /review-tasks/{id}/complete` with `{ assignedTo: adjusterId }`; optimistic update removes it from the OPEN list.

### 6. Settings (`/settings`)
- Adjuster ID, API base URL override (stored in localStorage, falls back to env), polling interval, theme. "Test connection" button that calls `GET /api/v1/claims?size=1` and shows success/failure.

---

## Code Structure

```
src/
  api/
    client.ts            // axios instance, baseURL, error normalization to ErrorResponse, interceptors
    types.ts             // all models above
    claims.ts            // createClaim, listClaims, getClaim, updateClaim, uploadFiles, processClaim, listFiles, listFindings, listDocuments, listFraudSignals, listReports, getTimeline
    files.ts             // getFile, fileContentUrl(id)
    reports.ts           // getReport, approveReport
    reviewTasks.ts       // listReviewTasks, completeReviewTask
    review.ts            // reviewFinding, reviewField
  hooks/                 // React Query hooks: useClaims, useClaim, useClaimFiles, useUploadFiles, useProcessClaim, useFindings, useReviewFinding, ... with a central queryKeys factory
  components/
    layout/              // AppShell, Sidebar, Header
    common/              // StatusBadge, ConfidenceBar, SeverityBadge, EmptyState, ErrorState, Pagination, JsonViewer, ConfirmDialog, FileThumbnail
    claims/  files/  findings/  documents/  fraud/  reports/  timeline/  review/
  pages/                 // DashboardPage, ClaimsListPage, NewClaimPage, ClaimDetailPage, ReviewQueuePage, SettingsPage, NotFoundPage
  lib/                   // formatters (currency, bytes, dates, enum humanizer), constants (enum → label/color maps), adjuster store
  test/                  // MSW handlers with realistic fixtures for every endpoint
```

Requirements:
- A single `queryKeys` factory (e.g. `['claims', id, 'findings']`) and consistent invalidation after every mutation.
- One central map for every enum → `{ label, color, icon }` so badges are consistent everywhere.
- Global error boundary + per-query `ErrorState` with retry. Toasts (sonner) for mutation success/failure using `ErrorResponse.message`.
- Loading skeletons for every list/table; no layout jumps.
- Accessibility: keyboard navigable tables and dialogs, aria labels on icon buttons, color is never the only signal (pair with text/icon), WCAG AA contrast in both themes.
- Format all dates in the user's local timezone (`MMM d, yyyy h:mm a`), show relative time on hover.
- Never hard-code `localhost` outside the config module.

---

## Mock Mode

Provide an MSW-powered mock mode (`VITE_USE_MOCKS=true`) with realistic fixtures (a few claims in different statuses, image files with bbox findings, a police report extraction with VALID/INVALID fields, fraud signals including EXIF_DATE_MISMATCH and DUPLICATE_IMAGE, a report with narrative and cost range, and open review tasks of each type) so the UI can be developed and demoed without the backend. Simulate processing progression (QUEUED → PROCESSING → PROCESSED over ~10 seconds) so polling can be seen working.

---

## Tests

- Unit tests for formatters, enum maps, bbox scaling, upload batching (splitting > 100 MB).
- Component tests (RTL + MSW) for: create-claim form validation and 400 error mapping; upload flow showing accepted/rejected per file; findings Correct dialog sending the exact `ReviewActionRequest` body; report approve with 409 handling; review task complete.
- `npm run test`, `npm run lint`, `npm run build` must all pass.

---

## Deliverables

1. Full working project with `README.md`: setup, env vars (`VITE_API_BASE_URL`, `VITE_USE_MOCKS`), how to run against the real backend (`http://localhost:8081`, CORS already allows `http://localhost:5173`), and how to run in mock mode.
2. Scripts: `dev`, `build`, `preview`, `test`, `lint`, `format`.
3. Optional `Dockerfile` (multi-stage, nginx serving the build) with the API URL injectable at runtime.

Build it incrementally: scaffold + API layer + types first, then the claims list/create, then claim detail tabs (Files/Upload → Findings with bbox viewer → Documents → Fraud → Report → Timeline), then the review queue, then dashboard, settings, mock mode, and tests. After each step, make sure it compiles and runs.
