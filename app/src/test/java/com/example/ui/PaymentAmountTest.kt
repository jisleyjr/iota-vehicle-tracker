package com.example.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentAmountTest {
    @Test
    fun acceptsOnlyPositiveFiniteAmounts() {
        assertEquals(10.5, parsePositiveFiniteAmount("10.5")!!, 0.0)
        assertEquals(12.0, parsePositiveFiniteAmount(" 12 ")!!, 0.0)
        assertNull(parsePositiveFiniteAmount(""))
        assertNull(parsePositiveFiniteAmount("0"))
        assertNull(parsePositiveFiniteAmount("-3"))
        assertNull(parsePositiveFiniteAmount("NaN"))
        assertNull(parsePositiveFiniteAmount("Infinity"))
        assertNull(parsePositiveFiniteAmount("-Infinity"))
        assertNull(parsePositiveFiniteAmount("abc"))
    }
}
