# Screenshots

Taken on an Android emulator (1080x2400) with the app in English and metric units, using made-up sample data (two
vehicles: a car and a motorbike). Images are scaled to 600 px wide.

| File | Screen |
|---|---|
| `01-home.png` | Home: spending this month and year, vehicles, what is coming up, recent activity |
| `02-garage.png` | Garage: the vehicle list |
| `03-vehicle.png` | A vehicle: odometer and details (tabs: Overview, Fuel, Service, Expenses, Mileage, and more) |
| `04-fuel.png` | Fuel tab: consumption between full tanks, cost per km, fill-ups |
| `05-service.png` | Service: schedules and reminders, most urgent first |
| `06-statistics.png` | Statistics: spending by month and by category |
| `07-home-dark.png`, `08-fuel-dark.png`, `09-statistics-dark.png` | The same screens in the dark theme |

## Retaking them

1. `make dev`, then install the APK on the emulator: `adb install -r dist/<app>-<version>-<stamp>.apk`.
2. Fill the app with sample data (Settings → Import backup with a hand-made file in the format of
   [`BACKUP.md`](BACKUP.md), or enter it by hand).
3. Capture each screen with `adb exec-out screencap -p > docs/screenshots/<name>.png`.
