package com.example.aiexpensetracker

import com.example.aiexpensetracker.ui.screens.add.evaluateAmountExpression
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountExpressionTest {

    @Test
    fun plainDecimalAndMathExpressionsEvaluateCorrectly() {
        assertEquals(12.50, evaluateAmountExpression("12.50")!!, 0.001)
        assertEquals(20.80, evaluateAmountExpression("12.50+8.30")!!, 0.001)
        assertEquals(38.00, evaluateAmountExpression("50-12")!!, 0.001)
        assertEquals(26.00, evaluateAmountExpression("10+8*2")!!, 0.001)
        assertEquals(15.00, evaluateAmountExpression("45/3")!!, 0.001)
        assertNull(evaluateAmountExpression(""))
    }
}
