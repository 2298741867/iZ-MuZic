package com.synchrostream.app.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class StreamingActivityEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val platform: String = "SPOTIFY",
    val trackTitle: String = "",
    val artistName: String = "",
    val playlistName: String = "",
    val durationSeconds: Long = 0L,
    val pointsEarned: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
