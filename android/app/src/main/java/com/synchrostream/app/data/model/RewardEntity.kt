package com.synchrostream.app.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class RewardSummaryEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pointsBalance: Long = 0L,
    val tier: String = "BRONZE",
    val totalEarned: Long = 0L,
    val totalRedeemed: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
