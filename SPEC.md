# Shift Calendar App — Build Spec

**Version:** 0.4  
**Platform:** Android (Kotlin, Jetpack Compose, Material 3)  
**Distribution:** Sideloaded release-signed APK (no Play Store)  
**Audience:** Build brief for a coding agent. Product-generic: no personal names, employer specifics, or hardcoded calendar names.

### Changelog from v0.3

- **Entry UX (Section 7.3):** Added **Stamp Mode** (auto-advance cursor +1 day on each shift tap) as the primary roster-entry flow, while retaining **tap-based multi-select** (long-press + scattered taps, no drag gesture) for batch edits.
- **Glanceability & Overlay Events (Section 7.2):** Upgraded day cells to bold, high-contrast color-filled shift tiles using a dedicated short code, while displaying truncated titles of read-only non-shift events from user-selected overlay calendars beneath the shift.
- **Domain Model (Section 4):** Enforced strictly **one shift per day**, added **all-day/untimed shift types**, added **Free/Busy availability** (default Free), introduced inline value classes for strict type safety, and ensured type edits only propagate to **today and future** non-overridden shifts.
- **Storage Backend (Section 6):** Replaced direct Google Calendar REST API + OAuth with Android's native **Calendar Provider (`CalendarContract`)** behind pure-Kotlin, pluggable domain interfaces (`ShiftStore`, `CalendarSource`, `ExternalEventSource`). Eliminates Google Cloud setup and 7-day OAuth expiry, and enables full **offline editing** with automatic OS sync.
- **Portability (Section 6.3 & 7.6):** Added a versioned fallback metadata footer in synced event descriptions so fresh installs auto-reconstruct missing shift types, plus JSON export/import via Android Storage Access Framework (SAF).
- **Guardrails & Quality Gates (Section 9):** Locked down multi-module boundaries, modern library stack, banned deprecated APIs, strict Kotlin compiler flags (`-Werror`), Detekt, Compose lint rules, ktlint, and Android Lint (`warningsAsErrors`).

---

## 1. Purpose

A shift-work calendar app engineered for two things above all else:

1. **Instant glanceability:** Opening the app immediately tells you what shift you work on any day via bold, color-coded shift tiles—never buried in dense calendar clutter—while still surfacing read-only non-shift calendar events cleanly underneath.
2. **Fastest possible roster entry:** Entering an entire month of shifts takes seconds via **Stamp Mode** (tap a shift, cursor auto-advances to the next day) or **Multi-Select** (tap scattered dates, apply in one batch).

Shifts are stored in a user-selected calendar on the device via Android's Calendar Provider (`CalendarContract`), so Google Calendar (or any other account synced to Android) handles cloud sync, backup, and sharing. Storage is isolated behind pure-Kotlin interfaces so future backends (Direct Google REST, Microsoft Graph/Outlook, CalDAV/iCloud, local-only) can be added without modifying domain or UI code.

---

## 2. Scope

### In scope (v1)

- **Target shift calendar selection:** Pick any writable calendar synced to Android (e.g., a dedicated "Shifts" Google Calendar) as the read/write shift store.
- **Read-only overlay calendars:** Optionally select one or more additional calendars on the device whose events render subtly on the grid (with truncated event titles) and in full inside the day detail sheet.
- **Reusable shift types:** Full name, grid short code, schedule (timed, including overnight, or all-day/untimed), color, availability (default **Free**, toggleable to **Busy**), and sort order.
- **Strictly one shift per day.**
- **Two fast entry modes:**
  - **Stamp Mode (primary):** Highlighted day cursor + persistent bottom shift palette; tapping a shift applies it immediately and auto-advances the cursor by +1 day (with Skip, Clear & Next, Back, tap-to-jump-cursor, and session undo).
  - **Multi-Select Mode (batch):** Long-press a day to enter, tap arbitrary contiguous or scattered days across months, apply or clear in one batch (no drag-selection gesture).
