package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.model.FillUp
import com.example.data.model.Maintenance
import com.example.data.model.MaintenanceType
import com.example.data.model.Payment
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPayment
import com.example.data.model.RecurringPaymentType
import com.example.data.model.Vehicle
import com.example.data.payments.OwnershipCost
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.VehicleStats
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Payments tab, schedules, hide/show, ownership costs, and the MPG chart long press.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class PaymentsUiTest {

    @get:Rule val composeTestRule = createComposeRule()

    private val today = utcDate(2026, 11, 13)

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        runBlocking(Dispatchers.IO) { database().clearAllTables() }
    }

    @Test
    fun namedTabsDriveTheAddButtonAndRepeatControls() {
        showGarage()

        composeTestRule.onNodeWithTag("payments_tab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_log_fab").assertTextContains("Add Fill-Up")
        composeTestRule.onNodeWithTag("maintenance_tab").performClick()
        composeTestRule.onNodeWithTag("add_log_fab").assertTextContains("Add Maintenance")
        composeTestRule.onNodeWithTag("payments_tab").performClick()
        composeTestRule.onNodeWithTag("add_log_fab").assertTextContains("Add Payment")
        composeTestRule.onNodeWithText("No Payments").assertIsDisplayed()

        composeTestRule.onNodeWithTag("add_log_fab").performClick()
        composeTestRule.onNodeWithTag("payment_repeat_switch").assertIsDisplayed()
        selectPaymentType(PaymentType.PURCHASE)
        composeTestRule.onNodeWithTag("payment_repeat_switch").assertDoesNotExist()
        selectPaymentType(PaymentType.DOWN_PAYMENT)
        composeTestRule.onNodeWithTag("payment_repeat_switch").assertDoesNotExist()
        selectPaymentType(PaymentType.OTHER)
        composeTestRule.onNodeWithTag("payment_repeat_switch").assertDoesNotExist()
        selectPaymentType(PaymentType.INSURANCE)
        composeTestRule.onNodeWithTag("payment_repeat_switch").assertIsDisplayed()
        selectPaymentType(PaymentType.PAYMENT)
        composeTestRule.onNodeWithTag("payment_repeat_switch").assertIsDisplayed()
    }

    @Test
    fun amountMustBePositiveAndFinite() {
        val garage = showGarage()
        openAddPayment()

        composeTestRule.onNodeWithTag("save_payment_button").performClick()
        composeTestRule.onNodeWithText("Enter a positive amount").assertIsDisplayed()
        listOf("0", "-4", "NaN", "Infinity", "abc").forEach { invalid ->
            composeTestRule.onNodeWithTag("payment_amount_input").performTextReplacement(invalid)
            composeTestRule.onNodeWithTag("save_payment_button").performClick()
            composeTestRule.onNodeWithText("Enter a positive amount").assertIsDisplayed()
            composeTestRule.onNodeWithText("Log Payment").assertIsDisplayed()
        }

        composeTestRule.onNodeWithTag("payment_amount_input").performTextReplacement("40")
        composeTestRule.onNodeWithTag("payment_note_input").performTextReplacement("Cash")
        composeTestRule.onNodeWithTag("save_payment_button").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("$40.00") }
        composeTestRule.onNodeWithText("Log Payment").assertDoesNotExist()
        val saved = runBlocking { database().paymentDao().getPaymentsForVehicle(garage.camryId) }.single()
        assertEquals(PaymentType.PAYMENT, saved.type)
        assertEquals(40.0, saved.amount, 0.0)
        assertEquals("Cash", saved.note)
        assertEquals(null, saved.recurringId)
    }

    @Test
    fun creatingAScheduleCatchesUpAndLabelsTheEntryAuto() {
        val garage = showGarage()
        openAddPayment()
        selectPaymentType(PaymentType.INSURANCE)
        composeTestRule.onNodeWithTag("payment_amount_input").performTextReplacement("25")
        composeTestRule.onNodeWithTag("payment_note_input").performTextReplacement("Policy")
        composeTestRule.onNodeWithTag("payment_repeat_switch").performClick()
        composeTestRule.onNodeWithTag("payment_frequency_menu").performClick()
        composeTestRule.onNodeWithTag("payment_frequency_MONTHLY").performClick()
        composeTestRule.onNodeWithTag("save_payment_button").performClick()

        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Auto") && hasText("Schedules") }
        val payment = runBlocking {
            database().paymentDao().getPaymentsForVehicle(garage.camryId).single()
        }
        val schedule = runBlocking {
            database().paymentDao().getSchedulesForVehicle(garage.camryId).single()
        }
        assertEquals(PaymentType.INSURANCE, payment.type)
        assertEquals(25.0, payment.amount, 0.0)
        assertEquals(schedule.id, payment.recurringId)
        assertEquals(today, payment.originalDueDate)
        assertTrue(schedule.active)
        assertEquals(RecurringFrequency.MONTHLY, schedule.frequency)
        assertEquals(13, schedule.dayOfMonth)
        assertEquals(utcDate(2026, 12, 13), schedule.nextDueDate)
        composeTestRule.onNodeWithTag("schedule_card_${schedule.id}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payments_list").performScrollToNode(hasTestTag("payment_card_${payment.id}"))
        composeTestRule.onNodeWithTag("payment_card_${payment.id}").assertTextContains("Auto")
    }

    @Test
    fun editAndDeleteAffectOnlyThatGeneratedEntry() {
        val garage = showGarage()
        val payment = seedGeneratedPayment(garage.camryId, amount = 25.0)
        composeTestRule.onNodeWithTag("payments_tab").performClick()
        composeTestRule.onNodeWithTag("payments_list").performScrollToNode(hasTestTag("payment_card_${payment.id}"))
        composeTestRule.onNodeWithTag("payment_card_${payment.id}").assertTextContains("Auto")
        composeTestRule.onNodeWithTag("edit_payment_${payment.id}").performClick()
        composeTestRule.onNodeWithText("Edit Payment").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payment_repeat_switch").assertDoesNotExist()
        composeTestRule.onNodeWithTag("payment_amount_input").performTextReplacement("30")
        composeTestRule.onNodeWithTag("save_payment_button").performClick()

        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("$30.00") }
        val updated = runBlocking { database().paymentDao().getPaymentById(payment.id)!! }
        assertEquals(30.0, updated.amount, 0.0)
        assertEquals(payment.recurringId, updated.recurringId)
        assertEquals(payment.originalDueDate, updated.originalDueDate)
        composeTestRule.onNodeWithTag("payments_list").performScrollToNode(hasTestTag("payment_card_${payment.id}"))
        composeTestRule.onNodeWithTag("payment_card_${payment.id}").assertTextContains("Auto")

        composeTestRule.onNodeWithTag("edit_payment_${payment.id}").performClick()
        composeTestRule.onNodeWithTag("delete_payment_button").performClick()
        composeTestRule.onNodeWithText("Delete payment?").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirm_delete_payment").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) {
            runBlocking { database().paymentDao().getPaymentById(payment.id) == null }
        }
        composeTestRule.onNodeWithTag("payment_card_${payment.id}").assertDoesNotExist()
        assertTrue(runBlocking { database().paymentDao().getScheduleById(payment.recurringId!!)!!.active })
    }

    @Test
    fun schedulesCanBeEditedAndStopped() {
        val garage = showGarage()
        val payment = seedGeneratedPayment(garage.camryId, amount = 25.0)
        composeTestRule.onNodeWithTag("payments_tab").performClick()
        composeTestRule.onNodeWithTag("edit_schedule_${payment.recurringId}").performClick()
        composeTestRule.onNodeWithText("Edit schedule").assertIsDisplayed()
        composeTestRule.onNodeWithTag("schedule_amount_input").performTextReplacement("80")
        composeTestRule.onNodeWithTag("schedule_type_menu").performClick()
        composeTestRule.onNodeWithTag("payment_type_INSURANCE").performClick()
        composeTestRule.onNodeWithTag("save_schedule_button").performClick()

        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("$80.00") }
        val schedule = runBlocking { database().paymentDao().getScheduleById(payment.recurringId!!)!! }
        assertEquals(80.0, schedule.amount, 0.0)
        assertEquals(RecurringPaymentType.INSURANCE, schedule.type)
        assertEquals(25.0, runBlocking { database().paymentDao().getPaymentById(payment.id)!!.amount }, 0.0)

        composeTestRule.onNodeWithTag("stop_schedule_${schedule.id}").performClick()
        composeTestRule.onNodeWithText("Stop this schedule?").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_stop_schedule").performClick()
        composeTestRule.onNodeWithText("Stop this schedule?").assertDoesNotExist()
        composeTestRule.onNodeWithTag("stop_schedule_${schedule.id}").performClick()
        composeTestRule.onNodeWithTag("confirm_stop_schedule").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Stopped") }
        composeTestRule.onNodeWithTag("stop_schedule_${schedule.id}").assertDoesNotExist()
        assertFalse(runBlocking { database().paymentDao().getScheduleById(schedule.id)!!.active })
        composeTestRule.onNodeWithTag("payments_list").performScrollToNode(hasTestTag("payment_card_${payment.id}"))
        composeTestRule.onNodeWithTag("payment_card_${payment.id}").assertTextContains("Auto")
    }

    @Test
    fun hideWithoutSchedulesAndShowAgain() {
        val garage = showGarage()
        composeTestRule.onNodeWithTag("payments_tab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("vehicle_overflow_${garage.camryId}").performClick()
        composeTestRule.onNodeWithText("Cost breakdown").assertDoesNotExist()
        composeTestRule.onNodeWithTag("hide_payments_menu_${garage.camryId}").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Hide Payments tab?") }
        composeTestRule.onNodeWithText("Hide Payments tab?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Your logged payments stay in total cost.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hide_keep_schedules").assertDoesNotExist()
        composeTestRule.onNodeWithTag("hide_stop_schedules").assertDoesNotExist()
        composeTestRule.onNodeWithTag("cancel_hide_payments").performClick()
        composeTestRule.onNodeWithTag("payments_tab").assertIsDisplayed()

        composeTestRule.onNodeWithTag("vehicle_overflow_${garage.camryId}").performClick()
        composeTestRule.onNodeWithTag("hide_payments_menu_${garage.camryId}").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Hide Payments tab?") }
        composeTestRule.onNodeWithTag("confirm_hide_payments").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { !hasTag("payments_tab") }
        composeTestRule.onNodeWithText("Fuel Logs").assertIsDisplayed()
        composeTestRule.onNodeWithTag("vehicle_overflow_${garage.camryId}").performClick()
        composeTestRule.onNodeWithTag("show_payments_menu_${garage.camryId}").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasTag("payments_tab") }
    }

    @Test
    fun hideCanKeepOrStopSchedulesAndVehicleSwitchFallsBack() {
        val garage = showGarage(outbackHidden = false)
        seedGeneratedPayment(garage.camryId, amount = 18.0)
        composeTestRule.onNodeWithTag("payments_tab").performClick()
        composeTestRule.onNodeWithTag("vehicle_overflow_${garage.camryId}").performClick()
        composeTestRule.onNodeWithTag("hide_payments_menu_${garage.camryId}").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Hide and keep schedules") }
        composeTestRule.onNodeWithTag("hide_keep_schedules").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hide_stop_schedules").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_hide_payments").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hide_keep_schedules").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { !hasTag("payments_tab") }
        composeTestRule.onNodeWithText("Fuel Logs").assertIsDisplayed()
        assertTrue(runBlocking {
            database().vehicleDao().getVehicleById(garage.camryId)!!.paymentsHidden &&
                database().paymentDao().getSchedulesForVehicle(garage.camryId).single().active
        })

        composeTestRule.onNodeWithTag("vehicle_overflow_${garage.camryId}").performClick()
        composeTestRule.onNodeWithTag("show_payments_menu_${garage.camryId}").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasTag("payments_tab") }
        composeTestRule.onNodeWithTag("payments_tab").performClick()
        composeTestRule.onNodeWithTag("vehicle_overflow_${garage.camryId}").performClick()
        composeTestRule.onNodeWithTag("hide_payments_menu_${garage.camryId}").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Hide and stop schedules") }
        composeTestRule.onNodeWithTag("hide_stop_schedules").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) {
            runBlocking { !database().paymentDao().getSchedulesForVehicle(garage.camryId).single().active }
        }
        composeTestRule.waitUntil(TIMEOUT_MS) { !hasTag("payments_tab") }
        assertTrue(runBlocking { database().vehicleDao().getVehicleById(garage.camryId)!!.paymentsHidden })

        composeTestRule.onNodeWithTag("vehicle_overflow_${garage.camryId}").performClick()
        composeTestRule.onNodeWithTag("show_payments_menu_${garage.camryId}").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasTag("payments_tab") }
        composeTestRule.onNodeWithTag("payments_tab").performClick()
        composeTestRule.onNodeWithText("Stopped").assertIsDisplayed()

        runBlocking(Dispatchers.IO) {
            val outback = database().vehicleDao().getVehicleById(garage.outbackId)!!
            database().vehicleDao().updateVehicle(outback.copy(paymentsHidden = true))
        }
        composeTestRule.onNodeWithTag("vehicle_card_${garage.outbackId}").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { !hasTag("payments_tab") && hasText("No Fuel Logs") }
        composeTestRule.onNodeWithTag("vehicle_card_${garage.camryId}").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasTag("payments_tab") }
        composeTestRule.onNodeWithTag("maintenance_tab").performClick()
        composeTestRule.onNodeWithTag("vehicle_card_${garage.outbackId}").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("No Service Records") }
        composeTestRule.onNodeWithTag("payments_tab").assertDoesNotExist()
    }

    @Test
    fun expandedDashboardOpensBreakdownFromTotalCost() {
        val vehicleId = seedOwnershipExample()
        showApp()
        composeTestRule.onNodeWithText("Civic").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasTag("efficiency_toggle") }
        composeTestRule.onNodeWithTag("efficiency_toggle").performClick()
        composeTestRule.onNodeWithTag("total_cost_tile").assertTextContains("$160.00")
        composeTestRule.onNodeWithTag("paid_to_date_tile").assertTextContains("$125.00")
        composeTestRule.onNodeWithTag("cents_per_mile_value", useUnmergedTree = true).assertTextEquals("40.0¢")
        composeTestRule.onNodeWithTag("fuel_service_tile").assertTextContains("$35.00")
        val openLabel = composeTestRule.onNodeWithTag("total_cost_tile")
            .fetchSemanticsNode()
            .config[SemanticsActions.OnClick]
            .label
        assertEquals("Open cost breakdown", openLabel)

        composeTestRule.onNodeWithTag("vehicle_overflow_$vehicleId").performClick()
        composeTestRule.onNodeWithText("Cost breakdown").assertDoesNotExist()
        composeTestRule.onNodeWithText("Hide Payments tab").assertIsDisplayed()
        composeTestRule.onNodeWithText("Hide Payments tab").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Hide Payments tab?") }
        composeTestRule.onNodeWithTag("cancel_hide_payments").performClick()

        composeTestRule.onNodeWithTag("total_cost_tile").performClick()
        composeTestRule.onNodeWithText("Cost breakdown").assertIsDisplayed()
        composeTestRule.onNodeWithTag("breakdown_payments").assertTextContains("$100.00")
        composeTestRule.onNodeWithTag("breakdown_insurance").assertTextContains("$25.00")
        composeTestRule.onNodeWithTag("breakdown_fuel").assertTextContains("$30.00")
        composeTestRule.onNodeWithTag("breakdown_service").assertTextContains("$5.00")
        composeTestRule.onNodeWithTag("breakdown_total").assertTextContains("$160.00")
        composeTestRule.onNodeWithTag("breakdown_miles").assertTextContains("400")
        composeTestRule.onNodeWithTag("breakdown_cents").assertTextContains("40.0¢")
    }

    @Test
    fun centsPerMileIsADashWhenTripMilesAreZero() {
        showGarage()
        val emptyId = runBlocking(Dispatchers.IO) {
            database().vehicleDao().insertVehicle(
                Vehicle(make = "Empty", model = "Miles", year = 2019, licensePlate = "NONE")
            ).toInt()
        }
        runBlocking(Dispatchers.IO) {
            database().paymentDao().insertPayment(
                Payment(
                    vehicleId = emptyId,
                    type = PaymentType.OTHER,
                    amount = 50.0,
                    date = today
                )
            )
        }
        composeTestRule.onNodeWithTag("vehicles_row").performScrollToNode(hasTestTag("vehicle_card_$emptyId"))
        composeTestRule.onNodeWithTag("vehicle_card_$emptyId").performClick()
        composeTestRule.onNodeWithTag("efficiency_toggle").performClick()
        composeTestRule.onNodeWithTag("cents_per_mile_value", useUnmergedTree = true).assertTextEquals("—")
        composeTestRule.onNodeWithTag("total_cost_tile").assertTextContains("$50.00")
        composeTestRule.onNodeWithTag("paid_to_date_tile").assertTextContains("$50.00")
        composeTestRule.onNodeWithTag("fuel_service_tile").assertTextContains("$0.00")
    }

    @Test
    fun longPressOpensTheMpgChartWithoutTogglingExpansion() {
        showGarage()
        val longClick = composeTestRule.onNodeWithTag("efficiency_toggle")
            .fetchSemanticsNode()
            .config[SemanticsActions.OnLongClick]
        assertEquals("Open MPG chart", longClick.label)
        composeTestRule.onNodeWithTag("fuel_service_tile").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Show more stats").assertIsDisplayed()

        composeTestRule.onNodeWithTag("efficiency_toggle").performTouchInput { longClick() }
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("MPG History (Last 30)") }
        composeTestRule.onNodeWithTag("fuel_service_tile").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Close").performClick()
        composeTestRule.onNodeWithText("MPG History (Last 30)").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Show more stats").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fuel_service_tile").assertDoesNotExist()
        composeTestRule.onNodeWithTag("stats_icon_button").assertDoesNotExist()

        composeTestRule.onNodeWithTag("efficiency_toggle").performClick()
        composeTestRule.onNodeWithTag("fuel_service_tile").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Show fewer stats").assertIsDisplayed()
    }

    @Test
    fun longPressPerformsHapticAndDoesNotExpand() {
        val feedback = RecordingHaptic()
        var opened = false
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                CompositionLocalProvider(LocalHapticFeedback provides feedback) {
                    VehicleDashboardStats(
                        stats = VehicleStats(averageMpg = 31.0),
                        ownershipCost = OwnershipCost(totalCost = 10.0),
                        lastOilChangeMiles = "100",
                        tireSetMileage = emptyList(),
                        mountedTireSetId = null,
                        onStatsClick = { opened = true },
                        onOpenCostBreakdown = {},
                        onAddTireSet = {},
                        onEditTireSet = {}
                    )
                }
            }
        }
        composeTestRule.onNodeWithTag("efficiency_toggle").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        assertTrue(opened)
        assertEquals(listOf(HapticFeedbackType.LongPress), feedback.calls)
        composeTestRule.onNodeWithTag("fuel_service_tile").assertDoesNotExist()
        composeTestRule.onNodeWithTag("total_cost_tile").assertDoesNotExist()
    }

    private fun openAddPayment() {
        composeTestRule.onNodeWithTag("payments_tab").performClick()
        composeTestRule.onNodeWithTag("add_log_fab").performClick()
        composeTestRule.onNodeWithText("Log Payment").assertIsDisplayed()
    }

    private fun selectPaymentType(type: PaymentType) {
        composeTestRule.onNodeWithTag("payment_type_menu").performClick()
        composeTestRule.onNodeWithTag("payment_type_${type.name}").performClick()
    }

    @Test
    fun paymentsCsvMenuStaysOnThePaymentsTab() {
        showGarage()
        composeTestRule.onNodeWithTag("payments_tab").performClick()
        composeTestRule.onNodeWithText("No Payments").assertIsDisplayed()
        composeTestRule.onNodeWithTag("csv_menu_button").performClick()
        composeTestRule.onNodeWithTag("import_csv_menu_item").assertIsDisplayed()
        composeTestRule.onNodeWithTag("export_csv_menu_item").assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun paymentsExportSheetNamesTheVehicleFile() {
        val garage = seedGarage(outbackHidden = false)
        runBlocking(Dispatchers.IO) {
            database().paymentDao().insertPayment(
                Payment(
                    vehicleId = garage.camryId,
                    type = PaymentType.OTHER,
                    amount = 12.0,
                    date = today,
                    transferId = "pay-export"
                )
            )
        }
        showApp()
        composeTestRule.onNodeWithText("Camry").performClick()
        composeTestRule.onNodeWithTag("payments_tab").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Other") }
        composeTestRule.onNodeWithTag("csv_menu_button").performClick()
        composeTestRule.onNodeWithTag("export_csv_menu_item").assertIsEnabled().performClick()
        composeTestRule.onNodeWithTag("export_csv_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Export Payments (CSV)").assertIsDisplayed()
        composeTestRule.onNodeWithText("toyota-camry-2021-payments.csv").assertIsDisplayed()
        composeTestRule.onNodeWithText("Save to Device").assertIsDisplayed()
        composeTestRule.onNodeWithText("Share CSV").assertIsDisplayed()
    }

    private fun showGarage(outbackHidden: Boolean = false): SampleGarage {
        val garage = seedGarage(outbackHidden)
        showApp()
        composeTestRule.onNodeWithText("Camry").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Fuel Logs") || hasText("No Fuel Logs") }
        return garage
    }

    private fun showApp() {
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                VehicleTrackerApp(nowMillis = today, currentTimeMillis = { today })
            }
        }
    }

    private fun seedGarage(outbackHidden: Boolean): SampleGarage = runBlocking(Dispatchers.IO) {
        val dao = database().vehicleDao()
        val outbackId = dao.insertVehicle(
            Vehicle(make = "Subaru", model = "Outback", year = 2018, licensePlate = "8FKR392", paymentsHidden = outbackHidden)
        ).toInt()
        val camryId = dao.insertVehicle(
            Vehicle(make = "Toyota", model = "Camry", year = 2021, licensePlate = "CAM4219")
        ).toInt()
        dao.insertFillUp(
            FillUp(
                vehicleId = camryId,
                tripMiles = 265.0,
                gallons = 8.2,
                pricePerGallon = 3.48,
                odometer = 85399.0,
                date = utcDate(2026, 11, 6)
            )
        )
        SampleGarage(outbackId, camryId)
    }

    private fun seedGeneratedPayment(vehicleId: Int, amount: Double): Payment = runBlocking(Dispatchers.IO) {
        val dao = database().paymentDao()
        val scheduleId = dao.insertSchedule(
            RecurringPayment(
                vehicleId = vehicleId,
                type = RecurringPaymentType.PAYMENT,
                amount = amount,
                frequency = RecurringFrequency.MONTHLY,
                dayOfMonth = 13,
                startDate = today,
                nextDueDate = utcDate(2026, 12, 13),
                note = "Policy"
            )
        ).toInt()
        val paymentId = dao.insertPayment(
            Payment(
                vehicleId = vehicleId,
                type = PaymentType.PAYMENT,
                amount = amount,
                date = today,
                note = "Policy",
                recurringId = scheduleId,
                originalDueDate = today
            )
        ).toInt()
        dao.getPaymentById(paymentId)!!
    }

    private fun seedOwnershipExample(): Int = runBlocking(Dispatchers.IO) {
        val dao = database().vehicleDao()
        val vehicleId = dao.insertVehicle(
            Vehicle(make = "Honda", model = "Civic", year = 2020, licensePlate = "COST40")
        ).toInt()
        dao.insertFillUp(
            FillUp(
                vehicleId = vehicleId,
                tripMiles = 400.0,
                gallons = 10.0,
                pricePerGallon = 3.0,
                odometer = 1400.0,
                date = today
            )
        )
        dao.insertMaintenance(
            Maintenance(
                vehicleId = vehicleId,
                type = MaintenanceType.REPAIR,
                title = "Install",
                cost = 5.0,
                odometer = 1400.0,
                date = today
            )
        )
        val payments = database().paymentDao()
        payments.insertPayment(
            Payment(vehicleId = vehicleId, type = PaymentType.PAYMENT, amount = 100.0, date = today)
        )
        payments.insertPayment(
            Payment(vehicleId = vehicleId, type = PaymentType.INSURANCE, amount = 25.0, date = today, note = "Policy")
        )
        vehicleId
    }

    private fun hasText(text: String): Boolean {
        return composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun hasTag(tag: String): Boolean {
        return composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun database(): AppDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return AppDatabase.getDatabase(context)
    }

    private data class SampleGarage(val outbackId: Int, val camryId: Int)

    private class RecordingHaptic : HapticFeedback {
        val calls = mutableListOf<HapticFeedbackType>()
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            calls += hapticFeedbackType
        }
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
    }
}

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
