package com.crownos.link.protocol

import kotlinx.serialization.Serializable

/** Where a page starts (`cursor` is the previous page's `next`) and how many items it may hold. */
@Serializable
data class PageRequest(val cursor: String?, val limit: Int)

/** Why a request failed; a value this build does not know reads as [FAILED]. */
@Serializable
@JvmInline
value class RequestError(val code: Int) {
    val known: RequestError get() = if (code in UNSUPPORTED.code..FAILED.code) this else FAILED

    companion object {
        val UNSUPPORTED = RequestError(0)
        val PERMISSION_DENIED = RequestError(1)
        val NOT_FOUND = RequestError(2)
        val BUSY = RequestError(3)
        val CANCELLED = RequestError(4)
        val TOO_LARGE = RequestError(5)
        val TIMEOUT = RequestError(6)
        val FAILED = RequestError(7)
    }
}

/** `detail` is for a log on the requester and never carries user data. */
@Serializable
data class RequestFailed(val request: Long, val error: RequestError, val detail: String)

@Serializable
data class RequestDone(val request: Long, val reference: String?)

@Serializable
data class RequestCancel(val request: Long)