- **Editing & utilities:** Day detail bottom sheet (change shift, edit instance times/note, clear shift, view read-only overlay events), copy previous month with preview, and undo on all bulk/destructive actions.
- **Full offline viewing and editing** (native to `CalendarContract`; Android's sync adapter pushes changes automatically once connectivity returns).
- **Type portability:** Compact fallback metadata in synced event descriptions for automatic shift-type reconstruction on fresh installs, plus manual JSON export/import in Settings.
- **Strict architecture & pluggability:** Multi-module separation enforcing zero Android or provider leakage into `:core:domain`.

### Out of scope (v1)

- Alarms, notifications, and Do-Not-Disturb automation.
- Home-screen widgets *(explicitly deferred to v1.1; architecture keeps `:core:domain` and `:data` ready for Jetpack Glance)*.
- Pay, hours, overtime, or earnings calculations.
- Team features, invitations, or any custom backend server.
- Other platforms (iOS, web) and other shipped backends (Direct Google REST, Microsoft Graph/Outlook, CalDAV). The domain interfaces are the entire commitment.
- Creating a brand-new Google-synced calendar remotely from inside the app *(not supported reliably via `CalendarContract`; onboarding guides the user to create one in Google Calendar once and refresh)*.
- Play Store distribution.

---

## 3. Design Principles

1. **Glanceability first.** The shift is the visual hero of every day cell. Overlay events are helpful secondary context, never visual competition.
2. **Speed of entry is the product.** Every interaction is measured in taps. No modal confirmation walls on normal stamping.
3. **Hard architectural boundaries.** `:core:domain` is a pure Kotlin JVM module with zero Android imports. Provider quirks (`CalendarContract`, `ContentResolver`, `Cursor`, color palette mapping, UTC all-day math, description tags) never leak above `:data:calendar-provider`.
4. **History is sacred.** Editing a shift type updates **today and future** non-overridden shifts only; past shifts retain their recorded schedule.
5. **Reversible by default.** Every destructive or batch operation offers one-tap undo.
6. **Fail loud at compile time, fail gracefully at runtime.** Strict types, `-Werror`, lint gates, and exhaustive error handling replace runtime surprises.

---

## 4. Module Structure & Clean Lines of Responsibility

The project uses a 4-module Gradle Kotlin DSL layout so architectural rules are enforced by the compiler:

```text
:core:domain              (Pure Kotlin JVM module — ZERO Android dependencies)
:data:local               (Android library — Room DB for ShiftTypes, DataStore settings, JSON export/import)
:data:calendar-provider   (Android library — CalendarContract implementation of ShiftStore, CalendarSource, ExternalEventSource)
:app                      (Android application — Compose UI, ViewModels, Navigation, Hilt root wiring)
```

### Dependency Rules

| Module | Allowed Dependencies | Forbidden |
|---|---|---|
| `:core:domain` | Kotlin stdlib, `kotlinx.coroutines.core`, `java.time` | Android SDK, Hilt Android, Room, DataStore, Compose, JSON libraries |
| `:data:local` | `:core:domain`, Room, DataStore, `kotlinx.serialization`, Hilt | `CalendarContract`, UI/Compose |
| `:data:calendar-provider` | `:core:domain`, Android `CalendarContract`, `kotlinx.serialization`, Hilt | `:data:local`, UI/Compose |
| `:app` | `:core:domain`, `:data:local` (DI binding only), `:data:calendar-provider` (DI binding only), Compose, Hilt | Direct imports of `internal` provider/storage classes or `CalendarContract` |

> **Pluggability Guarantee:** Adding an Outlook (Microsoft Graph) or Apple/CalDAV backend in the future requires adding a new `:data:<provider>` module implementing the three interfaces in Section 5 and swapping a single Hilt `@Binds` module—with zero edits to `:core:domain` or `:app`.

---

## 5. Domain Model & Storage Contracts (`:core:domain`)

All public APIs in `:core:domain` are compiled with `-Xexplicit-api=strict`. Primitive obsession is forbidden: identifiers, colors, short codes, and minutes-of-day use `@JvmInline value class`.

### 5.1 Value Types & Entities

```kotlin
@JvmInline public value class ShiftId(public val value: String)          // stable UUID
@JvmInline public value class ShiftTypeId(public val value: String)      // stable UUID
@JvmInline public value class CalendarId(public val value: String)       // opaque provider-specific calendar ID
@JvmInline public value class ArgbColor(public val value: Int)           // 0xAARRGGBB
@JvmInline public value class MinutesOfDay(public val value: Int) {
    init { require(value in 0..1439) { "MinutesOfDay must be 0..1439, got $value" } }
}
@JvmInline public value class ShortCode(public val value: String) {
    init {
        val trimmed = value.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 6) {
            "ShortCode must be 1..6 characters"
        }
    }
}

public enum class ShiftAvailability {
    FREE,   // default (transparent)
    BUSY,   // opaque
}

public sealed interface ShiftSchedule {
    public data object AllDay : ShiftSchedule

    public data class Timed(
        public val start: MinutesOfDay,
        public val end: MinutesOfDay,
    ) : ShiftSchedule {
        public val crossesMidnight: Boolean get() = end.value <= start.value
    }
}

public data class ShiftType(
    public val id: ShiftTypeId,
    public val name: String,                     // e.g., "Day Shift", "Vacation"
    public val shortCode: ShortCode,             // e.g., "DAY", "N", "VAC" (grid display)
    public val defaultSchedule: ShiftSchedule,
    public val color: ArgbColor,
    public val availability: ShiftAvailability = ShiftAvailability.FREE,
    public val sortOrder: Int,
)

/**
 * Compact fallback snapshot embedded in synced calendar metadata so a fresh install
 * can reconstruct a ShiftType if it does not yet exist in local storage.
 */
public data class ShiftTypeSnapshot(
    public val id: ShiftTypeId,
    public val name: String,
    public val shortCode: ShortCode,
    public val color: ArgbColor,
    public val availability: ShiftAvailability,
)

/**
 * Strictly at most one ShiftAssignment exists per LocalDate.
 * Stores its own concrete schedule so historical shifts remain immutable when a ShiftType is edited later.
 */
public data class ShiftAssignment(
    public val id: ShiftId,
    public val date: LocalDate,                  // local date the shift STARTS on
    public val typeId: ShiftTypeId,
    public val schedule: ShiftSchedule,          // concrete schedule for this instance
    public val hasCustomSchedule: Boolean = false,
    public val availability: ShiftAvailability,
    public val note: String? = null,
    public val typeSnapshot: ShiftTypeSnapshot? = null,
)

/** Read-only descriptor of an available calendar in the active provider. */
public data class CalendarDescriptor(
    public val id: CalendarId,
    public val displayName: String,
    public val accountLabel: String,             // e.g., email or provider account name
    public val color: ArgbColor,
    public val isWritable: Boolean,
)

/** Read-only non-shift event from an overlay calendar. Never mutated by the app. */
public data class ExternalCalendarEvent(
    public val providerEventId: String,
    public val calendarId: CalendarId,
    public val title: String,
    public val startDate: LocalDate,
    public val endDateInclusive: LocalDate,
    public val startTime: LocalTime?,            // null when all-day
    public val endTime: LocalTime?,              // null when all-day
    public val isAllDay: Boolean,
    public val calendarColor: ArgbColor,
)

public sealed interface StoreError {
    public data object PermissionDenied : StoreError
    public data object TargetCalendarMissing : StoreError
    public data class ProviderFailure(public val message: String, public val cause: Throwable? = null) : StoreError
}

public sealed interface StoreResult<out T> {
    public data class Success<T>(public val value: T) : StoreResult<T>
    public data class Failure(public val error: StoreError) : StoreResult<Nothing>
}
```

### 5.2 Domain Business Rules

1. **One shift per day:** Every date `LocalDate` holds `0` or `1` `ShiftAssignment`. Upserting a shift on a date that already has a shift replaces that day's shift (preserving or replacing the `ShiftId` atomically within the store so no duplicates can ever exist).
2. **Concrete instance schedule:** When assigning a `ShiftType` to a date, `assignment.schedule = type.defaultSchedule`, `hasCustomSchedule = false`, `availability = type.availability`, and `typeSnapshot` is populated from the `ShiftType`.
3. **Editing a `ShiftType` (future-only propagation):**
   - Updating a `ShiftType` persists the updated type locally.
   - A domain use case (`UpdateShiftTypeUseCase`) queries `ShiftStore` for assignments with `date >= today` and `typeId == editedType.id`.
   - For those future assignments:
     - Always update `availability`, `typeSnapshot`, and calendar event display fields (name/color).
     - Update `schedule = editedType.defaultSchedule` **only if** `hasCustomSchedule == false`.
   - Assignments with `date < today` are **never modified** in `ShiftStore`.
4. **Deleting a `ShiftType`:** Blocked in the domain layer and UI if any existing shift assignment (past or future within the queried store) still references `typeId`, with a plain explanation. No silent cascades.
5. **Auto-reconstructing missing `ShiftType`s:** A domain coordinator (`ReconcileShiftTypesUseCase`) observes assignments from `ShiftStore`. If an assignment references a `typeId` missing from `ShiftTypeRepository` and carries a `typeSnapshot`, the domain automatically creates the missing `ShiftType` locally (using `typeSnapshot` + `assignment.schedule` as its `defaultSchedule`) so fresh installs and second devices render immediately with zero orphaned shifts.
6. **Overnight calculation:** For `ShiftSchedule.Timed(start, end)` where `crossesMidnight == true`, the end instant falls on `date.plusDays(1)` at `end` in the active `ZoneId` (DST-safe via `ZonedDateTime.of(date, localTime, zoneId)`).

### 5.3 Storage & Provider Contracts

```kotlin
/** Read/write store for shifts on the active target calendar. */
public interface ShiftStore {
    public fun observeRange(
        calendarId: CalendarId,
        from: LocalDate,
        to: LocalDate,
    ): Flow<StoreResult>>

    public suspend fun getAssignmentsFrom(
        calendarId: CalendarId,
        fromInclusive: LocalDate,
    ): StoreResult<List<ShiftAssignment>>

    public suspend fun getNextUpcomingShift(
        calendarId: CalendarId,
        after: Instant,
        zoneId: ZoneId,
    ): StoreResult<ShiftAssignment?>

    public suspend fun upsert(
        calendarId: CalendarId,
        assignment: ShiftAssignment,
        eventTitle: String,
    ): StoreResult<Unit>

    /** Batch write: creates or updates all assignments in a single provider batch where supported. */
    public suspend fun upsertAll(
        calendarId: CalendarId,
        items: List<ShiftWriteRequest>,
    ): StoreResult<Unit>

    public suspend fun deleteByIds(
        calendarId: CalendarId,
        ids: List<ShiftId>,
    ): StoreResult<Unit>
}

public data class ShiftWriteRequest(
    public val assignment: ShiftAssignment,
    public val eventTitle: String,
)

/** Lists available calendars from the active provider. */
public interface CalendarSource {
    public suspend fun listCalendars(): StoreResult<List<CalendarDescriptor>>
}

/** Read-only source for non-shift overlay events from other user-selected calendars. */
public interface ExternalEventSource {
    public fun observeEvents(
        calendarIds: Set<CalendarId>,
        from: LocalDate,
        to: LocalDate,
    ): Flow<StoreResult>>>
}

/** Local persistence for ShiftType definitions and JSON backup. */
public interface ShiftTypeRepository {
    public fun observeTypes(): Flow<List<ShiftType>>
    public suspend fun getById(id: ShiftTypeId): ShiftType?
    public suspend fun upsert(type: ShiftType)
    public suspend fun upsertAll(types: List<ShiftType>)
    public suspend fun delete(id: ShiftTypeId)
    public suspend fun exportToJson(): String
    public suspend fun importFromJson(json: String): ImportSummary
}
```

> **Line-of-Responsibility Check:** Notice that `ShiftStore` has no knowledge of `ShiftTypeRepository` or Room, `ExternalEventSource` has no write methods, and `:app` never imports `CalendarContract`.

---

## 6. Android Calendar Provider Backend (`:data:calendar-provider`)

All implementation classes in this module are `internal` except the Hilt DI module binding them to `:core:domain` interfaces.

### 6.1 Permissions & Calendar Linking

- Requires runtime permissions `Manifest.permission.READ_CALENDAR` and `Manifest.permission.WRITE_CALENDAR`.
- `CalendarSource.listCalendars()` queries `CalendarContract.Calendars.CONTENT_URI` and marks calendars writable when `CALENDAR_ACCESS_LEVEL >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR`.
- Because `CalendarContract` does not support creating new remote Google Calendars from third-party apps, the onboarding screen lets the user pick an existing writable calendar and includes concise guidance: *"Tip: Create a dedicated 'Shifts' calendar in Google Calendar first so shifts stay neatly separated,"* plus a **Refresh list** button.
- Selected `targetCalendarId` and `overlayCalendarIds: Set<CalendarId>` persist in `:data:local` DataStore.

### 6.2 Event Mapping & Android Pitfalls (Mandatory Rules)

1. **NEVER write to `CalendarContract.ExtendedProperties`.** Android restricts `ExtendedProperties` writes to sync adapters and Google's sync adapter strips unrecognized third-party properties.
2. **Metadata encoding in `Events.DESCRIPTION`:**
   - User-visible note (if any) appears first.
   - App metadata is appended after a fixed sentinel delimiter as compact versioned JSON:
     ```text
     Optional user note here
     ---
     [shiftcal:v1 {"uid":"...","tid":"...","code":"DAY","name":"Day Shift","color":-14776091,"cust":false,"avail":"FREE"}]
     ```
   - Parser strips the sentinel block cleanly when reading `assignment.note` and ignores any calendar event lacking a valid `[shiftcal:v1 ...]` marker (**foreign events are never treated as shifts and never modified**).
3. **All-Day Event UTC Rule (critical Android requirement):**
   - For `ShiftSchedule.AllDay`:
     - `ALL_DAY = 1`
     - `EVENT_TIMEZONE = "UTC"`
     - `DTSTART = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()`
     - `DTEND = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()`
4. **Timed Event Rule:**
   - For `ShiftSchedule.Timed(start, end)`:
     - `ALL_DAY = 0`
     - `EVENT_TIMEZONE = zoneId.id`
     - `DTSTART = ZonedDateTime.of(date, startLocalTime, zoneId).toInstant().toEpochMilli()`
     - `endDate = if (schedule.crossesMidnight) date.plusDays(1) else date`
     - `DTEND = ZonedDateTime.of(endDate, endLocalTime, zoneId).toInstant().toEpochMilli()`
5. **Availability mapping:**
   - `ShiftAvailability.FREE` → `Events.AVAILABILITY_FREE`
   - `ShiftAvailability.BUSY` → `Events.AVAILABILITY_BUSY`
6. **Color mapping:**
   - Query `CalendarContract.Colors` (`COLOR_TYPE == TYPE_EVENT`) for the target calendar's `ACCOUNT_NAME` / `ACCOUNT_TYPE`.
   - Map `ShiftType.color` to the perceptually nearest available `COLOR_KEY` (RGB Euclidean/weighted distance) and set `Events.EVENT_COLOR_KEY`. Exact ARGB color is preserved in `ShiftType` and the metadata tag for in-app rendering.
7. **Batching & Atomicity:**
   - `upsertAll` and `deleteByIds` MUST use `ContentResolver.applyBatch(CalendarContract.AUTHORITY, operations)` (chunked at ≤100 ops per batch to respect Binder transaction limits).
   - Always filter queries with `Events.DELETED + " = 0"`.
   - Upsert checks existing shift events by `uid` (and by target `date` to enforce one-shift-per-day) and performs an update or clean replace without leaving duplicate events.
8. **Live Observation & Offline Support:**
   - `observeRange` and `ExternalEventSource.observeEvents` use `callbackFlow` backed by a `ContentObserver` registered on `CalendarContract.Events.CONTENT_URI` (debounced by 150ms) emitting on `Dispatchers.IO`.
   - For `ExternalEventSource`, query `CalendarContract.Instances` (which automatically expands recurring events!) for `overlayCalendarIds`, excluding events belonging to `targetCalendarId` that carry the `[shiftcal:v1 ...]` tag.
   - Multi-day external events are expanded onto each `LocalDate` they span within `[from, to]`.
   - All writes go directly to Android's local Calendar Storage DB—**offline editing works immediately** and Android syncs changes to Google Calendar automatically when online.

---

## 7. UX Specification (`:app`)

### 7.1 First Run / Onboarding

1. **Calendar Permission:** Plain-language rationale explaining why Calendar read/write access is required, with Grant button (and Open App Settings fallback if denied).
2. **Pick Shift Calendar:** List of writable calendars grouped by account, plus a Refresh button and brief tip to create a dedicated "Shifts" calendar in Google Calendar if desired.
3. **Optional Overlay Calendars:** Quick multi-check step (skippable) to choose which other calendars' events should appear subtly on the grid.
4. **Starter Shift Types:** Pre-populated editable starter templates (e.g., `Day (DAY, 07:00–19:00)`, `Night (N, 19:00–07:00)`, `Off (OFF, All Day)`)—user can customize, delete, or add more, then tap **Start**.
5. Land on the current month grid.

### 7.2 Home Screen: Glanceable Month Grid

- **Top App Bar:**
  - Month & Year label (tap to jump to current month if away from today, or dedicated **Today** icon button).
  - Prominent **Stamp** toggle pill button (enters/exits Stamp Mode).
  - Navigation icons/overflow for **Shift Types**, **Copy Previous Month**, and **Settings**.
- **Next Upcoming Shift Banner:**
  - Compact single-row card directly above the calendar grid showing color indicator, shift full name, date, start–end time (or "All day"), and relative label (e.g., `"Tomorrow · 07:00–19:00"` or `"In 3 days"`). Tapping jumps the grid to that month and opens that day's sheet.
- **Month Grid (`kizitonwose` `HorizontalCalendar`):**
  - Horizontal swipe paging between months; must stay smooth within a single frame budget on mid-range devices.
  - **Day Cell Anatomy (strict visual hierarchy):**
    1. **Header strip:** Day number (top-left; today highlighted with a crisp colored circle/ring), tiny overnight badge (`☾` or `+1`) and note dot (top-right, only when applicable).
    2. **Hero Shift Tile (~55–65% of cell visual weight):** Large, rounded, solid color-filled block displaying `shortCode` (e.g., `DAY`, `N`, `OFF`) in bold, automatically contrast-adjusted text (black or white computed via WCAG relative luminance of `color`). Unassigned days show clean empty space so days off stand out immediately.
    3. **Overlay Events Strip (bottom of cell):** Up to **2 compact, low-contrast single-line truncated titles** of read-only non-shift events from enabled overlay calendars, each prefixed with a 2dp vertical bar in its calendar's color (e.g., `| Dentist`). If more than 2 exist, the 2nd line shows `+N more`. Never overlaps or shrinks the Shift Tile below legible size.

### 7.3 Fast Shift Entry (Two Complementary Modes)

#### Mode A: Stamp Mode (Primary — MyDuty-style Auto-Advance)

- **Enter:** Tap the **Stamp** button in the top bar.
- **Active Cursor:** A distinct high-contrast border highlights the active day cell (defaults to today if visible in the current month, otherwise the 1st of the visible month).
- **Jump Cursor:** Tapping any day cell moves the cursor directly to that day without exiting Stamp Mode.
- **Docked Bottom Palette:**
  - Action strip: **Back (`←`)**, **Clear & Next**, **Skip (`→`)**, **Undo** (for actions in the current stamp session), and **Done**.
  - Grid/wrap of large, thumb-friendly colored shift buttons showing `shortCode` + compact time (e.g., `DAY` / `07-19` or `All day`).
- **Auto-Advance Loop:**
  - Tapping a shift type writes/replaces the shift on the cursor day immediately (no confirmation prompt) and advances the cursor to `cursorDate.plusDays(1)`.
  - If `cursorDate` crosses into the next month, the calendar automatically animates/pages to that next month.
  - Tapping **Clear & Next** removes any shift on the cursor day and advances `+1` day.
  - Tapping **Skip** leaves the cursor day untouched and advances `+1` day.
  - Tapping **Undo** reverts the last stamp/clear and steps the cursor back to that day.

#### Mode B: Multi-Select Mode (Scattered Batch Editing)

- **Enter:** Long-press any day cell while in View Mode.
- **Selection Model:** A set of arbitrary individual `LocalDate`s (`ImmutableSet<LocalDate>`), **not** a range.
  - Each tap toggles one day in or out of the selection (contiguous or scattered).
  - **No drag-to-select gesture exists anywhere in the app.**
  - Selection survives month swiping/paging.
- **Selection Bar & Bottom Palette:**
  - Top contextual bar displays selected day count, **Clear selection**, and **Done**.
  - Bottom bar shows the shift-type palette plus a **Clear shifts** button.
  - Tapping a shift type applies it to all selected days in one `upsertAll` batch call, clears selection, and exits Multi-Select Mode.
  - If any selected days already have shifts, an inline prompt asks **once**: *"Replace existing shifts on N of these days?"*
  - Applying or clearing displays a Snackbar with **Undo** that restores the exact snapshotted pre-operation state.

### 7.4 Day Detail Bottom Sheet & Copy Previous Month

- **Day Detail Sheet** (tap any day in View Mode):
  - **Shift Section:** Shows assigned shift (full name, schedule, overnight tag, Free/Busy badge, note) or "No shift assigned."
    - Quick horizontal row of shift-type chips to assign or switch type in 1 tap.
    - **Edit instance:** Adjust start/end time or toggle all-day (sets `hasCustomSchedule = true`), edit note, or toggle Free/Busy for this instance.
    - **Clear shift** button (with Undo snackbar).
  - **Other Events Section:** Read-only list of overlay events on that date showing calendar color dot, time range (or "All day"), and full event title.
- **Copy Previous Month:**
  - Month menu action maps previous month's shifts by day-of-month into the currently viewed month (skipping non-existent dates such as Feb 29–31).
  - Opens a preview mode highlighting dates to be written and any existing shifts that would be overwritten; user can tap dates to exclude before tapping **Apply**.
  - Full **Undo** via snackbar restores exact prior month state.

### 7.5 Shift Types Screen

- Reorderable list of shift types with color swatch, `shortCode`, full name, schedule summary, and Free/Busy indicator.
- Add / Edit dialog or screen:
  - Full name (required)
  - Short code (1–6 chars, required; auto-suggested from name)
  - Schedule toggle: **Timed** (start & end time pickers; automatically displays "+1 day" indicator when `end <= start`) vs **All Day**
  - Color picker (curated high-contrast swatch palette + custom color option; live preview of tile contrast)
  - Calendar availability toggle: **Free** (default) / **Busy**
- Editing a type shows a concise inline note: *"Changes apply to today and future shifts. Past shifts stay unchanged."*
- Deleting a type with existing shifts is blocked with an explanation.

### 7.6 Settings Screen

- **Shift Calendar:** Displays active target calendar name + account; tap to switch.
- **Overlay Calendars:** Multi-select checklist of other device calendars to show read-only on the grid and day sheet.
- **Week Start Day:** System default, Sunday, or Monday.
- **Backup & Restore Shift Types:**
  - **Export Shift Types (JSON)** via SAF (`ActivityResultContracts.CreateDocument("application/json")`).
  - **Import Shift Types (JSON)** via SAF (`ActivityResultContracts.OpenDocument`) with schema version validation and non-destructive merge (matches by `ShiftTypeId` or adds new types).
- **Storage Provider Info:** Read-only row displaying active provider (`Android Calendar Provider`), reflecting the DI binding.

---

## 8. Error & Edge States

- **Calendar permission revoked:** App renders a clean permission-recovery state with rationale and one-tap button to re-request or open Android App Settings. Never crashes.
- **Target calendar deleted externally:** `ShiftStore` returns `StoreError.TargetCalendarMissing`. App displays a clear prompt explaining the calendar was removed externally and routes the user to pick another calendar.
- **Foreign events on the shift calendar:** Any event on the target calendar without the `[shiftcal:v1 ...]` metadata marker is invisible to `ShiftStore` and never modified or deleted. (If the user also enables that calendar as an overlay—or optionally by default—foreign events can be displayed read-only via `ExternalEventSource` without ever being editable as shifts.)
- **Reinstall / second device with unknown `ShiftTypeId`:** Reconstructed automatically via `typeSnapshot` in the event's metadata footer; if a legacy/corrupted tag lacks a snapshot, render a neutral fallback tile (`?`) that the user can reassign.
- **DST transitions:** Overnight shifts crossing spring-forward or fall-back nights use `ZonedDateTime.of(date, localTime, zoneId)` so wall-clock start/end times remain accurate.
- **Empty states:** Clear, single-action prompts when no shift types exist or no writable calendars are found on the device.

---

## 9. Technical Stack, Guardrails & Strict Quality Gates

The coding agent MUST adhere to the following exact stack and static-analysis rules.

### 9.1 Locked Stack & Versions

- **Build system:** Gradle Kotlin DSL (`.kts`) with centralized version catalog (`gradle/libs.versions.toml`). No Groovy `.gradle` files.
- **SDK levels:** `minSdk = 26` (native `java.time` without desugaring), `compileSdk = 35` (or latest stable), `targetSdk = 35` (or latest stable).
- **Language:** Kotlin 2.1+ with Kotlin Compose Compiler Gradle plugin (`org.jetbrains.kotlin.plugin.compose`).
- **Annotation processing:** **KSP exclusively** (`com.google.devtools.ksp`). **No `kapt`.**
- **UI:** Jetpack Compose BOM + Material 3 + `androidx.navigation:navigation-compose` (type-safe Kotlin Serialization routes) + `com.kizitonwose.calendar:compose` + `kotlinx.collections.immutable`.
- **DI:** Dagger Hilt (`hilt-android`, `hilt-navigation-compose`) via KSP.
- **Local storage:** Room (via KSP) for `ShiftType`s, Jetpack DataStore Preferences for settings, `kotlinx.serialization-json` for metadata tags and JSON backup.
- **Concurrency:** Kotlin Coroutines & `Flow` / `StateFlow` only.
- **Testing:** JUnit 5 (or JUnit 4 where required by Robolectric/AndroidX), `kotlinx-coroutines-test`, `app.cash.turbine:turbine`, Google Truth, Robolectric (for `CalendarContract` mapper/provider tests), and Compose UI Testing (`ui-test-junit4`).

### 9.2 Explicitly Banned APIs & Patterns

The coding agent MUST NOT introduce any of the following:

- `GoogleSignIn`, `PlayServicesAuth`, Google Calendar REST client libraries, or embedded API keys.
- Writes to `CalendarContract.ExtendedProperties`.
- `java.util.Date`, `java.util.Calendar`, or `SimpleDateFormat` (use `java.time` exclusively).
- `LiveData`, `AsyncTask`, `Handler`, or `GlobalScope`.
- `runBlocking` in production source sets.
- Non-null assertion operator (`!!`) in production source sets.
- `kapt` plugins.
- Drag/swipe-to-select pointer handlers on the calendar grid.
- Raw `String` or `Int` parameters in `:core:domain` where a value class exists (`ShiftId`, `ShiftTypeId`, `CalendarId`, `ArgbColor`, `ShortCode`, `MinutesOfDay`).

### 9.3 Strict Compiler, Lint & Static Analysis Configuration

All checks MUST pass with **zero warnings and zero issues** before any milestone is marked complete:

1. **Kotlin Compiler (`allprojects`):**
   - `allWarningsAsErrors = true` (`-Werror`).
   - `freeCompilerArgs += listOf("-Xjsr305=strict")`.
   - On `:core:domain`: `explicitApi()` enabled.
2. **Detekt (`io.gitlab.arturbosch.detekt` + `io.nlopez.compose.rules:detekt`):**
   - `maxIssues = 0`, `buildUponDefaultConfig = true`.
   - Enforce: `UnsafeCallOnNullableType`, `SwallowedException`, `TooGenericExceptionCaught`, `MagicNumber` (production code), `CyclomaticComplexMethod`, `LongMethod`, `UnusedPrivateMember`, `ForbiddenImport` (banning `java.util.Date`, `java.util.Calendar`, `android.util.Log` in domain, `CalendarContract` outside `:data:calendar-provider`), plus full Compose ruleset (`ModifierMissing`, `MutableParams`, `UnstableCollections`, `RememberMissing`).
3. **ktlint (via Spotless or `org.jlleitschuh.gradle.ktlint`):**
   - Enforces consistent Kotlin formatting; `./gradlew ktlintCheck` (or `spotlessCheck`) must pass cleanly.
4. **Android Lint (all Android modules):**
   ```kotlin
   lint {
       warningsAsErrors = true
       abortOnError = true
       checkDependencies = true
       checkReleaseBuilds = true
   }
   ```
5. **Compose Stability:**
   - All UI state classes exposed to Composables MUST be immutable (`@Immutable` data classes using `ImmutableList` / `ImmutableMap` / `ImmutableSet`).
6. **Single Verification Gate Command:**
   - Configure a root Gradle task `./gradlew verifyAll` that runs:
     - `ktlintCheck` (or `spotlessCheck`)
     - `detekt`
     - `lintDebug`
     - `testDebugUnitTest` (all modules including `:core:domain:test`)

---

## 10. Acceptance Criteria

1. **Glanceability:** Day cells display bold, color-filled shift tiles with high-contrast `shortCode` text; days off are immediately distinguishable; selected overlay calendars render compact, muted truncated event titles underneath without crowding the shift tile.
2. **Stamp Mode (auto-advance):** Entering Stamp Mode highlights a cursor day; tapping a shift applies it immediately and advances the cursor +1 day (crossing month boundaries automatically); Skip, Clear & Next, Back, tap-to-reposition, and session Undo all work smoothly. A full 30-day roster can be entered in under 30 seconds.
3. **Multi-Select Mode:** Long-pressing a day enters multi-select; tapping five scattered, non-contiguous dates across two months selects all five; one palette tap applies a shift to all five in a single batch; existing shifts trigger a single inline confirmation; no drag-to-select gesture exists anywhere.
4. **One shift per day & All-day types:** Applying a shift to an already-assigned day replaces it cleanly (never duplicates). Both timed (including overnight) and all-day shift types work end-to-end and appear accurately in Google Calendar.
5. **History preservation:** Editing a `ShiftType`'s times updates today and future non-overridden shifts only; past shifts retain their historical times; manually overridden future instances are untouched.
6. **Availability & clean sync:** Shifts default to **Free** in Google Calendar unless toggled to **Busy** on the shift type or instance. Foreign events on the shift calendar are never shown as shifts and never modified.
7. **Offline editing:** Turning on Airplane Mode allows viewing, stamping, editing, and clearing shifts immediately; turning Airplane Mode off lets Android sync all changes to Google Calendar without duplicates.
8. **Portability:** Exporting/importing shift types via JSON round-trips cleanly. Installing the app fresh against a pre-populated shift calendar automatically reconstructs missing `ShiftType`s from event metadata footers.
9. **Undo:** Batch apply, batch clear, single clear, Stamp Mode actions, and copy-previous-month all restore exact prior state on Undo.
10. **Quality gate:** `./gradlew verifyAll` passes with zero errors and zero warnings; release-signed APK installs cleanly on a physical Android device and passes the end-to-end checklist.

---

## 11. Implementation Order

Milestones are strictly sequential. Do not start milestone `N+1` until all checks for milestone `N` and `./gradlew verifyAll` pass.

### M1 — Multi-Module Scaffold, Quality Gates & Domain

- Create 4-module Gradle Kotlin DSL project (`:core:domain`, `:data:local`, `:data:calendar-provider`, `:app`) with `libs.versions.toml`.
- Configure `-Werror`, `explicitApi()` on `:core:domain`, Detekt + Compose rules, ktlint/Spotless, Android Lint (`warningsAsErrors = true`), and root `verifyAll` task.
- Implement `:core:domain` value classes, entities, use cases (`AssignShiftsUseCase`, `UpdateShiftTypeUseCase`, `DeleteShiftTypeUseCase`, `CopyPreviousMonthUseCase`, `ReconcileShiftTypesUseCase`), and storage contracts.
- Implement `FakeShiftStore`, `FakeCalendarSource`, and `FakeExternalEventSource` (for tests and M2 development).
- **Checks:** Unit tests cover overnight math, DST boundaries, one-shift-per-day replacement, future-only type updates, delete blocking, and missing-type reconstruction; `./gradlew verifyAll` passes.

### M2 — Local Storage (`:data:local`) & Full UX (`:app`) on Fakes

- Implement Room DB for `ShiftType`, DataStore for settings (target calendar, overlay calendars, week start), and versioned JSON export/import serializer.
- Build Compose UI against domain interfaces (bound to fakes):
  - Month grid (`kizitonwose`) with high-contrast color-filled shift tiles, overnight/note markers, and muted truncated overlay event titles.
  - Next upcoming shift header.
  - **Stamp Mode** (auto-advance cursor, docked palette, Back/Skip/Clear & Next/Undo, cross-month auto-advance).
  - **Multi-Select Mode** (long-press + arbitrary scattered taps across months, single batch apply/clear, inline replace confirmation, Undo).
  - Day Detail Bottom Sheet (shift edit/override/clear + read-only overlay events list).
  - Copy previous month with interactive preview + Undo.
  - Shift Types screen (CRUD, timed vs all-day, Free/Busy toggle, contrast preview, delete protection).
- **Checks:** Compose UI tests verify Stamp Mode auto-advance, scattered multi-select across months, no drag gesture, day detail sheet, and Undo; `./gradlew verifyAll` passes.

### M3 — Android Calendar Provider Backend (`:data:calendar-provider`)

- Implement internal `ShiftMetadataCodec` (`[shiftcal:v1 ...]` description footer parser/serializer, preserving user notes cleanly).
- Implement `CalendarColorMatcher` (mapping `ArgbColor` to nearest `CalendarContract.Colors` entry).
- Implement `AndroidCalendarSource`, `AndroidExternalEventSource` (using `CalendarContract.Instances` + `ContentObserver`), and `AndroidCalendarProviderShiftStore` (UTC all-day handling, DST-safe timed events, `AVAILABILITY_FREE`/`BUSY`, `applyBatch` chunking, `DELETED = 0` filtering, foreign-event isolation).
- Add Hilt `@Binds` module wiring `:data:calendar-provider` into `:app` (zero UI changes).
- Build onboarding flow (calendar runtime permissions, target calendar picker with refresh/tip, overlay calendar picker, starter shift types).
- **Checks:** Robolectric unit tests verify metadata round-trip, note preservation, UTC all-day timestamps, overnight timestamps, Free/Busy mapping, and foreign event exclusion; on-device verification confirms changes appear in Google Calendar and offline edits sync cleanly when reconnected; `./gradlew verifyAll` passes.

### M4 — Settings, Error States & Polish

- Implement Settings screen (switch shift calendar, manage overlay calendars, week start day, SAF JSON export/import, active provider display).
- Exercise and verify all Section 8 error states on device (revoked permission, deleted target calendar, fresh-install shift-type auto-reconstruction, empty states).
- Profile month scrolling, Stamp Mode tap latency, and recomposition counts with Compose compiler metrics; eliminate unnecessary recompositions.
- **Checks:** Full error-state and performance checklist passes; `./gradlew verifyAll` passes.

### M5 — Release APK Packaging

- Configure release build type with R8 minification/shrinking, proper ProGuard rules (keeping `kotlinx.serialization` models and Hilt/Room generated classes), and dedicated release signing keystore (stored securely outside version control).
- Build release APK (`./gradlew assembleRelease`), sideload onto target Android device, and run the complete Section 10 acceptance checklist with no debugger attached.
- **Checks:** All 10 acceptance criteria pass on the installed release APK.