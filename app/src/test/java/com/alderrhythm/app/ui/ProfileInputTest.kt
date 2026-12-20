package com.alderrhythm.app.ui

import com.alderrhythm.app.domain.WeightStock
import com.alderrhythm.app.domain.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileInputTest {
    @Test
    fun parseStockAcceptsValidEntriesDecimalsAndTrailingCommas() {
        assertTrue(parseStock("", WeightUnit.LB).isEmpty())
        assertTrue(parseStock("   ,  ", WeightUnit.KG).isEmpty())

        val kg = parseStock("2.5:2, 5:2, 10:1,", WeightUnit.KG)
        assertEquals(
            listOf(WeightStock(2_500, 2), WeightStock(5_000, 2), WeightStock(10_000, 1)),
            kg,
        )

        val lb = parseStock("5:2, , 10:2 ", WeightUnit.LB)
        assertEquals(
            listOf(WeightStock(WeightUnit.LB.toGrams(5.0), 2), WeightStock(WeightUnit.LB.toGrams(10.0), 2)),
            lb,
        )
    }

    @Test
    fun parseStockRejectsMissingQuantityAndOutOfRangeValues() {
        listOf("10", "5:0", "5:-2", "0:2", "-5:2", "501:1", "5:2:1", "abc:2").forEach { invalid ->
            assertThrows(invalid, IllegalArgumentException::class.java) {
                parseStock(invalid, WeightUnit.KG)
            }
        }
        assertThrows("over 500 kg in lb", IllegalArgumentException::class.java) {
            parseStock("1105:1", WeightUnit.LB)
        }
    }

    @Test
    fun convertWeightsRoundTripsBetweenUnitsWithoutLosingGrams() {
        val originalKg = listOf(WeightStock(2_500, 2), WeightStock(8_000, 1), WeightStock(12_000, 2))
        val textKg = stockText(originalKg, WeightUnit.KG)
        val textLb = convertWeights(textKg, WeightUnit.KG, WeightUnit.LB, counted = true)
        val backToKg = convertWeights(textLb, WeightUnit.LB, WeightUnit.KG, counted = true)
        assertEquals(originalKg, parseStock(backToKg, WeightUnit.KG))

        val trailing = convertWeights("5:2, 10:2, ", WeightUnit.LB, WeightUnit.KG, counted = true)
        assertEquals(2, parseStock(trailing, WeightUnit.KG).size)
    }
}
