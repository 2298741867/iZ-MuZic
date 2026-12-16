package com.synchrostream.app.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class ApiKeyEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val keyName: String = "",
    val cloudProvider: String = "AWS",
    val maskedKey: String = "",
    val encryptedKeyPayload: String = "",
    val accessPolicy: String = "READ_ONLY",
    val status: String = "ACTIVE",
    val rotationDays: Long = 30L,
    @ServerTimestamp val lastRotatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
