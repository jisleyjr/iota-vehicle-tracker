# Payments tab and cost per mile

Design mockups for a third vehicle tab and a cost-of-ownership figure. Nothing in `app/src/main` changes, and the Room schema is unchanged. The screens are Compose previews under `app/src/test/java/com/example/design/payments/`, drawn with the app theme. The garage cards, the efficiency card, the fill-up rows, and the dialog shell are the components the app already uses. The Camry in these images is the same 2021 Toyota Camry (`CAM4219`) as the screenshots in `docs/screenshots/`, with the same fuel total ($162.08) and the same service total ($389.50).

Roborazzi records the PNGs in this folder from `PaymentsMockupScreenshotTest` on a Pixel 8.

```bash
./gradlew :app:recordRoborazziDebug --tests com.example.design.payments.PaymentsMockupScreenshotTest
```

`./gradlew testDebugUnitTest` compares those tests with the PNGs here.

## What the numbers mean

Total cost is cash already spent on the vehicle, plus fuel, plus maintenance.

- A loan or a lease uses the logged payments, including a down payment. The agreed price is kept on the breakdown so the owner can see it, and it is not added a second time.
- A vehicle with a purchase price and no loan or lease uses that purchase price once.
- Fuel is the sum of gallons times price per gallon on fill-ups. That is the same figure as Gas Costs.
- Maintenance is the sum of service costs. That is the same figure as Service Repairs.
- The efficiency card's Total Expenditures stays fuel plus service. These mockups do not replace that $551.58 tile.

Cost per mile is total cost divided by miles driven, shown in cents to one decimal place. Miles driven are the highest odometer minus the lowest odometer among fill-ups and service records. Null odometers are ignored. Payments do not store an odometer. Fewer than two readings shows an em dash, the same way Last Oil Change does when none is logged. Options A–C were drawn earlier, with miles taken from a purchase odometer, and those images are unchanged.

Remaining balance is the schedule minus cash already logged. The schedule in these mockups is the down payment plus the monthly amount times the term. Unpaid installments are not part of total cost, and they are not part of the cents-per-mile figure, until the owner logs them. Hiding the Payments tab does not delete payments. The logged amounts still count.

The Camry story used in every image:

| Piece | Amount |
| --- | --- |
| Agreed price (reference only) | $24,800.00 |
| Down payment, 03/12/2024, odometer 68,000 | $3,000.00 |
| Loan | $498.00 a month for 48 months |
| Payments logged | 4, newest on 11/01/2026 |
| Cash paid | $4,992.00 |
| Schedule total | $26,904.00 |
| Remaining | $21,912.00 |
| Fuel | $162.08 |
| Maintenance | $389.50 |
| Total cost | $5,543.58 |
| Miles driven | 17,399 (85,399 − 68,000) |
| Cost per mile | 31.9¢ |

The form is the same on every option. Type chips are Loan payment, Lease payment, Down payment, and Purchase price. A new row can be edited later, and Edit includes Delete payment, matching Edit Maintenance.

## Option A — tab row and a loan progress card

A Material 3 tab row reads Fill-ups, Service Logs, and Payments. A strip above the tabs always shows total cost and cost per mile, including after the Payments tab is gone. The Payments list opens with a loan progress card (monthly amount, term, remaining, payments logged, next due, and a note that the agreed price is not added on top). The list keeps the down payment above the installments. The ⋮ menu on the Payments header has Cost breakdown and Mark paid off and hide tab. Confirming hides the tab and leaves two tabs over the fill-up list. The cost strip stays.

**Works well:** The third tab has room for a full label. The progress card answers "how much is left" without opening another screen. Total cost and cents per mile survive hiding the tab. The hide action sits on the Payments header, next to the list it removes.

**Costs:** The tab row is a second navigation style beside today's filled pill. The strip and the progress card both talk about money. The tabs are text only, while today's tabs have icons.

## Option B — segmented buttons and a Paid off chip

Material 3 segmented buttons are Fill-ups, Service Logs, and Payments. The Payments page leads with three small figures: total cost, per mile, and remaining, then the same payment list. There is no tall progress card, so more rows fit. Mark paid off and hide Payments lives on the Camry card's ⋮ menu, above Delete vehicle, with Cost breakdown. After confirm, the third segment is gone. A Paid off chip sits beside the two remaining segments, and a green bar under them keeps the total and the cents per mile. The fill-up list is the page underneath.

**Works well:** The third choice is the same kind of control as the first two. The vehicle menu is where Delete vehicle already lives, so payoff is a property of the car. The chip is an obvious "this loan is done" marker, and the bar under it keeps the two headline numbers.

**Costs:** Three labels in one segmented control are tight. The hidden state shows both a chip and a total bar. The open menu covers part of the efficiency card. The hide action is not on the Payments list itself.

## Option C — dashboard tiles, then the Payments tab

