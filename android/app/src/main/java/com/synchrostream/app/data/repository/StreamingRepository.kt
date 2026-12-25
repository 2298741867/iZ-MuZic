package com.synchrostream.app.data.repository

import android.content.Context
import com.izmuzic.app.R
import com.synchrostream.app.data.model.StreamingActivityEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class StreamingRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    )

    fun observeActivities(userId: String): Flow<List<StreamingActivityEntity>> {
        return db.collection("users")
            .document(userId)
            .collection("streaming_activities")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(StreamingActivityEntity::class.java)
            }
    }

    suspend fun logStreamingSession(
        userId: String,
        platform: String,
        trackTitle: String,
        artistName: String,
        playlistName: String,
        durationSeconds: Long,
        @Suppress("UNUSED_PARAMETER") pointsEarned: Long = 0L
    ): Result<String> {
        return try {
            val activityId = "stream_" + UUID.randomUUID().toString().replace("-", "").take(12)
            val payload = hashMapOf<String, Any>(
                "userId" to userId,
                "platform" to platform,
                "trackTitle" to trackTitle,
                "artistName" to artistName,
                "playlistName" to playlistName,
                "durationSeconds" to durationSeconds,
                "pointsEarned" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.collection("users")
                .document(userId)
                .collection("streaming_activities")
                .document(activityId)
                .set(payload)
                .await()

            Result.success(activityId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
