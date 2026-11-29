package com.example.data.payments

import com.example.data.model.FillUp
import com.example.data.model.Maintenance
import com.example.data.model.Payment
import com.example.data.model.PaymentType
import java.math.BigDecimal
import java.math.RoundingMode

data class OwnershipCost(
    val fuelTotal: Double = 0.0,
    val maintenanceTotal: Double = 0.0,
    val paidToDate: Double = 0.0,
    val insuranceTotal: Double = 0.0,
    val paymentsExcludingInsurance: Double = 0.0,
    val totalCost: Double = 0.0,
    val milesDriven: Double = 0.0,
    val centsPerMile: Double? = null
)

/**
 * Ownership cost from logged rows only. Miles are the sum of fill-up trip miles; odometer
 * readings are not used. [OwnershipCost.centsPerMile] is null when that sum is zero, which the
 * UI shows as "—". The value is not rounded; [formatCentsPerMile] rounds for display.
 */
object CostCalculator {
    fun calculate(
        fillUps: List<FillUp>,
        maintenance: List<Maintenance>,
        payments: List<Payment>
    ): OwnershipCost {
        val fuelTotal = fillUps.sumOf { it.gallons * it.pricePerGallon }
        val maintenanceTotal = maintenance.sumOf { it.cost }
        val paidToDate = payments.sumOf { it.amount }
        val insuranceTotal = payments
            .filter { it.type == PaymentType.INSURANCE }
            .sumOf { it.amount }
        val milesDriven = fillUps.sumOf { it.tripMiles }
        val totalCost = fuelTotal + maintenanceTotal + paidToDate
        return OwnershipCost(
            fuelTotal = fuelTotal,
            maintenanceTotal = maintenanceTotal,
            paidToDate = paidToDate,
            insuranceTotal = insuranceTotal,
            paymentsExcludingInsurance = paidToDate - insuranceTotal,
            totalCost = totalCost,
            milesDriven = milesDriven,
            centsPerMile = if (milesDriven == 0.0) null else 100.0 * totalCost / milesDriven
        )
    }
}

fun formatCentsPerMile(centsPerMile: Double?): String {
    if (centsPerMile == null) return "—"
    return BigDecimal.valueOf(centsPerMile).setScale(1, RoundingMode.HALF_UP).toPlainString()
}
