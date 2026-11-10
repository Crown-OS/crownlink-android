package com.crownos.link.permissions

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** Ticks whenever the user may have granted or revoked a permission, so watchers can look again. */
@Singleton
class PermissionChanges @Inject constructor() {
    private val versionState = MutableStateFlow(0L)
    val version: StateFlow<Long> = versionState.asStateFlow()

    fun changed() = versionState.update { it + 1 }
}
