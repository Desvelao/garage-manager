# Known limitations and follow-ups

Gaps found while building Phases 0 to 3, kept here so they are decided on rather than forgotten. Each item says
what the gap is, why it matters, and when it should be handled. Remove an item when it is done (and add the
user-visible change to `CHANGELOG.md`).

Deliberate design decisions (where the app does something other than the obvious approach) are listed separately at
the end.

## Open items

### Verification and tooling

| Item | Impact | When |
|---|---|---|
| Device check done (2026-12-04, emulator, Android 15, light and dark, English and Spanish): every Phase 1–3 flow was tried by hand, including vehicles, fill-ups with a missed one, services with an attached PDF, ITV, insurance, reminders (notified, completed, recurring), camera photo, Timeline, Statistics with two vehicles, CSV exports, and backup export, Merge and Replace. The bugs found were fixed (mileage limit, same-day distance, comparison table). Not covered: a real phone, Android 8–12, very large data sets. | Device-specific issues (other camera apps, OEM battery savers) may remain. | Before the first release, on at least one real phone. |
| No Compose UI tests. | User workflows (add vehicle, fuel, service, documents, backup) are not tested end to end. | Phase 7, with an emulator in CI (Gradle managed devices). |
| No signed release build has been produced: the release build is only checked up to R8 shrinking (`make release-check`), because there is no keystore. | A signing or packaging problem would show up only at release time. Backup reading in a minified build is untested on a device. | Before the first release: create the keystore as the README says, run `make release`, and do a backup round trip with the release APK. |
| The project is not a git repository yet; nothing is committed. | No history, no CI runs. | As soon as possible: `git init`, check `git status` for secrets, first commit. |
| The Room schema was reset to version 1 (no migrations) before the first release. A debug build installed before the reset holds a version 4 database, and Room refuses to downgrade it. | Opening the app on such a device crashes until the old build is uninstalled. No released user is affected. | Once: uninstall the old debug build before installing this one. From now on every schema change needs a real migration. |
| The debug APK carries the Room schema JSON (`app/schemas`), because Robolectric migration tests only read the debug variant's assets. The first build after a schema change runs the tests before the new JSON is merged, so `MigrationTest` fails once and passes on the next run. | A few KB in debug builds only; a confusing first failure after a schema change. | Revisit if room-testing offers a file-based helper for Android unit tests. |
| Unit tests set `user.home` to `$HOME` (see `app/build.gradle.kts`), because the Docker container user has no passwd entry and Robolectric needs a writable home. | None; documented workaround. | Remove if the Dockerfile creates a real user. |

### Vehicles and odometer

| Item | Impact | When |
|---|---|---|
| A single odometer reading cannot be edited or deleted (only readings owned by a fill-up, service or inspection change with it). | A typo in a manual reading stays in the history; the user can only add a corrected one. | Polish: edit/delete for MANUAL readings, with the same mileage check. |
| Add/edit forms lose unsaved input if Android kills the app in the background (form state is not in `SavedStateHandle`). A file picked in the document editor is then discarded too (cleaned up at the next start). | Rare, but annoying on long forms. | Phase 7 hardening, or earlier if noticed in use. |
| Power is stored in hp/CV only. | No kW display for users who prefer it. | Settings now has a units choice (Metric / US); add kW to it when wanted. |

### Fuel

