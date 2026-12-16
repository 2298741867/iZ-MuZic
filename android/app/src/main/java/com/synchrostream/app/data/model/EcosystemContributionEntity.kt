package com.synchrostream.app.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class EcosystemContributionEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contributionType: String = "KEY_ROTATION_AUDIT",
    val details: String = "",
    val proofHash: String = "",
    val pointsAwarded: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