A rose tile row under the efficiency card shows Total cost, Per mile, and Remaining, in the same mini-card style as the expanded dashboard. The tab control is the app's filled pill extended to Fill-ups, Service Logs, and Payments. The list is the down payment and the installments. Hiding is a setting in Vehicle details: a Show Payments tab switch, plus Mark paid off and hide tab, then the same confirmation. After hiding, the third tile reads Paid off, and the tab control is the current two-tab pill (Gas Fill-ups and Service Logs) with the fill-up list under it. Total cost and cents per mile stay in the tiles.

**Works well:** The numbers the owner wants are on the dashboard for every tab, and they remain after the Payments tab is gone. The hidden screen uses today's exact tab control. The show-or-hide switch has a home in vehicle details, separate from Delete vehicle. The selected Payments segment matches the current pill, including the icon.

**Costs:** The tile row is on screen even while the owner is logging gas. Remaining balance can be read as money already spent if the label is missed. Term, next due, and the agreed-price note are not on the list. They are on the cost breakdown.

## Option D — logged payments, figures inside the expandable dashboard

Options A–C stay as drawn, including their loan schedule, remaining balance, and paid-off wording. Option D does not track a loan balance. A payment is a logged amount. Types are Purchase, Down payment, Payment, Insurance, and Other. Registration is not a type. Insurance is still a payment, so it counts in paid to date, total cost, and cents per mile, and the breakdown lists it on its own line.

For this Camry, logged rows are a $3,000 down payment, four automatic $498 payments, and one automatic $612 insurance premium. Paid to date is $5,604.00. Total cost is $6,155.58. The fill-ups and service records span 70,000 to 85,399, so miles driven are 15,399 and cost per mile is 40.0¢. Fuel and maintenance are unchanged.

A Payment or Insurance entry can repeat. The owner sets the amount, type, start date, frequency (monthly on a chosen day, every 6 months, or yearly), and an optional note. The app creates the record on each due date. Stopping a schedule leaves the records already created. The list can show that schedule as Stopped.

Collapsed, the efficiency card is only 33.1 MPG and 2399 miles since the oil change. The filled pill is Fill-ups, Service Logs, and Payments. The list is the logged rows, with Auto on rows the schedule created. No total, cents per mile, or paid-to-date figure is on that screen. A separate view puts a Scheduled section above those rows.

Expanded, the card matches the current dashboard and adds Total cost ($6,155.58), Per mile (40.0¢), and Paid to date ($5,604.00).

The add form is amount, note, type (including Insurance), and Repeat automatically. With the switch on, it asks for frequency, day of month, and start date. The hide confirmation says "Hide Payments tab?" and "Your logged payments stay in total cost."

After the tab is hidden, the pill is today's Gas Fill-ups and Service Logs control. Collapsed, that is the current fill-up list. Expanded, the same three tiles remain. There is no Paid off tile. If a schedule is still active, hiding the tab also asks whether to stop it.

**Works well:** The list stays as compact as today's screen. The owner opens the figures the same way they already open Gas Costs and tire sets. Hiding the tab does not throw away the logged amounts, and it does not invent a payoff state.

**Costs:** Total cost and cents per mile are easy to miss while the card is collapsed. Expanding the card is tall, so the tab row sits at the bottom edge of the screen, under the add button. Paid to date is a third column, so that label is narrower than Gas Costs.

## Cost breakdown

`total-cost-breakdown.png` is the detail screen for this direction. It shows 40.0¢ per mile and the stacked split of payments ($4,992.00), insurance ($612.00), fuel, and maintenance, the $6,155.58 total, and 15,399 miles from the odometer entries. There is no agreed price, no remaining balance, and no odometer-at-purchase field. Options A–C still show the earlier loan-style figures on their own screens.

## A direction worth building

Follow Option D. Payment types are Purchase, Down payment, Payment, Insurance, and Other. Insurance counts in the total and is its own breakdown line. Repeating Payment and Insurance rows create records on a schedule, and stopping the schedule keeps those records. Keep total cost, cents per mile, and paid to date inside the expandable efficiency card. Options A, B, and C remain in this folder as the earlier studies.

## Implementation notes

These notes are for a later build. This change does not add the tables.

`recurring_payments` stores one schedule per row:

| Column | Role |
| --- | --- |
| `id` | Primary key |
| `vehicleId` | Foreign key to `vehicles`, cascade on delete |
| `type` | Purchase, Down payment, Payment, Insurance, or Other |
| `amount` | Amount written onto each created record |
| `frequency` | Enum: monthly, every 6 months, or yearly |
| `dayOfMonth` | Day the record is due |
| `intervalMonths` | 1, 6, or 12, matching the frequency |
| `startDate` | First due date |
| `nextDueDate` | Next date that still needs a record |
| `active` | False after the owner stops the schedule |
| `note` | Optional label, such as "Loan" |

