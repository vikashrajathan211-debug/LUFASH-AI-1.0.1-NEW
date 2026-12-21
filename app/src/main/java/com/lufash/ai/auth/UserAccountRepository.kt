package com.lufash.ai.auth

import android.content.Context
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.lufash.ai.R
import com.lufash.ai.model.VideoCreation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.io.IOException

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val guestIdMigrated: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudCreation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val prompt: String = "",
    val modelName: String = "",
    val providerName: String = "",
    val aspectRatio: String = "",
    val resolution: String = "",
    val durationSeconds: Int = 0,
    val videoUrl: String? = null,
    val source: String = "cloud",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

sealed interface CloudSyncResult<out T> {
    data class Success<T>(val data: T) : CloudSyncResult<T>
    data class Error(val message: String) : CloudSyncResult<Nothing>
}

/**
 * Owner-isolated Firestore repository targeting the exact provisioned named database ID
 * from res/values/firebase_applet_config.xml. Strictly matches firestore.rules field sets,
 * bounds, immutability checks, and ID patterns.
 */
class UserAccountRepository(context: Context) {

    private val databaseId: String = context.applicationContext.getString(R.string.firestore_database_id)
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(databaseId)

    private fun usersCollection() = firestore.collection("users")

    private fun sanitizeDocId(raw: String, fallbackPrefix: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").trim('_')
        val candidate = if (cleaned.isNotEmpty()) cleaned else "${fallbackPrefix}_${System.currentTimeMillis()}"
        return candidate.take(128)
    }

    private fun sanitizeHttpsUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.startsWith("https://", ignoreCase = true) && trimmed.length <= 1000) {
            trimmed
        } else {
            null
        }
    }

    /**
     * Creates or updates /users/{uid} preserving immutable userId & createdAt fields.
     */
    suspend fun upsertProfile(user: FirebaseUser): CloudSyncResult<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        val docRef = usersCollection().document(uid)
        val safeName = (user.displayName?.trim().takeUnless { it.isNullOrEmpty() } ?: "Google User").take(120)
        val safeEmail = user.email?.trim().orEmpty().take(200)
        val safePhotoUrl = sanitizeHttpsUrl(user.photoUrl?.toString())

        return try {
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createData = hashMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (safePhotoUrl != null) {
                    createData["photoUrl"] = safePhotoUrl
                }
                docRef.set(createData).await()
            } else {
                val updateData = hashMapOf<String, Any>(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (safePhotoUrl != null) {
                    updateData["photoUrl"] = safePhotoUrl
                }
                docRef.update(updateData).await()
            }
            CloudSyncResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CloudSyncResult.Error(handleFirestoreError(e, OperationType.WRITE, path))
        }
    }

    /**
     * Observes the authenticated user's profile with estimated server timestamps.
     */
    fun observeProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        val path = "users/$uid"
        val listener = usersCollection().document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, path)
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot == null || !snapshot.exists()) {
                    trySend(null)
                    return@addSnapshotListener
                }
                val profile = UserProfile(
                    id = snapshot.id,
                    userId = snapshot.getString("userId").orEmpty(),
                    displayName = snapshot.getString("displayName").orEmpty(),
                    email = snapshot.getString("email").orEmpty(),
                    photoUrl = snapshot.getString("photoUrl"),
                    guestIdMigrated = snapshot.getString("guestIdMigrated"),
                    createdAt = snapshot.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    updatedAt = snapshot.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                )
                trySend(profile)
            }
        awaitClose { listener.remove() }
    }

    /**
     * Observes owner-isolated creations under /users/{uid}/creations.
     */
    fun observeCreations(uid: String): Flow<List<CloudCreation>> = callbackFlow {
        val path = "users/$uid/creations"
        val listener = usersCollection().document(uid)
            .collection("creations")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val items = snapshot?.documents.orEmpty().map { doc ->
                    CloudCreation(
                        id = doc.id,
                        userId = doc.getString("userId").orEmpty(),
                        title = doc.getString("title").orEmpty(),
                        prompt = doc.getString("prompt").orEmpty(),
                        modelName = doc.getString("modelName").orEmpty(),
                        providerName = doc.getString("providerName").orEmpty(),
                        aspectRatio = doc.getString("aspectRatio").orEmpty(),
                        resolution = doc.getString("resolution").orEmpty(),
                        durationSeconds = (doc.getLong("durationSeconds") ?: 0L).toInt(),
                        videoUrl = doc.getString("videoUrl"),
                        source = doc.getString("source").orEmpty(),
                        createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                        updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    )
                }
                trySend(items)
            }
        awaitClose { listener.remove() }
    }

    /**
     * Explicitly migrates local guest creations into the newly authenticated Google account
     * ONLY after the user approves the GuestMigrationDialog. Omits the @DocumentId `id` field
     * and strips null optional fields so payloads strictly satisfy firestore.rules.
     */
    suspend fun migrateGuestHistoryToAccount(
        uid: String,
        guestId: String,
        localCreations: List<VideoCreation>,
    ): CloudSyncResult<Int> {
        val safeGuestId = guestId.trim().take(64)
        val path = "users/$uid/creations"
        val creationsCol = usersCollection().document(uid).collection("creations")
        val eligible = localCreations.take(40)

        return try {
            val batch = firestore.batch()
            eligible.forEachIndexed { index, creation ->
                val docId = sanitizeDocId(creation.id, "migrated_$index")
                val docRef = creationsCol.document(docId)
                val safeTitle = creation.title.ifBlank { "Untitled Video" }.take(160)
                val safePrompt = creation.prompt.take(2000)
                val safeModel = creation.engineName.ifBlank { "Lufash Studio" }.take(120)
                val safeRatio = creation.aspectRatio.label.take(20)
                val safeRes = creation.resolution.label.take(20)
                val safeDuration = creation.durationSeconds.coerceIn(0, 300)
                val safeVideoUrl = creation.videoUrl.trim().takeIf {
                    it.isNotEmpty() && it.length <= 2000
                }

                val payload = hashMapOf<String, Any>(
                    "userId" to uid,
                    "title" to safeTitle,
                    "prompt" to safePrompt,
                    "modelName" to safeModel,
                    "providerName" to "Guest Migration",
                    "aspectRatio" to safeRatio,
                    "resolution" to safeRes,
                    "durationSeconds" to safeDuration,
                    "source" to "guest_migration",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (safeVideoUrl != null) {
                    payload["videoUrl"] = safeVideoUrl
                }
                batch.set(docRef, payload)
            }

            // Record guestIdMigrated on the owner's profile document
            val profileUpdate = hashMapOf<String, Any>(
                "guestIdMigrated" to safeGuestId,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            batch.update(usersCollection().document(uid), profileUpdate)

            batch.commit().await()
            CloudSyncResult.Success(eligible.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            CloudSyncResult.Error("Offline or network error while migrating guest history. Local copies remain safe.")
        } catch (e: Exception) {
            CloudSyncResult.Error(handleFirestoreError(e, OperationType.WRITE, path))
        }
    }
}
