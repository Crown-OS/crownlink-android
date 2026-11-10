package com.crownos.link.phone

import android.content.Context
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Maps the subscription ids and phone accounts that providers record to SIM slots. */
@Singleton
class SimSlots @Inject constructor(@ApplicationContext private val context: Context) {
    private fun subscriptions(): List<SubscriptionInfo> = try {
        context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty()
    } catch (_: SecurityException) {
        emptyList()
    }

    fun snapshot(): Snapshot = Snapshot(subscriptions())

    class Snapshot(private val subscriptions: List<SubscriptionInfo>) {
        fun ofSubscription(subscriptionId: Int?): Int? =
            subscriptions.firstOrNull { it.subscriptionId == subscriptionId }?.simSlotIndex

        /** `PHONE_ACCOUNT_ID` is the subscription id on most phones and the ICCID on some. */
        fun ofPhoneAccount(accountId: String?): Int? = accountId?.let { id ->
            subscriptions.firstOrNull { info ->
                info.subscriptionId.toString() == id || info.iccId.let { !it.isNullOrEmpty() && id.startsWith(it) }
            }?.simSlotIndex
        }

        fun subscriptionOfSlot(slot: Int): Int? = subscriptions.firstOrNull { it.simSlotIndex == slot }?.subscriptionId
    }
}
