package com.notifyme.app.ui

import com.notifyme.app.ui.common.OffsetUnit
import com.notifyme.app.ui.common.describeOffset
import com.notifyme.app.ui.common.formatMoney
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class FormattingTest {
    @Test fun offsetsUseTheLargestExactUnit() {
        assertEquals(OffsetUnit.AT_DUE to 0, describeOffset(0))
        assertEquals(OffsetUnit.DAYS to 7, describeOffset(10080))
        assertEquals(OffsetUnit.DAYS to 1, describeOffset(1440))
        assertEquals(OffsetUnit.HOURS to 2, describeOffset(120))
        assertEquals(OffsetUnit.MINUTES to 90, describeOffset(90))
    }

    @Test fun moneyUsesMinorUnitsAndCurrencyDecimals() {
        assertEquals("125.00 ETB", formatMoney(12_500, "ETB", Locale.US))
        assertEquals("500 JPY", formatMoney(500, "JPY", Locale.US))
    }
}
