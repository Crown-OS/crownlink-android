package com.crownos.link.files

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** The one ffsp engine this phone runs at a time, shared by receiving and pushing files. */
@Singleton
class FfspSlot @Inject constructor() {
    private val held = MutableStateFlow(false)

    fun tryAcquire(): Boolean = held.compareAndSet(expect = false, update = true)

    suspend fun acquire() {
        while (!tryAcquire()) held.first { !it }
    }

    fun release() {
        held.value = false
    }
}
