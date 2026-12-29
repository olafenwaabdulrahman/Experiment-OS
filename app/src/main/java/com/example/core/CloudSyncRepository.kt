package com.example.core

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class FirestoreOpType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(exception: Throwable, operationType: FirestoreOpType, @Suppress("UNUSED_PARAMETER") path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val code = (rootError as? FirebaseFirestoreException)?.code?.name ?: "CLOUD_ERROR"
    // Sanitized log: never emits user email, UID, provider data, or internal Firestore paths/rules
    Log.w("CloudSync", "Cloud ${operationType.value} request failed ($code)")
    return code
}

class CloudSyncRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
    private val auth get() = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Sign in with Google to use cloud backup.")

    private fun isFirebaseReady(): Boolean =
        try {
            FirebaseApp.getApps(appContext).isNotEmpty()
        } catch (_: Exception) {
            false
        }

    private fun requireFirebaseReady(): Result<Unit> =
        if (isFirebaseReady()) {
            Result.success(Unit)
        } else {
            Result.failure(
                IllegalStateException("Firebase is not configured in this APK build. Add GOOGLE_SERVICES_JSON secret in GitHub Actions and rebuild.")
            )
        }

    /**
     * Fetches ALL pending OS delta updates strictly newer than [installedVersionCode],
     * sorted from OLDEST to NEWEST so skipped intermediate versions (e.g. 1.5 -> 1.6 -> 1.7 -> 2.0)
     * are downloaded and applied in order.
     */
    suspend fun fetchPendingOsUpdates(installedVersionCode: Int): Result<List<OsUpdateInfo>> {
        val ready = requireFirebaseReady()
        if (ready.isFailure) return Result.failure(ready.exceptionOrNull()!!)
        val path = "os_updates"
        return try {
            val snapshot = db.collection(path)
                .whereGreaterThan("versionCode", installedVersionCode.toLong())
                .orderBy("versionCode", Query.Direction.ASCENDING)
                .limit(20)
                .get()
                .await()
            val pending = snapshot.documents
                .mapNotNull { it.toObject(FirestoreOsUpdate::class.java) }
                .filter { it.versionCode.toInt() > installedVersionCode }
                .sortedBy { it.versionCode }
                .map { dto ->
                    OsUpdateInfo(
                        id = dto.id,
                        versionName = dto.versionName.ifBlank { "Experiment OS v${dto.versionCode}" },
                        versionCode = dto.versionCode.toInt(),
                        channel = dto.channel.ifBlank { "stable" },
                        changelog = dto.changelog.ifBlank { "Incremental fixes and improvements." },
                        updateAvailable = true,
                        isDelta = dto.isDelta,
                        baseVersionCode = dto.baseVersionCode.toInt(),
                        isZipped = dto.isZipped,
                        chunkCount = dto.chunkCount.toInt().coerceIn(0, 50),
                        payloadSizeBytes = dto.payloadSizeBytes.coerceAtLeast(0L),
                        sha256 = dto.sha256,
                        downloadUrl = dto.downloadUrl
                    )
                }
            Result.success(pending)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOpType.LIST, path)
            Result.failure(e)
        }
    }

    /**
     * Fetches all Base64 ZIP chunks for a delta update (> 1 MB split across chunk docs).
     */
    suspend fun fetchUpdateChunks(updateId: String, expectedCount: Int): Result<List<FirestoreOsUpdateChunk>> {
        val ready = requireFirebaseReady()
        if (ready.isFailure) return Result.failure(ready.exceptionOrNull()!!)
        val safeCount = expectedCount.coerceIn(1, 50)
        val path = "os_updates/$updateId/chunks"
        return try {
            val snapshot = db.collection("os_updates")
                .document(updateId)
                .collection("chunks")
                .orderBy("index", Query.Direction.ASCENDING)
                .limit(safeCount.toLong())
                .get()
                .await()
            val chunks = snapshot.documents
                .mapNotNull { it.toObject(FirestoreOsUpdateChunk::class.java) }
                .sortedBy { it.index }
            Result.success(chunks)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOpType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun checkForOsUpdates(installedVersionCode: Int): Result<OsUpdateInfo> {
        return fetchPendingOsUpdates(installedVersionCode).map { list ->
            list.lastOrNull() ?: OsUpdateInfo(
                versionName = UpdateCleanupManager.CURRENT_VERSION_NAME,
                versionCode = installedVersionCode,
                channel = "stable",
                changelog = "You are running the latest Experiment OS build.",
                updateAvailable = false
            )
        }
    }

    suspend fun uploadBackup(payloadJson: String, itemCount: Int): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docPath = "users/$uid/backups/latest"
        return try {
            require(payloadJson.length <= 890_000) {
                "Backup exceeds 890 KB Firestore document limit. Keep large media inside local ZIP Vault."
            }
            val ref = db.collection("users").document(uid).collection("backups").document("latest")
            val existing = ref.get().await()
            val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".take(120)
            val versionTag = UpdateCleanupManager.CURRENT_VERSION_NAME.take(40)
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "deviceName" to deviceName,
                        "appVersion" to versionTag,
                        "payloadJson" to payloadJson,
                        "itemCount" to itemCount.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "deviceName" to deviceName,
                        "appVersion" to versionTag,
                        "payloadJson" to payloadJson,
                        "itemCount" to itemCount.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOpType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun downloadLatestBackup(): Result<FirestoreUserBackup> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docPath = "users/$uid/backups/latest"
        return try {
            val snap = db.collection("users").document(uid)
                .collection("backups").document("latest")
                .get()
                .await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("No cloud backup found for this account yet."))
            }
            val backup = snap.toObject(
                FirestoreUserBackup::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Backup document could not be read."))
            Result.success(backup)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOpType.GET, docPath)
            Result.failure(e)
        }
    }
}