`payments` has no odometer column. `payments.recurringId` is a nullable foreign key to `recurring_payments`. A row the owner typed by hand leaves it null. A row the schedule created stores the schedule id.

`vehicles` gains `paymentsHidden` and nothing else. There is no miles-at-purchase or starting-odometer column. Miles driven are `max(odometer) − min(odometer)` across `fill_ups.odometer` and `maintenance.odometer`, ignoring nulls. Fewer than two readings leaves cents per mile as an em dash.

Generation is catch-up when the app opens or returns to the foreground: for each active schedule, create every missed occurrence from `nextDueDate` through today. The insert is idempotent on `recurringId` plus the due date, so opening the app twice does not duplicate a row. An optional WorkManager worker can do the same pass once a day while the app is not open. Stopping sets `active` to false and does not delete `payments` rows.

Hiding the Payments tab keeps logged rows in the total. If that vehicle still has an active schedule, the hide confirmation also offers to stop the schedule.

## Images

| File | What it shows |
| --- | --- |
| `option-a-payments-tab.png` | Option A. Tab row with Payments selected, the total-cost and 31.9¢ strip, the loan progress card, and the down payment above the installments. |
| `option-a-add-payment.png` | Option A. Log Payment for a $498.00 loan installment on 11/13/2026, with Loan, Lease, Down payment, and Purchase price. |
| `option-a-hide-payments-menu.png` | Option A. The Payments ⋮ menu with Cost breakdown and Mark paid off and hide tab. |
| `option-a-hide-payments-confirm.png` | Option A. Confirmation that hiding the tab keeps the $4,992.00 already logged in the $5,543.58 total and the 31.9¢ per mile. |
| `option-a-payments-hidden.png` | Option A after hiding. Two tabs (Fill-ups and Service Logs), the cost strip still showing $5,543.58 and 31.9¢, and the Camry fill-up list. |
| `option-b-payments-tab.png` | Option B. Segmented buttons with Payments selected, a three-figure summary (total, per mile, remaining), and the payment list. |
| `option-b-edit-payment.png` | Option B. Edit Payment for the November installment, prefilled, with Delete payment. |
| `option-b-hide-payments-menu.png` | Option B. The Camry card menu with Cost breakdown, Mark paid off and hide Payments, and Delete vehicle. |
| `option-b-hide-payments-confirm.png` | Option B. The same hide confirmation, pointing back to the vehicle menu. |
| `option-b-payments-hidden.png` | Option B after hiding. Two segments, a Paid off chip, a bar with the total and 31.9¢/mi, and the fill-up list. |
| `option-c-payments-tab.png` | Option C. Dashboard tiles for total cost, per mile, and remaining, the filled pill extended with Payments, and the payment list. |
| `option-c-add-payment.png` | Option C. Log Payment with Down payment selected, $3,000.00, odometer 68,000, date 03/12/2024. |
| `option-c-vehicle-details.png` | Option C. Vehicle details for the Camry, with Show Payments tab on and Mark paid off and hide tab. |
| `option-c-hide-payments-confirm.png` | Option C. The hide confirmation, pointing back to vehicle details. |
| `option-c-payments-hidden.png` | Option C after hiding. Tiles still show $5,543.58 and 31.9¢, the third tile reads Paid off, and the tabs are the current Gas Fill-ups and Service Logs pill. |
| `option-d-collapsed.png` | Option D collapsed. Logged rows, including insurance and an Auto mark on schedule-created rows. No total, cents per mile, or paid to date on the list. |
| `option-d-expanded.png` | Option D with the dashboard expanded. Existing tiles and tire sets, plus Total cost $6,155.58, Per mile 40.0¢, and Paid to date $5,604.00. |
| `option-d-payments-hidden-expanded.png` | Option D after hiding Payments, dashboard expanded. Same Total cost, Per mile, and Paid to date tiles. |
| `option-d-payments-hidden-collapsed.png` | Option D after hiding Payments, dashboard collapsed. Today's two-tab fill-up screen, with no ownership figures. |
| `option-d-add-payment.png` | Log Payment with Insurance selected and Repeat automatically on: frequency, day of month, and start date. |
| `option-d-hide-confirm.png` | "Hide Payments tab?" and "Your logged payments stay in total cost." |
| `option-d-recurring-list.png` | Scheduled section: Loan $498 monthly on the 13th, next 12/13/2026, and Insurance $612 every 6 months, next 01/05/2027, above the logged rows. |
| `option-d-recurring-edit.png` | Edit schedule sheet for the monthly payment, with Stop automatic payments. |
| `option-d-recurring-stop-confirm.png` | "Stop automatic payments?" and "Records already created stay." |
| `option-d-recurring-stopped.png` | The monthly schedule shown as Stopped. The insurance schedule and the logged Auto rows remain. |
| `total-cost-breakdown.png` | 40.0¢ per mile from payments, insurance, fuel, and maintenance. Miles are 15,399, the span of the entered fill-up and service odometers. |
