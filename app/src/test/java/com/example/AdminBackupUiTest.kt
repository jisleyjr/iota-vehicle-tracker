package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.GarageBackupStore
import com.example.data.db.AppDatabase
import com.example.data.model.FillUp
import com.example.data.model.Vehicle
import com.example.ui.PendingBackupRestore
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class AdminBackupUiTest {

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
    fun settingsButtonOpensAdminAndBackReturnsToGarage() {
        seedVehicle("Toyota", "Camry")
        showApp()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Camry") }
        composeTestRule.onNodeWithTag("admin_settings_button").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Backup & Restore") }
        composeTestRule.onNodeWithTag("admin_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Last backup: Never").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_back_button").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Your Garage") }
        composeTestRule.onNodeWithText("Camry").assertIsDisplayed()
    }

    @Test
    fun confirmingRestoreReplacesGarageAndSelectsARemainingVehicle() {
        seedVehicle("Subaru", "Outback")
        val backup = runBlocking(Dispatchers.IO) {
            database().clearAllTables()
            database().vehicleDao().insertVehicle(
                Vehicle(id = 42, make = "Honda", model = "Civic", year = 2016, licensePlate = "CIV2016")
            )
            database().vehicleDao().insertFillUp(
                FillUp(
                    vehicleId = 42,
                    tripMiles = 120.0,
                    gallons = 4.0,
                    pricePerGallon = 3.2,
                    odometer = 5000.0,
                    date = 1_767_225_600_000L
                )
            )
            GarageBackupStore(database()).snapshot("1.0", 1_798_070_400_000L).also {
                database().clearAllTables()
                database().vehicleDao().insertVehicle(
                    Vehicle(make = "Subaru", model = "Outback", year = 2018)
                )
            }
        }
        composeTestRule.setContent {
            MyApplicationTheme {
                VehicleTrackerApp(
                    initialPendingRestore = PendingBackupRestore(
                        fileName = "vehicle-tracker-backup-2026-12-24.json",
                        backup = backup
                    )
                )
            }
        }
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Restore this backup?") }
        composeTestRule.onNodeWithTag("confirm_restore_button").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { !hasText("Restore this backup?") }
        composeTestRule.onNodeWithTag("admin_back_button").performClick()
        composeTestRule.waitUntil(TIMEOUT_MS) { hasText("Civic") }
        composeTestRule.waitUntil(TIMEOUT_MS) { !hasText("Outback") }
        runBlocking(Dispatchers.IO) {
            val vehicles = database().vehicleDao().getVehicleSnapshot()
            assertEquals(listOf(42), vehicles.map { it.id })
            assertEquals("Civic", vehicles.single().model)
            assertTrue(database().vehicleDao().getFillUpSnapshot(42).isNotEmpty())
        }
    }

    private fun showApp() {
        composeTestRule.setContent {
            MyApplicationTheme {
                VehicleTrackerApp()
            }
        }
    }

    private fun seedVehicle(make: String, model: String) = runBlocking(Dispatchers.IO) {
        database().vehicleDao().insertVehicle(Vehicle(make = make, model = model, year = 2021))
    }

    private fun hasText(text: String): Boolean {
        return composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun database(): AppDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return AppDatabase.getDatabase(context)
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
    }
}
