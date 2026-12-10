# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/). Add every user-visible change under `Unreleased`; the release
workflow publishes the matching section as the GitHub Release notes.

## [Unreleased]

## [0.1.0] - 2026-12-10

### Added
- Tapping a file of a document previews it in the app: images zoom with pinch and double-tap, and PDFs show as scrolling pages with a page counter. The preview has Share and Open with (another app), which is also the way out for a protected or damaged PDF.
- Documents in Papers have a 3-dot menu on their row with Edit, Share file and Delete (with a confirmation).
- Tapping a document (from Papers, the timeline, reminders and deadlines, a service's attachments or the vehicle photo) opens a read-only detail screen with its files (open or share each), its details, and Edit and Delete in the header.
- Share into the app from other apps: PDFs and images become a document (or a vehicle photo), shared text becomes a new expense or reminder, and a backup ZIP opens the import options. You pick the vehicle and confirm in the editor; nothing is saved without you.
- Share a document file with another app (it goes out under the document's name, not an internal one), and share the costs, fuel and service CSV files of a vehicle from the share button in its header (and the costs CSV from the share button in Statistics).
- Share or copy an expense, a fill-up, a reminder or the statistics summary (period, spending, distance, top categories, consumption).
- Share or copy an insurance policy, an ITV inspection or a service record from its row, in the app language and your unit system.
- Fill-ups, expenses, service records, reminders, insurance policies and ITV inspections have a 3-dot menu on their row with Edit, Share, Copy and Delete (with a confirmation), instead of a share button.
- Tapping a fill-up, expense, service record, reminder, insurance policy or ITV inspection opens a read-only detail screen (from lists, the timeline and Home) with Share, Copy, Edit and Delete in its header; Edit is also in the row's 3-dot menu.
- Share or copy a vehicle card (name, plate, VIN, registration, fuel, engine, odometer) from the vehicle screen.
- A document can have several files: add more from the document editor, remove any of them, and open each one. Existing documents keep their file. Backups carry every file, and backups from before still import.
- New app icon: an odometer showing the app's initials, with a monochrome version for themed icons.
- "Garage" visual theme in dark and light, with Barlow and JetBrains Mono fonts bundled for offline use.
- Theme selector (System, Light, Dark); the choice is remembered.
- Bottom navigation with Home, Garage, Service, Statistics and Settings.
- Settings screen with language (System default, English, Español), theme, and an About dialog with the version.
- Spanish translation.
- Garage: add, edit and delete vehicles (type, make, model, version, plate, VIN, dates, purchase price, fuel,
  engine, power, transmission, colour, status, notes). Everything is stored on the device.
- Odometer history per vehicle, with a warning before saving a reading that goes down or does not fit earlier ones.
- Fuel: log fill-ups (litres plus price per litre or total, the other is calculated; full or partial tank; fuel
  type; station). Each fill-up also updates the vehicle's mileage.
- Fuel figures per vehicle: average consumption and fuel cost per km (measured only between full tanks, so partial
  fills are never shown as exact values), spending this month and this year, and the average price per litre.
- The vehicle page now has Overview, Fuel and Mileage tabs.
- Maintenance: log services (category, description, date, odometer, workshop, cost, parts, your own next service
  date or mileage, notes) from the vehicle's new Service tab. A service with an odometer value updates the mileage.
- Maintenance schedules per vehicle: every N months, every N km, or both, whichever comes first. You enter the
  intervals; the app does not suggest any. Each one shows as overdue, due soon, up to date, or not yet logged.
- The Service tab lists what is due across all vehicles, most urgent first; tap an item to log that service.
- Expenses: a new Expenses tab on the vehicle page lists every cost. Fill-ups and services with a cost appear
  automatically; other costs (insurance, tax, ITV, parking, tolls, cleaning, accessories, repairs, other) are added
  by hand, in EUR, USD, GBP or CHF.
- Expense summaries per vehicle: this month and this year (each currency shown separately), this year by category
  with its share, this year by month, and cost per km since the first odometer reading.
- Home dashboard: pick one vehicle or all of them. For a vehicle: its odometer, spending this month and this year,
  average consumption, fuel cost per km, what is coming up and recent activity. For all vehicles: combined spending,
  a card per vehicle, and what is coming up and recent activity across them. Sold and archived vehicles are left out.
- Quick "Add fuel" button on Home (asks which vehicle when there are several).
- Documents: keep PDFs, photos and scans (JPEG, PNG, HEIC) for each vehicle, picked from files or the gallery, or
  taken with the camera. Each has a category, name, issue and expiry dates, issuer, tags and notes. They are stored
  on the phone and open in your viewer app. A warning appears when the same file was already added.
- Vehicle photo: shown at the top of the vehicle page and on its Garage card.
- Invoices can be attached to a service record from the service editor.
- Insurance policies (insurer, number, dates, premium) with a one-tap Renew. The premium appears in the expenses.
- ITV inspections (date, result, next due date from the report, mileage, centre, defects, fee). The app never
  calculates ITV dates. The fee appears in the expenses, and the mileage updates the odometer history.
- Reminders by date, mileage or both, optionally repeating (the next one is created when you mark one done).
- The vehicle page has two new tabs: Papers (insurance, ITV, reminders and documents) and Timeline (everything
  that happened to the vehicle, filtered by kind and year).
- Notifications when a service, insurance, ITV, document or reminder becomes due soon or overdue, once each. They
  can be turned off in Settings. How early "due soon" starts (days and kilometres) is now a setting too.
- The Service tab and Home's "Coming up" include insurance, ITV, document expiry and reminders. Home's "Recent
  activity" shows every kind of event, not only costs.
- Statistics tab: spending and distance for the last 12 months or any year, for one vehicle or all of them.
  Includes cost per km for the period, spending by month and by category, maintenance by type, fuel consumption
  over time, kilometres per month, and a comparison of vehicles. Currencies are never mixed.
- "I didn't log the previous fill-up" option on a fill-up: the consumption across the gap is not measured instead of
  being shown wrong.
- Backup and restore: export everything, including documents, to a ZIP file wherever you choose. Import it back
  with Merge (the later change wins) or Replace.
- CSV export of costs, fill-ups and services for spreadsheets.
- Mileages above 9,999,999 km are refused as typing mistakes, with a clear message, in every form.
- Odometer readings typed by hand can be corrected or deleted: tap one in the vehicle's mileage history.
- A vehicle's purchase price can be in EUR, USD, GBP or CHF, like other costs.
- Units setting (Metric by default, or US): with US, distances are typed and shown in miles, fuel in US gallons, and consumption
  in mpg. Everything is still stored metric, so switching back shows the same values in km and litres.
  Distances are kept to the metre, so miles typed in come back exactly and short stretches show the right
  consumption.
- Electric charging can be logged: picking Electric switches the fill-up to kWh and price per kWh, and its
  consumption is shown in kWh per 100 km (or 100 mi). CNG is logged in kg.
- A plug-in hybrid's charges and fuel fills are measured separately, each with its own average consumption and
  price; fuel cost per km adds them up.
- The fill-up's fuel type follows the vehicle's: a petrol car offers only petrol, an electric car only electric, a
  plug-in hybrid petrol, diesel or electric. Hybrid and plug-in hybrid are no longer offered as fill-up fuels.

### Fixed
- No more black flash when changing the language: the window keeps the app's own theme colour while the screen reloads.
- Fuel cost per km and average price per litre no longer add up fill-ups paid in different currencies.
- The fill-up form no longer offers Electric while asking for litres.

- Statistics for all vehicles: cost per km no longer counts the costs of a vehicle whose distance is unknown.
- Expiring documents in the same category (two warranties, for example) each get their own warning; only a
  document with the same name, or a newer registration, ITV or insurance paper, replaces an older one.
- An ITV inspection logged without a next due date (a failed one) no longer hides the ITV deadline still in force.
- A monthly reminder due on the last day of a month stays on the last day instead of moving to the 28th.
- Services and ITV inspections refuse a cost of zero, and a service's next due date or mileage must come after the
  service itself.
- Restoring a backup whose copy of a document is damaged no longer deletes the good file already on the phone.
- Merging a backup can no longer leave two documents sharing one file, and a document whose file name does not
  match its type is skipped.
- Backups are checked more strictly on import: impossible engine sizes or power, policies that end before they
  start, and a second schedule for the same service are left out.
- Due-soon and overdue notifications now follow data changes (a saved record or an imported backup) within seconds,
  instead of waiting for the next daily check or app start.
- The same due-soon or overdue alert is no longer posted twice when the daily and the start-up checks run together.
- On Android 12 and older, notifications use the language chosen in the app instead of the system language.
- What you typed in an editor, and a file or photo already picked for a document, are no longer lost when Android
  closes the app in the background (for example while the camera or file picker is open).
- A double tap on Save in the mileage dialog no longer adds the same reading twice.
- The Expenses tab's breakdowns and cost per km use the currency spent most, formatted in it, and say so when other
  currencies are left out, instead of silently counting only euros.
- Home's vehicle cards show this month's spending in every currency used, not only the first one.
- Documents attached to a service are marked expired against today's date, not the date of the service.
- Timeline rows that have nothing to open (a purchase on Home, a mileage reading) no longer look tappable.
- Tapping a row or button twice quickly no longer opens the same screen twice.
- Statistics chart labels show the month and a two-digit year in the language's own format ("Jan 05", not "Jan 5").
- The "due soon" settings show the allowed range, and a number outside it is no longer called invalid.

### Changed
- Removing a document file or deleting an odometer reading now asks for confirmation first.
- CSV export of fill-ups: the `litres` and `price_per_litre` columns are now `quantity` and `price_per_unit`, with
  a new `unit` column (`L`, `kWh` or `kg`).
- Prices per litre are stored with six decimals instead of three, so a price per gallon comes back exactly as typed.
