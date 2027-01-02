package com.example.sayarati.data

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.sayarati.R
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("hasEmail", !currentUser?.email.isNullOrBlank())
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class CarStateDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val carName: String = "سيارتي",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val spd: Long = 0L,
    val acc: Long = 0L,
    val hdg: Long = -1L,
    val recordedAt: Long = 0L,
    val ignition: String = "unknown",
    val engineStartedAt: Long = 0L,
    val parkedAt: Long = 0L,
    val parkedLocation: Map<String, Any>? = null,
    val motionAlertAt: Long = 0L,
    val stolenMode: Boolean = false,
    val stolenActivatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedPinDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val icon: String = "pin",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val recordedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LookSettingsDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val modelId: String = "sedan",
    val colorHex: String = "auto",
    val size: Double = 1.0,
    val rotateCar: Boolean = true,
    val showCone: Boolean = true,
    val opacity: Double = 0.94,
    val tone: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TrailPointDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val spd: Long = 0L,
    val recordedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MeshSightingDoc(
    @DocumentId val id: String = "",
    val tagId: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val spd: Long = 0L,
    val rssi: Long = -70L,
    val reportedAt: Long = 0L,
    val reporterUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConvoyRoomDoc(
    @DocumentId val id: String = "",
    val code: String = "",
    val name: String = "",
    val creatorUid: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConvoyMemberDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val convoyCode: String = "",
    val displayName: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val spd: Long = 0L,
    val hdg: Long = -1L,
    val status: String = "ok",
    val statusNote: String = "",
    val recordedAt: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoadHazardDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val reporterName: String = "",
    val type: String = "bump",
    val note: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val hdg: Long = -1L,
    val convoyCode: String = "",
    val confirmCount: Long = 1L,
    val goneCount: Long = 0L,
    val recordedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlaceReviewDoc(
    @DocumentId val id: String = "",
    val placeKey: String = "",
    val placeName: String = "",
    val categoryId: String = "",
    val userId: String = "",
    val authorName: String = "",
    val rating: Long = 5L,
    val recommended: Boolean = true,
    val comment: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class SayaratiFirestoreRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth: FirebaseAuth?
        get() = runCatching { FirebaseAuth.getInstance() }.getOrNull()
    private val carDocKnownExists = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private fun requireUserId(): String {
        return auth?.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifEmpty { "doc_${System.currentTimeMillis()}" }

    fun observeCarState(carId: String = "primary"): Flow<CarStateDoc?> = flow {
        val uid = requireUserId()
        val safeId = sanitizeId(carId)
        val path = "users/$uid/cars/$safeId"
        emitAll(
            db.collection("users").document(uid).collection("cars").document(safeId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(CarStateDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchCarStateOnce(carId: String = "primary", serverFirst: Boolean = true): Result<CarStateDoc?> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/cars/$carId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(carId)
            val ref = db.collection("users").document(uid).collection("cars").document(safeId)
            docPath = ref.path
            val snap = if (serverFirst) {
                runCatching { ref.get(com.google.firebase.firestore.Source.SERVER).await() }
                    .getOrElse { ref.get().await() }
            } else {
                ref.get().await()
            }
            val doc = if (snap.exists()) {
                snap.toObject(CarStateDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            Result.success(doc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    fun observePins(): Flow<List<SavedPinDoc>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/pins"
        emitAll(
            db.collection("users").document(uid).collection("pins")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SavedPinDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.recordedAt }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeLookSettings(): Flow<LookSettingsDoc?> = flow {
        val uid = requireUserId()
        val path = "users/$uid/settings/look"
        emitAll(
            db.collection("users").document(uid).collection("settings").document("look")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(LookSettingsDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeTrail(limit: Long = 1500L): Flow<List<TrailPointDoc>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/trail"
        emitAll(
            db.collection("users").document(uid).collection("trail")
                .orderBy("recordedAt", Query.Direction.DESCENDING)
                .limit(limit)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TrailPointDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.recordedAt }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertCarState(
        carName: String,
        lat: Double,
        lng: Double,
        spd: Int,
        acc: Int,
        hdg: Int,
        recordedAt: Long,
        ignition: String = "on",
        engineStartedAt: Long = 0L,
        parkedAt: Long = 0L,
        motionAlertAt: Long = 0L,
        parkedLat: Double? = null,
        parkedLng: Double? = null,
        parkedAcc: Int? = null,
        carId: String = "primary"
    ): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/cars/$carId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(carId)
            val safeName = carName.trim().ifEmpty { "سيارتي" }.take(60)
            val safeIgnition = if (ignition in setOf("on", "off", "unknown")) ignition else "unknown"
            val ref = db.collection("users").document(uid).collection("cars").document(safeId)
            docPath = ref.path
            val updateFields = LinkedHashMap<String, Any>().apply {
                put("carName", safeName)
                put("lat", lat.coerceIn(-90.0, 90.0))
                put("lng", lng.coerceIn(-180.0, 180.0))
                put("spd", spd.coerceIn(0, 400).toLong())
                put("acc", acc.coerceIn(0, 10000).toLong())
                put("hdg", hdg.coerceIn(-1, 360).toLong())
                put("recordedAt", recordedAt.coerceAtLeast(0L))
                put("ignition", safeIgnition)
                put("engineStartedAt", engineStartedAt.coerceAtLeast(0L))
                put("parkedAt", parkedAt.coerceAtLeast(0L))
                put("motionAlertAt", motionAlertAt.coerceAtLeast(0L))
                if (parkedLat != null && parkedLng != null && parkedAt > 0L) {
                    put(
                        "parkedLocation",
                        mapOf(
                            "lat" to parkedLat.coerceIn(-90.0, 90.0),
                            "lng" to parkedLng.coerceIn(-180.0, 180.0),
                            "acc" to (parkedAcc ?: acc).coerceIn(0, 10000).toLong(),
                            "parkedAt" to parkedAt.coerceAtLeast(0L)
                        )
                    )
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val createFields = HashMap<String, Any>(updateFields).apply {
                put("userId", uid)
                put("createdAt", FieldValue.serverTimestamp())
            }
            val cacheKey = "$uid/$safeId"
            if (carDocKnownExists.contains(cacheKey)) {
                try {
                    ref.update(updateFields).await()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.NOT_FOUND ||
                        e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                    ) {
                        carDocKnownExists.remove(cacheKey)
                        val exists = runCatching { ref.get().await().exists() }.getOrDefault(false)
                        if (exists) {
                            ref.update(updateFields).await()
                        } else {
                            ref.set(createFields).await()
                        }
                        carDocKnownExists.add(cacheKey)
                    } else {
                        throw e
                    }
                }
            } else {
                val exists = runCatching { ref.get().await().exists() }.getOrDefault(false)
                if (exists) {
                    ref.update(updateFields).await()
                } else {
                    ref.set(createFields).await()
                }
                carDocKnownExists.add(cacheKey)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setStolenMode(
        enabled: Boolean,
        carId: String = "primary",
        fallbackCarName: String = "سيارتي",
        fallbackLat: Double = 0.0,
        fallbackLng: Double = 0.0
    ): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/cars/$carId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(carId)
            val now = System.currentTimeMillis()
            val ref = db.collection("users").document(uid).collection("cars").document(safeId)
            docPath = ref.path
            val activatedAt = if (enabled) now else 0L
            val updateFields = mapOf<String, Any>(
                "stolenMode" to enabled,
                "stolenActivatedAt" to activatedAt,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val exists = runCatching { ref.get().await().exists() }.getOrDefault(false)
            if (exists) {
                ref.update(updateFields).await()
            } else {
                val safeName = fallbackCarName.trim().ifEmpty { "سيارتي" }.take(60)
                val createFields = mapOf<String, Any>(
                    "userId" to uid,
                    "carName" to safeName,
                    "lat" to fallbackLat.coerceIn(-90.0, 90.0),
                    "lng" to fallbackLng.coerceIn(-180.0, 180.0),
                    "spd" to 0L,
                    "acc" to 0L,
                    "hdg" to -1L,
                    "recordedAt" to now,
                    "ignition" to "unknown",
                    "engineStartedAt" to 0L,
                    "parkedAt" to 0L,
                    "motionAlertAt" to 0L,
                    "stolenMode" to enabled,
                    "stolenActivatedAt" to activatedAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(createFields).await()
            }
            carDocKnownExists.add("$uid/$safeId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createPin(
        pinId: String,
        name: String,
        icon: String,
        lat: Double,
        lng: Double,
        recordedAt: Long
    ): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/pins/$pinId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(pinId)
            val safeName = name.trim().ifEmpty { "كشتة" }.take(100)
            val safeIcon = icon.trim().ifEmpty { "pin" }.take(30)
            val safeLat = lat.coerceIn(-90.0, 90.0)
            val safeLng = lng.coerceIn(-180.0, 180.0)
            val ref = db.collection("users").document(uid).collection("pins").document(safeId)
            docPath = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "name" to safeName,
                        "icon" to safeIcon,
                        "lat" to safeLat,
                        "lng" to safeLng,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "name" to safeName,
                        "icon" to safeIcon,
                        "lat" to safeLat,
                        "lng" to safeLng,
                        "recordedAt" to recordedAt.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePin(pinId: String, name: String, icon: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/pins/$pinId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(pinId)
            val safeName = name.trim().ifEmpty { "مكان محفوظ" }.take(100)
            val safeIcon = icon.trim().ifEmpty { "pin" }.take(30)
            val ref = db.collection("users").document(uid).collection("pins").document(safeId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "name" to safeName,
                    "icon" to safeIcon,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePinIcon(pinId: String, icon: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/pins/$pinId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(pinId)
            val safeIcon = icon.trim().ifEmpty { "pin" }.take(30)
            val ref = db.collection("users").document(uid).collection("pins").document(safeId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "icon" to safeIcon,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePin(pinId: String): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/pins/$pinId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(pinId)
            val ref = db.collection("users").document(uid).collection("pins").document(safeId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertLookSettings(car: CarIconConfig, ui: UiAppearance): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/settings/look"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("settings").document("look")
            docPath = ref.path
            val snap = ref.get().await()
            val model = car.modelId.trim().ifEmpty { "sedan" }.take(30)
            val color = car.colorHex.trim().ifEmpty { "auto" }.take(20)
            val sz = car.size.toDouble().coerceIn(0.4, 3.0)
            val op = ui.opacity.toDouble().coerceIn(0.1, 1.0)
            val tn = ui.tone.toDouble().coerceIn(0.0, 1.0)
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "modelId" to model,
                        "colorHex" to color,
                        "size" to sz,
                        "rotateCar" to car.rotate,
                        "showCone" to car.cone,
                        "opacity" to op,
                        "tone" to tn,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "modelId" to model,
                        "colorHex" to color,
                        "size" to sz,
                        "rotateCar" to car.rotate,
                        "showCone" to car.cone,
                        "opacity" to op,
                        "tone" to tn,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendTrailPoint(
        pointId: String,
        lat: Double,
        lng: Double,
        spd: Int,
        recordedAt: Long
    ): Result<Unit> {
        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/trail/$pointId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(pointId)
            val ref = db.collection("users").document(uid).collection("trail").document(safeId)
            docPath = ref.path
            try {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "lat" to lat.coerceIn(-90.0, 90.0),
                        "lng" to lng.coerceIn(-180.0, 180.0),
                        "spd" to spd.coerceIn(0, 400).toLong(),
                        "recordedAt" to recordedAt.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (e: FirebaseFirestoreException) {
                // Trail points are immutable (allow update: if false); if already uploaded, treat as synced!
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                    e.code == FirebaseFirestoreException.Code.ALREADY_EXISTS
                ) {
                    val alreadySynced = runCatching { ref.get().await().exists() }.getOrDefault(false)
                    if (alreadySynced) return Result.success(Unit)
                }
                throw e
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private fun isValidTagId(tagId: String): Boolean =
        tagId.length == 20 && tagId.all { it in '0'..'9' || it in 'a'..'f' }

    fun observeMeshSighting(tagId: String): Flow<MeshSightingDoc?> = flow {
        val uid = requireUserId()
        if (!isValidTagId(tagId)) {
            emit(null)
            return@flow
        }
        val path = "mesh_sightings/$tagId"
        emitAll(
            db.collection("mesh_sightings").document(tagId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(MeshSightingDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun reportMeshSighting(
        tagId: String,
        lat: Double,
        lng: Double,
        spd: Int,
        rssi: Int,
        reportedAt: Long
    ): Result<Unit> {
        if (!isValidTagId(tagId)) return Result.failure(IllegalArgumentException("Invalid mesh tagId"))
        val docPath = "mesh_sightings/$tagId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("mesh_sightings").document(tagId)
            ref.set(
                mapOf(
                    "tagId" to tagId,
                    "lat" to lat.coerceIn(-90.0, 90.0),
                    "lng" to lng.coerceIn(-180.0, 180.0),
                    "spd" to spd.coerceIn(0, 400).toLong(),
                    "rssi" to rssi.coerceIn(-130, 20).toLong(),
                    "reportedAt" to reportedAt.coerceAtLeast(0L),
                    "reporterUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // ---- Convoy / Kashta Group (ميزة القافلة ومجموعات الكشتة) ----
    private fun isValidConvoyCode(code: String): Boolean =
        code.length == 6 && code.all { it in 'A'..'Z' || it in '0'..'9' }

    fun normalizeConvoyCode(raw: String): String =
        raw.trim().uppercase(java.util.Locale.US).filter { it in 'A'..'Z' || it in '0'..'9' }.take(6)

    suspend fun createConvoy(code: String, name: String): Result<ConvoyRoomDoc> {
        val norm = normalizeConvoyCode(code)
        if (!isValidConvoyCode(norm)) return Result.failure(IllegalArgumentException("رمز القافلة يجب أن يكون 6 أحرف أو أرقام"))
        val docPath = "convoys/$norm"
        return try {
            val uid = requireUserId()
            val safeName = name.trim().ifEmpty { "قافلة كشتة" }.take(60)
            val ref = db.collection("convoys").document(norm)
            val existing = ref.get().await()
            if (existing.exists()) {
                return Result.failure(IllegalStateException("الرمز مستخدم بالفعل — جرب رمزاً آخر"))
            }
            ref.set(
                mapOf(
                    "code" to norm,
                    "name" to safeName,
                    "creatorUid" to uid,
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ConvoyRoomDoc(id = norm, code = norm, name = safeName, creatorUid = uid, memberUids = listOf(uid)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinConvoy(code: String): Result<ConvoyRoomDoc> {
        val norm = normalizeConvoyCode(code)
        if (!isValidConvoyCode(norm)) return Result.failure(IllegalArgumentException("أدخل رمز القافلة المكون من 6 أحرف وأرقام"))
        val docPath = "convoys/$norm"
        return try {
            val uid = requireUserId()
            val ref = db.collection("convoys").document(norm)
            val snap = ref.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("ما لقينا قافلة بهذا الرمز ($norm)"))
            }
            val room = snap.toObject(ConvoyRoomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("تعذّر قراءة بيانات القافلة"))
            if (uid !in room.memberUids) {
                if (room.memberUids.size >= 30) {
                    return Result.failure(IllegalStateException("القافلة وصلت للحد الأقصى (30 عضو)"))
                }
                ref.update(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(room.copy(memberUids = (room.memberUids + uid).distinct()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun leaveConvoy(code: String): Result<Unit> {
        val norm = normalizeConvoyCode(code)
        if (!isValidConvoyCode(norm)) return Result.success(Unit)
        val docPath = "convoys/$norm"
        return try {
            val uid = requireUserId()
            val roomRef = db.collection("convoys").document(norm)
            runCatching {
                roomRef.collection("members").document(uid).delete().await()
            }
            runCatching {
                roomRef.update(
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeConvoyRoom(code: String): Flow<ConvoyRoomDoc?> = flow {
        val uid = requireUserId()
        val norm = normalizeConvoyCode(code)
        if (!isValidConvoyCode(norm)) {
            emit(null)
            return@flow
        }
        val path = "convoys/$norm"
        emitAll(
            db.collection("convoys").document(norm)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(ConvoyRoomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeConvoyMembers(code: String): Flow<List<ConvoyMemberDoc>> = flow {
        val uid = requireUserId()
        val norm = normalizeConvoyCode(code)
        if (!isValidConvoyCode(norm)) {
            emit(emptyList())
            return@flow
        }
        val path = "convoys/$norm/members"
        emitAll(
            db.collection("convoys").document(norm).collection("members")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ConvoyMemberDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.recordedAt }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertConvoyMember(
        code: String,
        displayName: String,
        lat: Double,
        lng: Double,
        spd: Int,
        hdg: Int,
        status: String,
        statusNote: String,
        recordedAt: Long
    ): Result<Unit> {
        val norm = normalizeConvoyCode(code)
        if (!isValidConvoyCode(norm)) return Result.failure(IllegalArgumentException("Invalid convoy code"))
        val safeStatus = if (status in setOf("ok", "stop", "stuck", "gather")) status else "ok"
        var docPath = "convoys/$norm/members/${auth?.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("convoys").document(norm).collection("members").document(uid)
            docPath = ref.path
            val safeName = displayName.trim().ifEmpty { "عضو قافلة" }.take(40)
            val safeNote = statusNote.trim().take(80)
            ref.set(
                mapOf(
                    "uid" to uid,
                    "convoyCode" to norm,
                    "displayName" to safeName,
                    "lat" to lat.coerceIn(-90.0, 90.0),
                    "lng" to lng.coerceIn(-180.0, 180.0),
                    "spd" to spd.coerceIn(0, 400).toLong(),
                    "hdg" to hdg.coerceIn(-1, 360).toLong(),
                    "status" to safeStatus,
                    "statusNote" to safeNote,
                    "recordedAt" to recordedAt.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // ─── Shared Community Road Hazards (/road_hazards/{hazardId}) ────────

    fun observeRoadHazards(): Flow<List<RoadHazardDoc>> = flow {
        val uid = requireUserId()
        val path = "road_hazards"
        emitAll(
            db.collection("road_hazards")
                .orderBy("recordedAt", Query.Direction.DESCENDING)
                .limit(500)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoadHazardDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createRoadHazard(
        hazardId: String,
        reporterName: String,
        type: String,
        note: String,
        lat: Double,
        lng: Double,
        hdg: Int,
        convoyCode: String,
        recordedAt: Long
    ): Result<Unit> {
        val safeId = sanitizeId(hazardId)
        val safeType = if (type in setOf("bump", "pothole", "radar", "avg_radar", "sand", "dust", "camel", "flood", "police", "traffic")) type else "bump"
        val normConvoy = normalizeConvoyCode(convoyCode).let { if (isValidConvoyCode(it)) it else "" }
        val docPath = "road_hazards/$safeId"
        return try {
            val uid = requireUserId()
            val safeName = reporterName.trim().ifEmpty { "سائق سيارتي" }.take(40)
            val safeNote = note.trim().take(80)
            db.collection("road_hazards").document(safeId).set(
                mapOf(
                    "userId" to uid,
                    "reporterName" to safeName,
                    "type" to safeType,
                    "note" to safeNote,
                    "lat" to lat.coerceIn(-90.0, 90.0),
                    "lng" to lng.coerceIn(-180.0, 180.0),
                    "hdg" to hdg.coerceIn(-1, 360).toLong(),
                    "convoyCode" to normConvoy,
                    "confirmCount" to 1L,
                    "goneCount" to 0L,
                    "recordedAt" to recordedAt.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun voteRoadHazard(hazardId: String, confirm: Boolean): Result<Unit> {
        val safeId = sanitizeId(hazardId)
        val docPath = "road_hazards/$safeId"
        return try {
            requireUserId()
            val field = if (confirm) "confirmCount" else "goneCount"
            db.collection("road_hazards").document(safeId).update(
                mapOf(
                    field to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRoadHazard(hazardId: String): Result<Unit> {
        val safeId = sanitizeId(hazardId)
        val docPath = "road_hazards/$safeId"
        return try {
            requireUserId()
            db.collection("road_hazards").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ─── Shared Community Place Ratings & Reviews (/place_reviews/{placeKey}_{uid}) ────────

    fun placeKeyOf(name: String, lat: Double, lng: Double): String {
        val normalized = "${name.trim().lowercase(java.util.Locale.US)}|${"%.4f".format(java.util.Locale.US, lat)}|${"%.4f".format(java.util.Locale.US, lng)}"
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        val hex = digest.take(8).joinToString("") { "%02x".format(it) }
        return "p_$hex"
    }

    private fun isValidPlaceKey(key: String): Boolean =
        key.length == 18 && key.startsWith("p_") && key.drop(2).all { it in '0'..'9' || it in 'a'..'f' }

    fun observePlaceReviews(placeKey: String): Flow<List<PlaceReviewDoc>> = flow {
        val uid = requireUserId()
        if (!isValidPlaceKey(placeKey)) {
            emit(emptyList())
            return@flow
        }
        val path = "place_reviews"
        emitAll(
            db.collection("place_reviews")
                .whereEqualTo("placeKey", placeKey)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PlaceReviewDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getPlaceReviewsOnce(placeKey: String): Result<List<PlaceReviewDoc>> {
        if (!isValidPlaceKey(placeKey)) return Result.success(emptyList())
        return try {
            requireUserId()
            val snap = db.collection("place_reviews")
                .whereEqualTo("placeKey", placeKey)
                .limit(50)
                .get()
                .await()
            val list = snap.toObjects(PlaceReviewDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "place_reviews")
            Result.failure(e)
        }
    }

    suspend fun upsertPlaceReview(
        placeKey: String,
        placeName: String,
        categoryId: String,
        authorName: String,
        rating: Int,
        recommended: Boolean,
        comment: String,
        lat: Double,
        lng: Double
    ): Result<Unit> {
        if (!isValidPlaceKey(placeKey)) return Result.failure(IllegalArgumentException("Invalid placeKey"))
        var docPath = "place_reviews/${placeKey}_unauthenticated"
        return try {
            val uid = requireUserId()
            val reviewId = "${placeKey}_$uid"
            val safeName = placeName.trim().ifEmpty { "مكان" }.take(80)
            val safeCat = categoryId.trim().take(30)
            val safeAuthor = authorName.trim().ifEmpty { "عضو سيارتي" }.take(40)
            val safeRating = rating.coerceIn(1, 5).toLong()
            val safeComment = comment.trim().take(140)
            val safeLat = lat.coerceIn(-90.0, 90.0)
            val safeLng = lng.coerceIn(-180.0, 180.0)
            val ref = db.collection("place_reviews").document(reviewId)
            docPath = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "placeName" to safeName,
                        "categoryId" to safeCat,
                        "authorName" to safeAuthor,
                        "rating" to safeRating,
                        "recommended" to recommended,
                        "comment" to safeComment,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "placeKey" to placeKey,
                        "placeName" to safeName,
                        "categoryId" to safeCat,
                        "userId" to uid,
                        "authorName" to safeAuthor,
                        "rating" to safeRating,
                        "recommended" to recommended,
                        "comment" to safeComment,
                        "lat" to safeLat,
                        "lng" to safeLng,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePlaceReview(placeKey: String): Result<Unit> {
        if (!isValidPlaceKey(placeKey)) return Result.failure(IllegalArgumentException("Invalid placeKey"))
        var docPath = "place_reviews/${placeKey}_unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = db.collection("place_reviews").document("${placeKey}_$uid")
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