| Item | Impact | When |
|---|---|---|
| The CSV export is always metric (km, litres, kWh, kg), whatever the units setting. | A US user's spreadsheet shows km and litres. | When asked for: convert on export, naming the units in the headers. |
| CNG is logged in kg in both unit systems; US pumps sell it per gasoline gallon equivalent (GGE). | A US CNG driver has to convert. | When asked for. |
| The currency is still EUR by default everywhere (field labels say €, the Fuel tab sums EUR only). | A US user sees € until a currency setting exists. | Next: a default-currency setting next to the units one. |
| Schema version 1 was changed in place without a version bump, because the app is unreleased: fill-up prices are in millionths (`price_per_unit_micro`) and every distance column is in metres (`odometer_m`, `next_due_m`, `interval_m`, `due_m`, `repeat_m`). | A debug build installed before this change crashes on start (Room's identity check) until it is uninstalled or its data cleared; older backups do not restore fill-ups. | Once, now. From the first release on, schema changes need a version bump and a migration. |
| Fuel entry uses the system number keyboard, not the custom keypad of design B. | Slightly slower entry than the mock-up suggests. | Optional; decide after trying it on a device. |
| The vehicle's Fuel tab still assumes one currency: its spending sums only EUR amounts, and its average price and cost per km do not separate currencies. (Statistics keep currencies apart.) | Fill-ups paid in another currency are left out of or mixed into the Fuel tab's figures. | When needed: per-currency figures on the Fuel tab, as in Statistics. |

### Maintenance

| Item | Impact | When |
|---|---|---|
| A service record has one category, so an oil-and-filter visit needs two records. | Extra entry work; the visit's total cost is split or put on one record. | Decide: allow several categories per record (schema change), or keep one. |
| Workshop is free text; there is no Workshop entity. | No list of workshops to pick from, no per-workshop history. | Later, if wanted. |
| Urgency order compares days and kilometres on a fixed scale of about 50 km a day. | Order may look odd for vehicles driven very little or very much. | Could use each vehicle's real average daily distance once enough history exists. |

### Documents

| Item | Impact | When |
|---|---|---|
| Invoices can be attached to a service only after it is saved, and only from the service editor. Policies and inspections cannot attach documents from their editors yet (the data model supports it). | Two steps for a new service; policy PDFs are added as plain documents in the Insurance category. | Polish: attach from the policy and inspection editors. |
| Deleting a service keeps its attached documents with the vehicle. | The invoice survives as a vehicle document. This is deliberate (never discard user files) but may surprise. | Keep; revisit with sync. |
| Of the documents with an expiry date, only the one that expires last in each category counts as a deadline. | Two unrelated warranties in the Warranty category: only the later one is reminded. Reminders cover the rest. | If it shows in use: a "remind me" flag per document. |
| HEIC thumbnails need Android 9 or later; on Android 8 a HEIC file shows its type instead. Camera photos on Android 8 may show rotated in thumbnails (no EXIF rotation there). Whether a file opens depends on the viewer apps installed. | Cosmetic, Android 8 only; opening is the viewer app's job. | Low priority. |
| When a document is opened, the viewer app shows the file's internal name (a random id such as `919e25eb-….pdf`), not the document's name. | Cosmetic; the right file opens. | Polish: a FileProvider that reports the document's name as the display name. |
| The in-app preview shows images (pinch and double-tap to zoom) and PDFs (pages fitted to the screen width, no zoom, no text search or selection). A password-protected or damaged PDF, or an unreadable image, cannot be previewed; it offers Open with. Large images are shown downscaled (about 2048 px on the shorter side) and each PDF page is rendered within a fixed pixel budget. | Fine print on a PDF can be hard to read on a small screen; other apps open it with full features. | Open with another app; a PDF zoom if asked for. |
| Files are limited to 50 MB each. There is no image compression. | Large scans use storage as they are. | If storage use becomes a problem. |

### Reminders and notifications

| Item | Impact | When |
|---|---|---|
| Notifications come from a daily background check (WorkManager) and a check at app start. Android decides when the daily check runs (battery optimisation, Doze), so a notification can arrive hours late. Exact alarms are not used. | A reminder due "today" may be notified later in the day. Settings explains this. | Keep unless users need exact times; exact alarms need a special permission. |
| Recurring reminders do not create expenses (for example a yearly tax payment). | The payment is still entered by hand when it is made. | Later: "add expense" from a completed reminder. |

### Expenses and statistics

| Item | Impact | When |
|---|---|---|
| No currency conversion, anywhere. Statistics take the currency with the largest total as their main currency and list the others apart. | Costs in a second currency appear only in the totals, not in the charts. | Deliberate (the app is offline). Conversion would need exchange rates entered by the user. |
| Only four currencies can be chosen (EUR, USD, GBP, CHF). | Other currencies cannot be entered. | When needed: a currency picker over `java.util.Currency`. |
| Distances in Statistics are estimated by interpolating between odometer readings. An insurance premium is counted on the policy's start date, not spread over its period. | Cost per km for a short period can swing with a yearly premium. | Keep; spreading would need a rule per cost kind. |
| The vehicle's Expenses tab still computes cost per km since the first reading, with all costs ever recorded. Statistics give it per period. | The two figures differ; the Expenses tab's figure is the lifetime one. | Keep both, or drop the Expenses tab's figure after trying it. |
| The charts are drawn with Compose Canvas: tap a bar or point to read its value. There is no zoom or scrolling for long periods. | A long period squeezes the bars. Periods are capped at a year (or the last 12 months). | If an "all time" period is added. |
| CSV exports cannot be imported. | CSV is for spreadsheets; backups are the ZIP. | Deliberate. |

### Sharing

| Item | Impact | When |
|---|---|---|
| Shared text is built from the screen's data when Share is tapped, in the app's language and unit system. | The receiver gets plain text, not a link back to the app. | Deliberate. |
| Shared CSV files stay metric, like the saved ones. They are shared per vehicle from its Fuel, Service and Expenses tabs (Statistics shares the costs CSV); Settings only saves all vehicles. They are written to the cache and replaced by the next share. | A US user's spreadsheet shows km and litres; the system may clear the file before the receiving app reads it. | With the CSV unit conversion above. |
| Completed reminders, documents (as text) and the vehicle service history as one text have no share button. A document's files are shared from its detail screen, its preview or its row's menu. | Those need an extra step or are not available. | When asked for. |
| Content shared into the app (documents, text, backups) is held in memory until you choose a vehicle and an editor. | If Android ends the app before you choose, the share is dropped and the other app must share again. | Deliberate: the read permission of shared content does not outlive the app. |
| Shared text only fills the description or title and notes of a new expense or reminder; no amount or date is read from it. | You type the amount and the date. | When asked for. |
| Opening a PDF or an image with the app (not sharing) is not offered; only a backup ZIP can be opened with it. | The app does not appear as a PDF or image viewer. | Deliberate. |
| The backup is never shared through the share sheet. | It holds all the data, so it is saved to a place the user picks. | Deliberate. |

## Backup

| Item | Impact | When |
|---|---|---|
| No automatic or scheduled backup: the user exports by hand. | A phone lost without a recent export loses data. Settings recommends keeping copies elsewhere. | Phase 5 sync covers it for Connected; for Standalone, a reminder to back up could be added. |

### Home dashboard

| Item | Impact | When |
|---|---|---|
| Each vehicle card on the all-vehicles view shows one currency for this month (the largest). | A vehicle with costs in two currencies this month shows only one of them on its card (its own page shows all). | Low priority. |
| The chosen vehicle on Home is remembered while the app is in memory, not after it is closed. | Home opens on "All vehicles" after a restart. | If wanted: store the choice with DataStore like the theme. |

### Dates

| Item | Impact | When |
|---|---|---|
| "Today", "this month" and "this year" are taken when data changes, not on a timer. | If the app stays open across midnight or a month boundary, figures and due states update only at the next change or screen visit. | Low priority; refresh on resume or at midnight if it shows in use. |

## Design decisions

| Topic | What the app does | Why |
|---|---|---|
| Separate `core/`, `feature/`, `data/`, `domain/` Gradle modules. | Two modules: `core` (pure Kotlin: models, rules, use cases, repository interfaces) and `app` (Room, UI, DI), with packages instead of modules. | Same layering and rules with far less build overhead at this size; can be split into modules later without code changes. |
| Vehicle field "Current mileage". | Not stored: the current mileage is always the latest odometer reading. Adding a vehicle records the mileage entered as its first reading. Fill-ups, services and inspections with an odometer value create linked readings. | One source of truth, so the mileage, its history and the progression checks never disagree. |
| Fuel consumption. | Full-to-full method: a value is shown only for a stretch between two full tanks. Partial fills are counted in the next full tank; otherwise they show "waiting for a full tank", never a number. A fill-up marked "previous one not logged" breaks the chain. | Unreliable results must not be presented as exact: not presenting unreliable results as exact. |
| Maintenance intervals. | No default intervals at all: every schedule is entered by the user. | Do not present generic intervals as manufacturer requirements. |
| ITV deadlines. | Never calculated: the next due date is typed from the inspection report. | Do not assume ITV deadlines. |
| Fuel, service, insurance and ITV costs in expenses. | Not entered twice: the expense views include fill-ups, services, insurance premiums and ITV fees automatically; manual expenses are for everything else. | Avoids double counting and double entry. |
| `VehicleImage` entity. | Vehicle photos are documents in the PHOTO category; the newest one is the vehicle's photo. | One file store, one backup path, one sync path later. |
| `TimelineEvent` entity. | The timeline is computed from the records each time (`core/timeline/Timeline.kt`), never stored. | One source of truth: it cannot disagree with the records, and nothing has to be kept in step or synced. |
| Backup: "complete database backup". | A ZIP with every table as versioned JSON plus the document files, imported by Replace or Merge (same approach as the sibling price-tracker app). The SQLite file itself is not copied. | Readable, independent of Room's internal schema, safe to validate as untrusted input, and mergeable. See `docs/BACKUP.md`. |
| Charts. | Drawn with Compose Canvas, no chart library. | Avoid unnecessary dependencies; the charts needed are simple bar and line charts. |
| Room migrations for every schema change. | The schema was reset to version 1 once, before the first release, at the user's request; the Phase 1 migrations were removed. | No installed user data existed; the rule applies from version 1 on. |
| `standalone` and `connected` product flavors with their own application ids and variants such as `standaloneDebug`. | Not built yet: there are no flavors; the one variant is the standalone app, and its id comes from `app.properties`. | Nothing connected exists before the backend and sync (Phases 4 and 5). Adding the flavors then changes the Gradle task and output names the Makefile (`testDebugUnitTest`, `assembleDebug`, `installDebug`, `app/build/outputs/apk/debug/app-debug.apk`) and `release.yml` (`apk/release/`, `bundle/release/`, `mapping/release/`) use: change them in the same step, and decide how `APP_ID` relates to each flavor's id. |
