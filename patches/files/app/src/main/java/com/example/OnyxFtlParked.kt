package com.example

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints

internal fun Modifier.onyxParked(parked: Boolean, portraitSize: IntArray): Modifier =
    layout { measurable, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        if (!parked && height > width) {
            portraitSize[0] = width
            portraitSize[1] = height
        }
        val childConstraints = if (parked && portraitSize[0] > 0) {
            Constraints.fixed(portraitSize[0], portraitSize[1])
        } else {
            constraints
        }
        val placeable = measurable.measure(childConstraints)
        layout(width, height) {
            if (!parked) placeable.place(0, 0)
        }
    }
