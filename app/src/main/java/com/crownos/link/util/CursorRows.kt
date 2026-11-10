package com.crownos.link.util

import android.database.Cursor

/** The rows of a cursor, read lazily; the caller closes the cursor once done. */
fun <T> Cursor.rows(read: (Cursor) -> T): Sequence<T> = generateSequence { if (moveToNext()) read(this) else null }

fun Cursor.long(column: String): Long = getLong(getColumnIndexOrThrow(column))

fun Cursor.int(column: String): Int = getInt(getColumnIndexOrThrow(column))

fun Cursor.stringOrNull(column: String): String? = getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getString)

fun Cursor.intOrNull(column: String): Int? = getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getInt)

fun Cursor.longOrNull(column: String): Long? = getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getLong)

/** `?, ?, ?` for an `IN (…)` clause of `count` arguments. */
fun placeholders(count: Int): String = List(count) { "?" }.joinToString(", ")
