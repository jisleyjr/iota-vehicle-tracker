# Screenshots

These images are rendered from the app's Compose UI by Roborazzi and Robolectric (`app/src/test/java/com/example/AppScreenshotTest.kt`) on a Pixel 8 configuration. The copies in this folder are what the project README displays. The same PNGs under `app/src/test/screenshots/` are the comparison goldens.

The populated screens use two vehicles stored through Room: a 2021 Toyota Camry (`CAM4219`) with fill-ups and service records, and a 2018 Subaru Outback (`8FKR392`) with none. The efficiency dashboard starts collapsed, showing average MPG and last-oil-change miles in the same large-number style (or an em dash when none is logged). A long press on that efficiency block opens the MPG chart; tire sets are full-width rows under the cost tiles. Every garage card has an overflow menu with Hide or Show Payments tab and Delete vehicle. Delete asks for confirmation before removing the vehicle and its logs. Each fuel log and each service record has an Edit button that opens the saved row in its form. Delete on that form asks for confirmation before removing the row. The Fuel Logs header has a CSV menu for import and export. The top bar has a settings button that opens Admin, where Backup & Restore can export a full-garage JSON file or replace the device data from one. Service Logs keeps its title on the same row as an All types menu. Each record is the same height as a fill-up, with a green type chip and a single detail line that leads with the description. Dialog screenshots type into the real form fields, except the edit forms, which are prefilled. The date on a new fill-up or maintenance form is 11/13/2026 because the screenshot test passes that timestamp; the app defaults to the current time. An edited record keeps the date that was saved.

## Regenerate

```bash
./gradlew :app:recordRoborazziDebug
cp app/src/test/screenshots/*.png docs/screenshots/
```

`recordRoborazziDebug` runs the screenshot tests in record mode and overwrites `app/src/test/screenshots/`. Copy those PNGs here afterward. `./gradlew testDebugUnitTest` compares the tests against `app/src/test/screenshots/` and does not update the images.

## Images

| File | What it shows |
| --- | --- |
| `empty-garage.png` | Garage with no vehicles: the add-vehicle card and the empty-state prompt. |
| `delete-vehicle-confirm.png` | Confirmation before deleting the 2018 Subaru Outback and all of its logs. |
| `garage-fill-ups.png` | Both vehicles, the Camry efficiency row collapsed to average MPG and 2399 miles since the last oil change, and the gas fill-up list. Each fill-up has an Edit button. The Fuel Logs header has a CSV menu. The top bar has a settings button for Admin. |
| `expanded-dashboard.png` | The same Camry screen with efficiency expanded. Fuel + service, mileage, gas, and service stay in the first two rows. Total cost, ¢/mile, and Paid to date are the row under them, above the tire sets. |
| `maintenance-log.png` | The Camry Service Logs tab: the title shares a row with the All types menu, each record has a green type chip and one detail line, and an Edit button. Tire sets are not in this list. |
| `maintenance-filtered-oil.png` | The same list filtered to Oil change. Brake pads and the other types are hidden. |
| `maintenance-no-match.png` | The type menu set to Other, with the "No matching records" empty state. |
| `empty-fuel-logs.png` | The Outback selected, with a collapsed efficiency row (Last Oil Change shows an em dash) and the "No Fuel Logs" state. |
| `add-vehicle.png` | The Add Vehicle Details dialog, filled with a 2016 Honda Civic. |
| `add-fill-up.png` | The Log Gas Fill-Up dialog, filled with trip miles, gallons, price, and odometer. |
| `edit-fill-up.png` | The Edit Fill-up dialog for the Camry log on 11/06/2026, prefilled, plus Delete fill-up. |
| `delete-fill-up-confirm.png` | The confirmation dialog asking before that fill-up is deleted. |
| `add-maintenance.png` | The Log Maintenance dialog for an oil change, with a type picker, title, description, cost, odometer, and operating hours. |
| `edit-maintenance.png` | The Edit Maintenance form for brake pads, prefilled as a Repair, with Delete service record. |
| `delete-maintenance.png` | The confirmation dialog asking before that service record is deleted. |
| `add-tire-swap.png` | A tire-swap entry with Summer selected, Winter marked as the mounted set, a description, and operating hours. |
| `no-oil-change.png` | The Outback Service Logs tab: no oil-change line under the title, the All types menu, and no service records. Tire sets stay on the expanded card. |
| `mpg-history.png` | The MPG History chart for the Camry's fill-ups. |
| `import-csv-preview.png` | The import preview for `camry_fillups.csv`: new rows, duplicates of saved and earlier rows, and a row whose date could not be parsed. |
| `csv-menu.png` | The Fuel Logs `CSV` menu open on the Camry, with Import CSV and Export CSV. |
| `export-csv-sheet.png` | The export sheet for `toyota-camry-2021-fillups.csv`, with Save to Device and Share CSV. |
| `payments-tab.png` | The Camry Payments tab: a CSV menu on the Payments header, an active insurance schedule, a stopped payment schedule, and logged rows. Generated rows are marked Auto. |
| `export-payments-sheet.png` | The export sheet for `toyota-camry-2021-payments.csv`, with Save to Device and Share CSV. |
| `import-payments-preview.png` | The payments import preview for `camry-payments.csv`: new rows, a duplicate transfer id, and an invalid payment type. |
| `add-payment.png` | Log Payment for a repeating payment, with amount, date, note, and a six-month schedule. |
| `hide-payments.png` | Hide Payments tab confirmation when a schedule is active: keep schedules, stop schedules, or cancel. |
| `cost-breakdown.png` | Cost breakdown opened from Total cost: payments, insurance, fuel, service, total, trip miles, and ¢/mi. |
| `garage-fill-ups-dark.png` | The garage and fill-ups screen in night mode. |
| `expanded-dashboard-dark.png` | The expanded efficiency dashboard in night mode. |
| `maintenance-log-dark.png` | The service log in night mode. |
| `launcher-icon.png` | Adaptive launcher icon in a circle, on a light background. Auburn DirectionsCar on ivory. |
| `launcher-icon-dark.png` | The same launcher icon on the dark background. |
| `launcher-icon-themed.png` | Monochrome DirectionsCar glyph as an Android 13 themed icon, white on the dark surface. |
| `admin-screen.png` | Admin with the current garage counts, last backup Never, Export Backup, Restore Backup, and App Info. |
| `admin-screen-dark.png` | The same Admin screen in night mode. |
| `restore-backup-preview.png` | Restore confirmation showing the backup date and counts, with a warning that restoring replaces all current data. |
