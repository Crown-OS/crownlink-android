package com.crownos.link.capture.sketch

/** `pressure` is 0..1; input without pressure records 1. */
data class InkPoint(val x: Float, val y: Float, val pressure: Float)

data class InkStroke(val points: List<InkPoint>, val argb: Int, val width: Float)

/** The strokes of a sketch with their undo history; every change returns a new value. */
data class Sketch(val strokes: List<InkStroke> = emptyList(), private val undone: List<InkStroke> = emptyList()) {
    val canUndo: Boolean get() = strokes.isNotEmpty()
    val canRedo: Boolean get() = undone.isNotEmpty()

    fun add(stroke: InkStroke): Sketch = if (stroke.points.isEmpty()) this else Sketch(strokes + stroke)

    fun undo(): Sketch = if (canUndo) Sketch(strokes.dropLast(1), undone + strokes.last()) else this

    fun redo(): Sketch = if (canRedo) Sketch(strokes + undone.last(), undone.dropLast(1)) else this
}
