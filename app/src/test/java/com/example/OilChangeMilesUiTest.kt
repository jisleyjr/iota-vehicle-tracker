package com.example

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.model.Maintenance
import com.example.data.model.MaintenanceType
import com.example.ui.ServiceLogsContent
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import java.util.Locale
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Service Logs shows the miles to the next oil change beside that record's odometer.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class OilChangeMilesUiTest {

    @get:Rule val composeTestRule = createComposeRule()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun milesAppearBesideOdometerInAllTypesAndOilChangeViews() {
        show { sampleRecords() }

        composeTestRule.onNodeWithText("Odo: 30,000 · Miles: 5,000", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Odo: 35,000 · Miles: 5,000", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Odo: 40,000", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Odo: 40,000 · Miles", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Odo: 32,000", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Odo: 32,000 · Miles", substring = true).assertDoesNotExist()

        composeTestRule.onNodeWithTag("maintenance_type_menu").performClick()
        composeTestRule.onNodeWithTag("maintenance_filter_OIL_CHANGE").performClick()

        composeTestRule.onNodeWithText("Odo: 30,000 · Miles: 5,000", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Odo: 35,000 · Miles: 5,000", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Odo: 40,000 · Miles", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Brake pads").assertDoesNotExist()
        composeTestRule.onNodeWithText("Odo: 32,000", substring = true).assertDoesNotExist()
    }

    @Test
    fun editingAReadingUpdatesTheMilesBesideTheOdometer() {
        val records = mutableStateOf(sampleRecords())
        show { records.value }
        composeTestRule.onNodeWithText("Odo: 30,000 · Miles: 5,000", substring = true).assertIsDisplayed()

        records.value = records.value.map { record ->
            if (record.id == 3) record.copy(odometer = 36000.0) else record
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Odo: 30,000 · Miles: 6,000", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Odo: 36,000 · Miles: 4,000", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Odo: 40,000 · Miles", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Odo: 30,000 · Miles: 5,000", substring = true).assertDoesNotExist()
    }

    @Test
    fun aLowerLaterReadingOmitsMilesBesideThatOdometer() {
        show {
            listOf(
                record(id = 1, type = MaintenanceType.OIL_CHANGE, title = "First oil", odometer = 35000.0, date = 1),
                record(id = 2, type = MaintenanceType.OIL_CHANGE, title = "Second oil", odometer = 30000.0, date = 2)
            )
        }

        composeTestRule.onNodeWithText("Odo: 35,000", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Odo: 30,000", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Miles", substring = true).assertDoesNotExist()
    }

    private fun show(records: () -> List<Maintenance>) {
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                ServiceLogsContent(
                    vehicleId = 1,
                    maintenance = records(),
                    tireSetMileage = emptyList(),
                    onImportClick = {},
                    onExportClick = {},
                    onEditMaintenance = {}
                )
            }
        }
    }

    private fun sampleRecords(): List<Maintenance> = listOf(
        record(
            id = 1,
            type = MaintenanceType.OIL_CHANGE,
            title = "First oil",
            odometer = 30000.0,
            date = 1,
            description = "5W-30 synthetic"
        ),
        record(id = 2, type = MaintenanceType.REPAIR, title = "Brake pads", odometer = 32000.0, date = 2),
        record(
            id = 3,
            type = MaintenanceType.OIL_CHANGE,
            title = "Second oil",
            odometer = 35000.0,
            date = 3,
            description = "5W-30 synthetic"
        ),
        record(id = 4, type = MaintenanceType.OIL_CHANGE, title = "Third oil", odometer = 40000.0, date = 4)
    )

    private fun record(
        id: Int,
        type: MaintenanceType,
        title: String,
        odometer: Double,
        date: Long,
        description: String? = null
    ) = Maintenance(
        id = id,
        vehicleId = 1,
        type = type,
        title = title,
        description = description,
        cost = 40.0,
        odometer = odometer,
        date = date
    )
}
