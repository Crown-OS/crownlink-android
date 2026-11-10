package com.crownos.link.protocol

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class DragItemKind(val code: Int) {
    companion object {
        val TEXT = DragItemKind(0)
        val IMAGE = DragItemKind(1)
        val FILE = DragItemKind(2)
    }
}

@Serializable
data class DragItem(val kind: DragItemKind, val mime: String, val name: String?, val len: Long)

/** `position` runs along `edge` from `0` to [EDGE_POSITION_MAX]. */
@Serializable
data class DragEnter(val drag: Long, val edge: Edge, val position: Int, val items: List<DragItem>)

@Serializable
data class DragDrop(val drag: Long)

@Serializable
data class DragCancel(val drag: Long)
