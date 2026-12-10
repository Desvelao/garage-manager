# Backup file format

Settings → Backup and export writes one ZIP file to a place the user picks (Storage Access Framework). The same
file is read back by Import backup.

## Contents

| Entry | What it is |
|---|---|
| `backup.json` | Every row of every table, deleted rows (tombstones) included. Written by `BackupRepository.export`. |
| `documents/<file name>` | Every file of each live document (a document lists them in `files`; the older single-file fields repeat the first one), under the name its row gives (`<id>.<pdf|jpg|png|heic>`). Stored, not compressed again. |

`backup.json` is the `BackupFile` class in `app/src/main/kotlin/app/garage_manager/data/backup/BackupFormat.kt`:
`format` (`"garage-manager-backup"`), `version`, `exportedAt`, then one list per table. Values are plain:
dates are epoch days, instants are epoch milliseconds (UTC), enums are their constant names, and amounts are integers
in minor units (cents) with their currency code.

Everything is metric, whatever unit system the app shows (Settings → Units): every distance (odometers, next-due and
reminder mileages, intervals) is in whole metres, so a value typed in miles comes back exactly, and a fill-up's
`volumeMl` in thousandths of the unit of its `fuelType`. That is mL for liquids (no type counts as a liquid), Wh for
`ELECTRIC` and g for `CNG`. `pricePerUnitMicro` is in millionths of the currency per litre, kWh or kg. Millionths are
fine enough that a price typed per US gallon with three decimals comes back unchanged. (Before the first release this
field was `pricePerLitreMilli`, in thousandths, and distances were whole km; files from then are not read back.)

## Reading a backup (untrusted input)

`BackupRepository.open` treats the file as untrusted:

- It must start with the ZIP signature and hold `backup.json` of at most 64 MB, whatever size the entry claims.
- `format` must match, and `version` must be between 1 and the app's `CURRENT_VERSION`. A newer file is refused with
  "update the app first".
- `clean()` drops any row that could corrupt the database:
  - ids that are not `[A-Za-z0-9_-]{1,64}`, or times more than a day in the future;
  - unknown enum names, impossible dates or mileages, negative amounts, unknown currencies;
  - rows whose vehicle is not in the file;
  - documents with an unsafe file name, an extension that does not match their type, or a malformed hash;
  - engine sizes or power outside a plausible range, and policies that expire before they start;
  - a second live maintenance schedule for the same vehicle and category (the one changed last is kept).

  Links to odometer readings that were dropped are cleared, and text is capped.
- ZIP entry names are never used as paths. Files are looked up by the names of document rows that passed `clean()`.
  A file is kept only if its SHA-256 matches its row. The hash is checked before the file replaces anything, so a
  copy that does not match never overwrites the file already on the device. Without a good copy on the device, the
  document stays without a file and the app shows "File missing".

## Importing

- **Replace**:
  1. The document files are written first.
  2. One transaction deletes every row and inserts the backup.
  3. Files no row refers to are removed.

  If the transaction fails, nothing on the device is lost (only the new files are cleaned up).
- **Merge**: rows are matched by id. A file row wins when its `updated_at` is later than the row on the device. A
  deletion updates `updated_at`, so a deletion beats an older edit. A document's file is restored when its row won
  and the file is missing. A document naming a file that another document on the device uses is left out. When the
  file brings a schedule for a vehicle and category that already has one under another id, the one changed last stays
  and the other is deleted.

## Changing the format

- A new column needs a field with a default in the matching `B…` class, a mapping in both directions, and a check in
  `clean()`. Older files must still read, so never rename or remove a field.
- Bump `CURRENT_VERSION` only when the meaning of existing data changes, and convert older versions when reading.
- Add a case to `app/src/test/kotlin/app/garage_manager/data/BackupTest.kt`.

## CSV exports

Costs, fuel log and service log can also be exported as CSV (RFC 4180, UTF-8 with a byte-order mark, ISO dates,
decimal points, enum names). CSV is for spreadsheets only and cannot be imported. A cell that would start a formula
(`= + - @`) gets a leading apostrophe. Like backups, the CSV is always metric (distances in km, with up to three decimals): the fuel log has `quantity` with a
`unit` column (`L`, `kWh` or `kg`) and `price_per_unit` per that unit.
