package com.valterc.ki2.karoo.views

import io.hammerhead.karooext.models.ViewConfig
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ViewConfigHalfWidthTest {
    private fun config(columns: Int) =
        ViewConfig(gridSize = columns to 30, viewSize = 478 to 260, textSize = 30, alignment = ViewConfig.Alignment.RIGHT)

    @Test
    fun fullWidthGridIsNotHalfWidth() {
        assertFalse(config(60).isHalfWidth)
    }

    @Test
    fun narrowerGridIsHalfWidth() {
        assertTrue(config(30).isHalfWidth)
        assertTrue(config(59).isHalfWidth)
    }
}
