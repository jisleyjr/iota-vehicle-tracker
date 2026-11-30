package com.example.data.payments

import com.example.data.model.FillUp
import com.example.data.model.Maintenance
import com.example.data.model.MaintenanceType
import com.example.data.model.Payment
import com.example.data.model.PaymentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CostCalculatorTest {

    @Test
    fun workedExampleIsOneHundredTwentyFivePaidOneHundredSixtyTotalAndFortyCents() {
        val cost = CostCalculator.calculate(
            fillUps = listOf(fillUp(tripMiles = 400.0, gallons = 10.0, pricePerGallon = 3.0, odometer = 12000.0)),
            maintenance = listOf(service(cost = 5.0, odometer = 12100.0)),
            payments = listOf(
                payment(PaymentType.PAYMENT, 100.0),
                payment(PaymentType.INSURANCE, 25.0)
            )
        )

        assertEquals(30.0, cost.fuelTotal, 0.0)
        assertEquals(5.0, cost.maintenanceTotal, 0.0)
        assertEquals(125.0, cost.paidToDate, 0.0)
        assertEquals(25.0, cost.insuranceTotal, 0.0)
        assertEquals(100.0, cost.paymentsExcludingInsurance, 0.0)
        assertEquals(160.0, cost.totalCost, 0.0)
        assertEquals(400.0, cost.milesDriven, 0.0)
        assertEquals(40.0, cost.centsPerMile!!, 0.0)
        assertEquals("40.0", formatCentsPerMile(cost.centsPerMile))
    }

    @Test
    fun emptyDataHasZeroTotalsAndNoCentsPerMile() {
        val cost = CostCalculator.calculate(emptyList(), emptyList(), emptyList())

        assertEquals(0.0, cost.fuelTotal, 0.0)
        assertEquals(0.0, cost.maintenanceTotal, 0.0)
        assertEquals(0.0, cost.paidToDate, 0.0)
        assertEquals(0.0, cost.insuranceTotal, 0.0)
        assertEquals(0.0, cost.paymentsExcludingInsurance, 0.0)
        assertEquals(0.0, cost.totalCost, 0.0)
        assertEquals(0.0, cost.milesDriven, 0.0)
        assertNull(cost.centsPerMile)
        assertEquals("—", formatCentsPerMile(cost.centsPerMile))
    }

    @Test
    fun zeroTripMilesKeepsTheCostsAndShowsNoCentsPerMile() {
        val cost = CostCalculator.calculate(
            fillUps = listOf(fillUp(tripMiles = 0.0, gallons = 8.0, pricePerGallon = 3.0, odometer = 5000.0)),
            maintenance = listOf(service(cost = 5.0, odometer = 5000.0)),
            payments = listOf(payment(PaymentType.PURCHASE, 1000.0))
        )

        assertEquals(24.0, cost.fuelTotal, 0.0)
        assertEquals(1029.0, cost.totalCost, 0.0)
        assertEquals(0.0, cost.milesDriven, 0.0)
        assertNull(cost.centsPerMile)
        assertEquals("—", formatCentsPerMile(null))
    }

    @Test
    fun insuranceIsCountedOnceAndOtherPaymentTypesStayOnThePaymentsLine() {
        val cost = CostCalculator.calculate(
            fillUps = emptyList(),
            maintenance = emptyList(),
            payments = listOf(
                payment(PaymentType.PURCHASE, 1000.0),
                payment(PaymentType.DOWN_PAYMENT, 200.0),
                payment(PaymentType.PAYMENT, 100.0),
                payment(PaymentType.OTHER, 10.0),
                payment(PaymentType.INSURANCE, 25.0),
                payment(PaymentType.INSURANCE, 15.0)
            )
        )

        assertEquals(40.0, cost.insuranceTotal, 0.0)
        assertEquals(1310.0, cost.paymentsExcludingInsurance, 0.0)
        assertEquals(1350.0, cost.paidToDate, 0.0)
        assertEquals(1350.0, cost.totalCost, 0.0)
        assertEquals(cost.paymentsExcludingInsurance + cost.insuranceTotal, cost.paidToDate, 0.0)
    }

    @Test
    fun loggedPaymentsStillCountWhenTheCallerKeepsThemForAHiddenTab() {
        val visible = payment(PaymentType.PAYMENT, 80.0)
        val hiddenTabPayment = payment(PaymentType.INSURANCE, 20.0)
        val cost = CostCalculator.calculate(
            fillUps = listOf(fillUp(tripMiles = 100.0, gallons = 1.0, pricePerGallon = 0.0, odometer = null)),
            maintenance = emptyList(),
            payments = listOf(visible, hiddenTabPayment)
        )

        assertEquals(100.0, cost.paidToDate, 0.0)
        assertEquals(100.0, cost.totalCost, 0.0)
        assertEquals(100.0, cost.centsPerMile!!, 0.0)
    }

    @Test
    fun changingTheOdometerDoesNotChangeCentsPerMile() {
        val before = CostCalculator.calculate(
            fillUps = listOf(fillUp(tripMiles = 400.0, gallons = 10.0, pricePerGallon = 3.0, odometer = 1000.0)),
            maintenance = listOf(service(cost = 5.0, odometer = 1100.0)),
            payments = listOf(payment(PaymentType.PAYMENT, 100.0), payment(PaymentType.INSURANCE, 25.0))
        )
        val after = CostCalculator.calculate(
            fillUps = listOf(fillUp(tripMiles = 400.0, gallons = 10.0, pricePerGallon = 3.0, odometer = 88000.0)),
            maintenance = listOf(service(cost = 5.0, odometer = 90000.0)),
            payments = listOf(payment(PaymentType.PAYMENT, 100.0), payment(PaymentType.INSURANCE, 25.0))
        )

        assertEquals(before, after)
        assertEquals(40.0, after.centsPerMile!!, 0.0)
    }

    @Test
    fun nullOdometerTripMilesStillCountAndAZeroTripDoesNotAddMiles() {
        val cost = CostCalculator.calculate(
            fillUps = listOf(
                fillUp(tripMiles = 400.0, gallons = 10.0, pricePerGallon = 3.0, odometer = null),
                fillUp(tripMiles = 0.0, gallons = 2.0, pricePerGallon = 4.0, odometer = 50.0)
            ),
            maintenance = listOf(service(cost = 5.0, odometer = 10.0)),
            payments = listOf(payment(PaymentType.PAYMENT, 100.0), payment(PaymentType.INSURANCE, 25.0))
        )

        assertEquals(38.0, cost.fuelTotal, 0.0)
        assertEquals(168.0, cost.totalCost, 0.0)
        assertEquals(400.0, cost.milesDriven, 0.0)
        assertEquals(42.0, cost.centsPerMile!!, 0.0)
    }

    @Test
    fun centsPerMileIsNotRoundedUntilDisplay() {
        val cost = CostCalculator.calculate(
            fillUps = listOf(fillUp(tripMiles = 3.0, gallons = 0.0, pricePerGallon = 0.0, odometer = 1.0)),
            maintenance = emptyList(),
            payments = listOf(payment(PaymentType.OTHER, 1.0))
        )

        assertEquals(100.0 / 3.0, cost.centsPerMile!!, 0.0)
        assertEquals("33.3", formatCentsPerMile(cost.centsPerMile))
    }

    private fun fillUp(tripMiles: Double, gallons: Double, pricePerGallon: Double, odometer: Double?) = FillUp(
        vehicleId = 1,
        tripMiles = tripMiles,
        gallons = gallons,
        pricePerGallon = pricePerGallon,
        odometer = odometer,
        date = 0L
    )

    private fun service(cost: Double, odometer: Double) = Maintenance(
        vehicleId = 1,
        title = "Install",
        cost = cost,
        odometer = odometer,
        date = 0L,
        type = MaintenanceType.REPAIR
    )

    private fun payment(type: PaymentType, amount: Double) = Payment(
        vehicleId = 1,
        type = type,
        amount = amount,
        date = 0L
    )
}
