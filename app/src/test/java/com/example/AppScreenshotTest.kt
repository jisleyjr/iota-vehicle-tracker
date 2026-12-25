package com.example

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.GarageBackupStore
import com.example.data.csv.ExistingFillUp
import com.example.data.csv.FillUpCsvParseResult
import com.example.data.csv.FillUpCsvParser
import com.example.data.csv.PaymentCsvExisting
import com.example.data.csv.PaymentCsvParseResult
import com.example.data.csv.PaymentCsvParser
import com.example.ui.PendingPaymentCsvImport
import com.example.data.db.AppDatabase
import com.example.data.model.FillUp
import com.example.data.model.Maintenance
import com.example.data.model.MaintenanceType
import com.example.data.model.Payment
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPayment
import com.example.data.model.RecurringPaymentType
import com.example.data.model.TireSet
import com.example.data.model.Vehicle
import com.example.ui.PendingBackupRestore
import com.example.ui.PendingCsvImport
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PIXEL8_NIGHT =
  "w411dp-h914dp-normal-long-notround-any-night-420dpi-keyshidden-nonav"

/**
 * Renders the app's Compose UI on a Pixel 8 and records PNGs under
 * app/src/test/screenshots. Copy those files to docs/screenshots after recording.
 * See docs/README.md.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class AppScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Before
  fun setUp() {
    Locale.setDefault(Locale.US)
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("vehicle_tracker_admin", Context.MODE_PRIVATE).edit().clear().commit()
    runBlocking(Dispatchers.IO) { database().clearAllTables() }
  }

  @Test
  fun emptyGarage() {
    showApp()
    composeTestRule.waitUntil(TIMEOUT_MS) {
      hasText("Your Garage is Empty") || hasText("Prius")
    }
    if (hasText("Prius")) {
      composeTestRule.onNodeWithContentDescription("Vehicle options").performClick()
      composeTestRule.onNodeWithText("Delete vehicle").performClick()
      composeTestRule.onNodeWithText("Delete").performClick()
      composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Your Garage is Empty") }
    }
    captureRoot("empty-garage")
  }

  @Test
  fun garageFillUpsAndEfficiency() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("11/06/2026") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("2399") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("MILES") }
    captureRoot("garage-fill-ups")
  }

  @Test
  fun maintenanceLog() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("maintenance_tab").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Brake pads") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("All types") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Repair") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Front pads and rotors", substring = true) }
    check(!hasText("Oil changed 2399 miles ago"))
    check(!hasText("No oil change logged"))
    check(!hasText("Tire sets"))
    check(!hasText("14,000 mi"))
    captureRoot("maintenance-log")

    composeTestRule.onNodeWithTag("maintenance_type_menu").performClick()
    composeTestRule.onNodeWithTag("maintenance_filter_OIL_CHANGE").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("5W-30 synthetic", substring = true) }
    composeTestRule.waitUntil(TIMEOUT_MS) { !hasText("Brake pads") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Oil change") }
    captureRoot("maintenance-filtered-oil")

    composeTestRule.onNodeWithTag("maintenance_type_menu").performClick()
    composeTestRule.onNodeWithTag("maintenance_filter_OTHER").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("No matching records") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("No service records match this type.") }
    composeTestRule.waitUntil(TIMEOUT_MS) { !hasText("Brake pads") }
    composeTestRule.waitUntil(TIMEOUT_MS) { !hasText("5W-30 synthetic", substring = true) }
    captureRoot("maintenance-no-match")
    composeTestRule.onNodeWithTag("csv_menu_button").performClick()
    composeTestRule.onNodeWithTag("export_csv_menu_item").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("5 service records for this vehicle", substring = true) }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("toyota-camry-2021-service-logs.csv") }
  }

  @Test
  fun noOilChangeLogged() {
    val garage = seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("vehicle_card_${garage.outbackId}").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("No Fuel Logs") }
    composeTestRule.onNodeWithTag("maintenance_tab").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("No Service Records") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("All types") }
    check(!hasText("No oil change logged"))
    check(!hasText("No tire sets yet."))
    check(!hasText("Tire sets"))
    captureRoot("no-oil-change")

    composeTestRule.onNodeWithTag("efficiency_toggle").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("No tire sets yet.") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Add set") }
    composeTestRule.onNodeWithTag("add_tire_set_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tire_sets_section").assertIsDisplayed()
    composeTestRule.onNodeWithTag("add_tire_set_button").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Add Tire Set") }
  }

  @Test
  fun deleteMaintenanceConfirmation() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("maintenance_tab").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Brake pads") }
    composeTestRule.onAllNodesWithText("Edit")[0].performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Edit Maintenance") }
    composeTestRule.onNodeWithTag("delete_maintenance_button").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Delete service record?") }
    composeTestRule.waitUntil(TIMEOUT_MS) {
      hasText("Are you sure you want to delete this service record? This cannot be undone.")
    }
    captureDialog("delete-maintenance")
    composeTestRule.onNodeWithText("Cancel").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Front pads and rotors", substring = true) }
  }

  @Test
  fun editMaintenanceDialog() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("maintenance_tab").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Brake pads") }
    composeTestRule.onAllNodesWithText("Edit")[0].performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Edit Maintenance") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("1.5") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Front pads and rotors") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Delete service record") }
    captureDialog("edit-maintenance")
  }

  @Test
  fun deleteVehicleConfirmation() {
    val garage = seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("vehicle_overflow_${garage.outbackId}").performClick()
    composeTestRule.onNodeWithTag("delete_vehicle_menu_${garage.outbackId}").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Delete 2018 Subaru Outback?") }
    composeTestRule.waitUntil(TIMEOUT_MS) {
      hasText("This removes all its fill-ups, service records, and tire sets. This can't be undone.")
    }
    captureDialog("delete-vehicle-confirm")
  }

  @Test
  fun emptyFuelLogs() {
    val garage = seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("vehicle_card_${garage.outbackId}").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("No Fuel Logs") }
    captureRoot("empty-fuel-logs")
  }

  @Test
  fun addVehicleDialog() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("vehicles_row").performScrollToNode(hasTestTag("add_vehicle_card"))
    composeTestRule.onNodeWithTag("add_vehicle_card").performClick()
    composeTestRule.onNodeWithTag("vehicle_make_input").performTextInput("Honda")
    composeTestRule.onNodeWithTag("vehicle_model_input").performTextInput("Civic")
    composeTestRule.onNodeWithTag("vehicle_year_input").performTextInput("2016")
    composeTestRule.onNodeWithTag("vehicle_license_input").performTextInput("4ABC123")
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Add Vehicle Details") }
    captureDialog("add-vehicle")
  }

  @Test
  fun editFillUpDialog() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onAllNodesWithText("Edit")[0].performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Edit Fill-up") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Date: 11/06/2026") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Delete fill-up") }
    captureDialog("edit-fill-up")
  }

  @Test
  fun deleteFillUpConfirmation() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onAllNodesWithText("Edit")[0].performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Edit Fill-up") }
    composeTestRule.onNodeWithTag("delete_fill_up_button").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Delete Fill-up?") }
    composeTestRule.waitUntil(TIMEOUT_MS) {
      hasText("Are you sure you want to delete this fill-up? This cannot be undone.")
    }
    captureDialog("delete-fill-up-confirm")
  }

  @Test
  fun addFillUpDialog() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("add_log_fab").performClick()
    composeTestRule.onNodeWithTag("trip_miles_input").performTextInput("250")
    composeTestRule.onNodeWithTag("gallons_input").performTextInput("8.5")
    composeTestRule.onNodeWithTag("price_input").performTextInput("3.59")
    composeTestRule.onNodeWithTag("odo_input").performTextInput("86000")
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Log Gas Fill-Up") }
    captureDialog("add-fill-up")
  }

  @Test
  fun addMaintenanceDialog() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("maintenance_tab").performClick()
    composeTestRule.onNodeWithTag("add_log_fab").performClick()
    composeTestRule.onNodeWithTag("service_type_OIL_CHANGE").performClick()
    composeTestRule.onNodeWithTag("service_title_input").performScrollTo().performTextInput("Oil change")
    composeTestRule.onNodeWithTag("service_description_input").performScrollTo().performTextInput("5W-30 synthetic")
    composeTestRule.onNodeWithTag("service_cost_input").performScrollTo().performTextInput("72.40")
    composeTestRule.onNodeWithTag("service_odo_input").performScrollTo().performTextInput("86000")
    composeTestRule.onNodeWithTag("service_hours_input").performScrollTo().performTextInput("1.0")
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Log Maintenance") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Operating Hours (Optional)") }
    captureDialog("add-maintenance")
  }

  @Test
  fun addTireSwapDialog() {
    val garage = seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("maintenance_tab").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Brake pads") }
    composeTestRule.onNodeWithTag("add_log_fab").performClick()
    composeTestRule.onNodeWithTag("service_type_TIRE_SWAP").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Choose the set being mounted.") }
    composeTestRule.onNodeWithTag("tire_set_option_${garage.summerSetId}").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("service_title_input").performScrollTo().performTextInput("Mount summer tires")
    composeTestRule.onNodeWithTag("service_description_input").performScrollTo().performTextInput("After winter storage")
    composeTestRule.onNodeWithTag("service_hours_input").performScrollTo().performTextInput("0.5")
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Summer") }
    captureDialog("add-tire-swap")
  }

  @Test
  fun serviceImportPreview() {
    val garage = seedSampleGarage()
    val csv = requireNotNull(javaClass.getResource("/service-logs.csv")).readText()
    val vehicle = Vehicle(garage.camryId, "Toyota", "Camry", 2021)
    val parser = com.example.data.csv.ServiceImportParser
    val first = parser.parse(csv, vehicle, emptyList(), emptyList()).rows.first().record!!
    val preview = parser.parse(csv, vehicle, listOf(first), emptyList())
    composeTestRule.setContent {
      MyApplicationTheme(darkTheme = false) {
        VehicleTrackerApp(initialServiceImport = "service-logs.csv" to preview)
      }
    }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("3 new · 1 duplicates · 1 skipped") }
    captureDialog("service-import-preview")
  }

  @Test
  fun importCsvPreviewDialog() {
    val garage = seedSampleGarage()
    val csv = """
      trip,gallons,price,date
      188.5,11.25,${'$'}3.46,11/01/2026
      298,9,${'$'}3.71,10/22/2026
      188.5,10.5,${'$'}3.52,2026-11-01T16:00:00Z
      142.5,5.1,${'$'}3.65,not-a-date
    """.trimIndent()
    val existing = sampleFillUps(garage.camryId).map { ExistingFillUp(it.tripMiles, it.date) }
    val parsed = FillUpCsvParser.parse(csv, existing)
    check(parsed is FillUpCsvParseResult.Ok)
    assertEquals("1 new · 2 duplicates · 1 skipped", parsed.preview.statusLabel())
    composeTestRule.setContent {
      MyApplicationTheme(darkTheme = false) {
        VehicleTrackerApp(
          nowMillis = utcDate(2026, 11, 13),
          initialPendingImport = PendingCsvImport(
            vehicleId = garage.camryId,
            vehicleLabel = "2021 Toyota Camry",
            fileName = "camry_fillups.csv",
            preview = parsed.preview
          )
        )
      }
    }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Import Fill-Ups (CSV)") }
    selectCamry()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Import 1 Row") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Duplicate") }
    captureDialog("import-csv-preview")
  }

  @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
  @Test
  fun csvMenu() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("11/06/2026") }
    composeTestRule.onNodeWithTag("csv_menu_button").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Export CSV") }
    composeTestRule.waitForIdle()
    captureScreenRoboImage(filePath = screenshotPath("csv-menu"))
  }

  @Test
  fun exportCsvSheet() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("11/06/2026") }
    composeTestRule.onNodeWithTag("csv_menu_button").performClick()
    composeTestRule.onNodeWithTag("export_csv_menu_item").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Export Fill-Ups (CSV)") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("toyota-camry-2021-fillups.csv") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("5 rows · headers: trip,gallons,price,date") }
    captureDialog("export-csv-sheet")
  }

  @Test
  fun expandedDashboard() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("11/06/2026") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("2399") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("MILES") }
    composeTestRule.onNodeWithTag("efficiency_toggle").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("FUEL + SERVICE") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("TOTAL COST") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("PAID TO DATE") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Tire sets") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("14,000 mi") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("1,399 mi") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Mounted") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Add set") }
    composeTestRule.onNodeWithTag("stats_icon_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("tire_sets_section").assertIsDisplayed()
    composeTestRule.onNodeWithTag("add_tire_set_button").assertIsDisplayed()
    captureRoot("expanded-dashboard")
    composeTestRule.onNodeWithText("Winter").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Edit Tire Set") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Blizzak") }
  }

  @Test
  fun mpgHistoryChart() {
    seedSampleGarage()
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("efficiency_toggle").performTouchInput { longClick() }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("MPG History (Last 30)") }
    captureDialog("mpg-history")
  }

  @Test
  fun paymentsTabSchedulesAndBreakdown() {
    val garage = seedSampleGarage()
    seedCamryPayments(garage.camryId)
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("payments_tab").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Schedules") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Auto") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Stopped") }
    composeTestRule.onNodeWithTag("payments_list").performScrollToNode(
      androidx.compose.ui.test.hasText("Down payment")
    )
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Down payment") }
    composeTestRule.onNodeWithTag("payments_list").performScrollToNode(
      androidx.compose.ui.test.hasText("Schedules")
    )
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Full coverage", substring = true) }
    captureRoot("payments-tab")

    composeTestRule.onNodeWithTag("efficiency_toggle").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("TOTAL COST") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("PAID TO DATE") }
    composeTestRule.onNodeWithTag("total_cost_tile").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Cost breakdown") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("¢/mi") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Insurance") }
    captureDialog("cost-breakdown")
  }

  @Test
  fun paymentsExportSheet() {
    val garage = seedSampleGarage()
    seedCamryPayments(garage.camryId)
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("payments_tab").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Schedules") }
    composeTestRule.onNodeWithTag("csv_menu_button").performClick()
    composeTestRule.onNodeWithTag("export_csv_menu_item").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Export Payments (CSV)") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("toyota-camry-2021-payments.csv") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("3 payments · 2 schedules · sections: payments, schedules") }
    captureDialog("export-payments-sheet")
  }

  @Test
  fun paymentsImportPreview() {
    val garage = seedSampleGarage()
    val csv = """
      payments
      transfer_id,type,amount,date,note,schedule_transfer_id,original_due_date
      pay-new,Purchase,3000,01/15/2026,Dealer,,
      dup-pay,Payment,498,06/01/2026,Installment,,
      bad-pay,Registration,10,01/01/2026,,,
      schedules
      transfer_id,type,amount,frequency,day_of_month,start_date,next_due_date,active,note
      sched-1,Insurance,125,Monthly,1,06/01/2026,12/01/2026,true,Full coverage
    """.trimIndent()
    val parsed = PaymentCsvParser.parse(csv, PaymentCsvExisting(paymentTransferIds = setOf("dup-pay")))
    check(parsed is PaymentCsvParseResult.Ok)
    assertEquals("2 new · 1 duplicate · 1 invalid", parsed.preview.statusLabel())
    composeTestRule.setContent {
      MyApplicationTheme(darkTheme = false) {
        VehicleTrackerApp(
          nowMillis = utcDate(2026, 11, 13),
          initialPendingPaymentImport = PendingPaymentCsvImport(
            vehicleId = garage.camryId,
            vehicleLabel = "2021 Toyota Camry",
            fileName = "camry-payments.csv",
            preview = parsed.preview
          )
        )
      }
    }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Import Payments (CSV)") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("2 new · 1 duplicate · 1 invalid") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Already imported") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Type must be Purchase, Down payment, Payment, Insurance, or Other") }
    captureDialog("import-payments-preview")
  }

  @Test
  fun addPaymentAndHideSchedules() {
    val garage = seedSampleGarage()
    seedCamryPayments(garage.camryId)
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("payments_tab").performClick()
    composeTestRule.onNodeWithTag("add_log_fab").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Log Payment") }
    composeTestRule.onNodeWithTag("payment_amount_input").performTextInput("86.40")
    composeTestRule.onNodeWithTag("payment_note_input").performTextInput("Six-month premium")
    composeTestRule.onNodeWithTag("payment_repeat_switch").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Every 6 months") || hasText("Monthly") }
    composeTestRule.onNodeWithTag("payment_frequency_menu").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("payment_frequency_EVERY_6_MONTHS").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Every 6 months") }
    composeTestRule.onNodeWithTag("payment_frequency_menu").performScrollTo()
    captureDialog("add-payment")
    composeTestRule.onNodeWithText("Cancel").performClick()

    composeTestRule.onNodeWithTag("vehicle_overflow_${garage.camryId}").performClick()
    composeTestRule.onNodeWithTag("hide_payments_menu_${garage.camryId}").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Hide and keep schedules") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Hide and stop schedules") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Your logged payments stay in total cost.") }
    captureDialog("hide-payments")
  }

  @Config(qualifiers = PIXEL8_NIGHT)
  @Test
  fun garageFillUpsDark() {
    seedSampleGarage()
    showApp(darkTheme = true)
    selectCamry()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("11/06/2026") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("2399") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("MILES") }
    captureRoot("garage-fill-ups-dark")
  }

  @Config(qualifiers = PIXEL8_NIGHT)
  @Test
  fun expandedDashboardDark() {
    seedSampleGarage()
    showApp(darkTheme = true)
    selectCamry()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("11/06/2026") }
    composeTestRule.onNodeWithTag("efficiency_toggle").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("FUEL + SERVICE") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("TOTAL COST") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("PAID TO DATE") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Tire sets") }
    captureRoot("expanded-dashboard-dark")
  }

  @Config(qualifiers = PIXEL8_NIGHT)
  @Test
  fun maintenanceLogDark() {
    seedSampleGarage()
    showApp(darkTheme = true)
    selectCamry()
    composeTestRule.onNodeWithTag("maintenance_tab").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Brake pads") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("All types") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Repair") }
    captureRoot("maintenance-log-dark")
  }

  @Test
  fun adminScreen() {
    val garage = seedSampleGarage()
    seedCamryPayments(garage.camryId)
    showApp()
    selectCamry()
    composeTestRule.onNodeWithTag("admin_settings_button").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Backup & Restore") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Last backup: Never") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Database schema") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("v6") }
    captureRoot("admin-screen")
  }

  @Config(qualifiers = PIXEL8_NIGHT)
  @Test
  fun adminScreenDark() {
    val garage = seedSampleGarage()
    seedCamryPayments(garage.camryId)
    showApp(darkTheme = true)
    selectCamry()
    composeTestRule.onNodeWithTag("admin_settings_button").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Backup & Restore") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Last backup: Never") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Export Backup") }
    captureRoot("admin-screen-dark")
  }

  @Test
  fun restoreBackupPreviewDialog() {
    val garage = seedSampleGarage()
    seedCamryPayments(garage.camryId)
    val backup = runBlocking(Dispatchers.IO) {
      GarageBackupStore(database()).snapshot(
        appVersion = "1.0",
        exportedAt = utcDate(2026, 12, 24)
      )
    }
    composeTestRule.setContent {
      MyApplicationTheme(darkTheme = false) {
        VehicleTrackerApp(
          nowMillis = utcDate(2026, 11, 13),
          currentTimeMillis = { utcDate(2026, 11, 13) },
          initialPendingRestore = PendingBackupRestore(
            fileName = "vehicle-tracker-backup-2026-12-24.json",
            backup = backup
          )
        )
      }
    }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Restore this backup?") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Backup date: Dec 24, 2026") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("2 vehicles") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("5 fill-ups") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("5 service logs") }
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("3 payments") }
    composeTestRule.waitUntil(TIMEOUT_MS) {
      hasText("Restoring replaces all current data on this device. This cannot be undone.")
    }
    captureDialog("restore-backup-preview")
  }

  @Test
  fun launcherIconPreviews() {
    composeTestRule.setContent {
      Column {
        LauncherIconPreview(
          container = Color.White,
          tag = "launcher_icon_light",
          themed = false
        )
        LauncherIconPreview(
          container = Color(0xFF201A19),
          tag = "launcher_icon_dark",
          themed = false
        )
        LauncherIconPreview(
          container = Color(0xFF201A19),
          tag = "launcher_icon_themed",
          themed = true
        )
      }
    }
    composeTestRule.onNodeWithTag("launcher_icon_light")
      .captureRoboImage(filePath = screenshotPath("launcher-icon"))
    composeTestRule.onNodeWithTag("launcher_icon_dark")
      .captureRoboImage(filePath = screenshotPath("launcher-icon-dark"))
    composeTestRule.onNodeWithTag("launcher_icon_themed")
      .captureRoboImage(filePath = screenshotPath("launcher-icon-themed"))
  }

  private fun selectCamry() {
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Camry") }
    composeTestRule.onNodeWithText("Camry").performClick()
    composeTestRule.waitUntil(TIMEOUT_MS) { hasText("11/06/2026") }
  }

  private fun showApp(darkTheme: Boolean = false) {
    composeTestRule.setContent {
      MyApplicationTheme(darkTheme = darkTheme) {
        VehicleTrackerApp(
          nowMillis = utcDate(2026, 11, 13),
          currentTimeMillis = { utcDate(2026, 11, 13) }
        )
      }
    }
  }

  private fun hasText(text: String, substring: Boolean = false): Boolean {
    return composeTestRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
  }

  private fun captureRoot(name: String) {
    composeTestRule.waitForIdle()
    composeTestRule.onRoot().captureRoboImage(filePath = screenshotPath(name))
  }

  private fun captureDialog(name: String) {
    composeTestRule.waitForIdle()
    composeTestRule.onNode(isDialog()).captureRoboImage(filePath = screenshotPath(name))
  }

  private fun screenshotPath(name: String): String = "src/test/screenshots/$name.png"

  private fun seedSampleGarage(): SampleGarage = runBlocking(Dispatchers.IO) {
    val dao = database().vehicleDao()
    val outbackId = dao.insertVehicle(
      Vehicle(make = "Subaru", model = "Outback", year = 2018, licensePlate = "8FKR392")
    ).toInt()
    val camryId = dao.insertVehicle(
      Vehicle(make = "Toyota", model = "Camry", year = 2021, licensePlate = "CAM4219")
    ).toInt()
    val summerId = dao.insertTireSet(
      TireSet(
        vehicleId = camryId,
        name = "Summer",
        brand = "Michelin",
        size = "225/45R18",
        purchaseDate = utcDate(2025, 4, 2)
      )
    ).toInt()
    val winterId = dao.insertTireSet(
      TireSet(
        vehicleId = camryId,
        name = "Winter",
        brand = "Blizzak",
        size = "225/45R18",
        purchaseDate = utcDate(2025, 10, 1)
      )
    ).toInt()
    sampleFillUps(camryId).forEach { dao.insertFillUp(it) }
    sampleMaintenance(camryId, summerId, winterId).forEach { dao.insertMaintenance(it) }
    SampleGarage(outbackId, camryId, summerId, winterId)
  }

  private fun seedCamryPayments(vehicleId: Int) = runBlocking(Dispatchers.IO) {
    val dao = database().paymentDao()
    val insuranceId = dao.insertSchedule(
      RecurringPayment(
        vehicleId = vehicleId,
        type = RecurringPaymentType.INSURANCE,
        amount = 125.0,
        frequency = RecurringFrequency.MONTHLY,
        dayOfMonth = 1,
        startDate = utcDate(2026, 6, 1),
        nextDueDate = utcDate(2026, 12, 1),
        active = true,
        note = "Full coverage"
      )
    ).toInt()
    val stoppedId = dao.insertSchedule(
      RecurringPayment(
        vehicleId = vehicleId,
        type = RecurringPaymentType.PAYMENT,
        amount = 498.0,
        frequency = RecurringFrequency.MONTHLY,
        dayOfMonth = 1,
        startDate = utcDate(2026, 1, 1),
        nextDueDate = utcDate(2026, 7, 1),
        active = false,
        note = "Installment"
      )
    ).toInt()
    dao.insertPayment(
      Payment(
        vehicleId = vehicleId,
        type = PaymentType.DOWN_PAYMENT,
        amount = 3000.0,
        date = utcDate(2026, 1, 15),
        note = "Dealer"
      )
    )
    dao.insertPayment(
      Payment(
        vehicleId = vehicleId,
        type = PaymentType.PAYMENT,
        amount = 498.0,
        date = utcDate(2026, 6, 1),
        recurringId = stoppedId,
        originalDueDate = utcDate(2026, 6, 1)
      )
    )
    dao.insertPayment(
      Payment(
        vehicleId = vehicleId,
        type = PaymentType.INSURANCE,
        amount = 125.0,
        date = utcDate(2026, 11, 1),
        note = "Full coverage",
        recurringId = insuranceId,
        originalDueDate = utcDate(2026, 11, 1)
      )
    )
  }

  private fun sampleFillUps(vehicleId: Int): List<FillUp> = listOf(
    FillUp(vehicleId = vehicleId, tripMiles = 312.0, gallons = 9.4, pricePerGallon = 3.49, odometer = 84210.0, date = utcDate(2026, 9, 2)),
    FillUp(vehicleId = vehicleId, tripMiles = 286.0, gallons = 8.7, pricePerGallon = 3.62, odometer = 84496.0, date = utcDate(2026, 9, 18)),
    FillUp(vehicleId = vehicleId, tripMiles = 340.0, gallons = 10.1, pricePerGallon = 3.55, odometer = 84836.0, date = utcDate(2026, 10, 5)),
    FillUp(vehicleId = vehicleId, tripMiles = 298.0, gallons = 9.0, pricePerGallon = 3.71, odometer = 85134.0, date = utcDate(2026, 10, 22)),
    FillUp(vehicleId = vehicleId, tripMiles = 265.0, gallons = 8.2, pricePerGallon = 3.48, odometer = 85399.0, date = utcDate(2026, 11, 6))
  )

  private fun sampleMaintenance(vehicleId: Int, summerId: Int, winterId: Int): List<Maintenance> = listOf(
    Maintenance(
      vehicleId = vehicleId,
      type = MaintenanceType.TIRE_SWAP,
      title = "Mounted summer tires",
      cost = 0.0,
      odometer = 70000.0,
      date = utcDate(2026, 4, 1),
      tireSetId = summerId
    ),
    Maintenance(
      vehicleId = vehicleId,
      type = MaintenanceType.OIL_CHANGE,
      title = "Oil change",
      description = "5W-30 synthetic",
      cost = 64.50,
      odometer = 83000.0,
      date = utcDate(2026, 7, 12)
    ),
    Maintenance(
      vehicleId = vehicleId,
      type = MaintenanceType.TIRE_SWAP,
      title = "Swapped to winter tires",
      cost = 0.0,
      odometer = 84000.0,
      date = utcDate(2026, 8, 15),
      tireSetId = winterId
    ),
    Maintenance(
      vehicleId = vehicleId,
      type = MaintenanceType.TIRE_ROTATION,
      title = "Tire rotation",
      cost = 40.0,
      odometer = 84500.0,
      date = utcDate(2026, 9, 20),
      tireSetId = winterId
    ),
    Maintenance(
      vehicleId = vehicleId,
      type = MaintenanceType.REPAIR,
      title = "Brake pads",
      description = "Front pads and rotors",
      cost = 285.0,
      odometer = 85100.0,
      date = utcDate(2026, 10, 28),
      hours = 1.5
    )
  )

  private fun utcDate(year: Int, month: Int, day: Int): Long {
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      set(Calendar.YEAR, year)
      set(Calendar.MONTH, month - 1)
      set(Calendar.DAY_OF_MONTH, day)
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  private fun database(): AppDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return AppDatabase.getDatabase(context)
  }

  private data class SampleGarage(
    val outbackId: Int,
    val camryId: Int,
    val summerSetId: Int,
    val winterSetId: Int
  )

  private companion object {
    const val TIMEOUT_MS = 15_000L
  }
}

@Composable
private fun LauncherIconPreview(container: Color, tag: String, themed: Boolean) {
  Box(
    modifier = Modifier
      .size(144.dp)
      .background(container)
      .testTag(tag),
    contentAlignment = Alignment.Center
  ) {
    Box(
      modifier = Modifier
        .size(108.dp)
        .clip(CircleShape)
        .background(if (themed) Color(0xFF2D2423) else Color.Transparent),
      contentAlignment = Alignment.Center
    ) {
      if (!themed) {
        Image(
          painter = painterResource(R.drawable.ic_launcher_background),
          contentDescription = null,
          contentScale = ContentScale.FillBounds,
          modifier = Modifier.requiredSize(162.dp)
        )
      }
      Image(
        painter = painterResource(
          if (themed) R.drawable.ic_launcher_monochrome else R.drawable.ic_launcher_foreground
        ),
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        colorFilter = if (themed) ColorFilter.tint(Color.White) else null,
        modifier = Modifier.requiredSize(162.dp)
      )
    }
  }
}
