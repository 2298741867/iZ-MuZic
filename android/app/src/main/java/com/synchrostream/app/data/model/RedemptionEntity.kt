package com.synchrostream.app.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class RedemptionEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subscriptionTitle: String = "",
    val serviceName: String = "SPOTIFY_PREMIUM",
    val pointsCost: Long = 0L,
    val voucherCode: String = "",
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
