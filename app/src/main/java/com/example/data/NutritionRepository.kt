package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.EntrySource
import com.example.model.FoodEntry
import com.example.model.MealType
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class NutritionRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) {
            "User must be signed in with Google before accessing Firestore."
        }
        return uid
    }

    fun observeUserProfile(userId: String): Flow<UserProfile> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: UserProfile(userId = userId)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeFoodEntries(userId: String): Flow<List<FoodEntry>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/foodEntries"
        emitAll(
            db.collection("users").document(userId).collection("foodEntries")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FoodEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(userId: String): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "dailyGoal" to 2000L,
                    "proteinGoal" to 120L,
                    "carbsGoal" to 250L,
                    "fatGoal" to 65L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateGoals(
        userId: String,
        dailyGoal: Long,
        proteinGoal: Long,
        carbsGoal: Long,
        fatGoal: Long
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(dailyGoal in 500L..10000L) { "Daily goal must be between 500 and 10,000 kcal." }
            require(proteinGoal in 0L..1000L) { "Protein goal must be between 0 and 1,000 g." }
            require(carbsGoal in 0L..2000L) { "Carbs goal must be between 0 and 2,000 g." }
            require(fatGoal in 0L..1000L) { "Fat goal must be between 0 and 1,000 g." }

            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                docRef.update(
                    mapOf(
                        "dailyGoal" to dailyGoal,
                        "proteinGoal" to proteinGoal,
                        "carbsGoal" to carbsGoal,
                        "fatGoal" to fatGoal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "dailyGoal" to dailyGoal,
                        "proteinGoal" to proteinGoal,
                        "carbsGoal" to carbsGoal,
                        "fatGoal" to fatGoal,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addFoodEntries(userId: String, entries: List<FoodEntry>): Result<Unit> {
        val collectionPath = "users/$userId/foodEntries"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(entries.isNotEmpty()) { "At least one food item is required." }

            val batch = db.batch()
            val collectionRef = db.collection("users").document(uid).collection("foodEntries")

            entries.forEach { entry ->
                val trimmedName = entry.name.trim()
                require(trimmedName.length in 1..100) {
                    "Food name must be 1 to 100 characters."
                }
                require(entry.calories in 0L..10000L) {
                    "Calories must be between 0 and 10,000 kcal."
                }
                require(entry.protein in 0.0..2000.0 && entry.carbs in 0.0..2000.0 && entry.fat in 0.0..2000.0) {
                    "Macros must be between 0 and 2,000 g."
                }
                require(DATE_REGEX.matches(entry.date)) {
                    "Date must use YYYY-MM-DD format."
                }
                val mealType = MealType.fromRaw(entry.mealType).name
                val source = EntrySource.fromRaw(entry.source).name

                val docRef = collectionRef.document()
                val payload = mapOf(
                    "userId" to uid,
                    "name" to trimmedName,
                    "calories" to entry.calories,
                    "protein" to entry.protein,
                    "carbs" to entry.carbs,
                    "fat" to entry.fat,
                    "date" to entry.date,
                    "mealType" to mealType,
                    "source" to source,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(docRef, payload)
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, collectionPath)
            Result.failure(e)
        }
    }

    suspend fun updateFoodEntry(
        userId: String,
        entryId: String,
        name: String,
        calories: Long,
        protein: Double,
        carbs: Double,
        fat: Double,
        date: String,
        mealType: MealType
    ): Result<Unit> {
        val docPath = "users/$userId/foodEntries/$entryId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(entryId.isNotBlank()) { "Entry ID must not be blank." }
            val trimmedName = name.trim()
            require(trimmedName.length in 1..100) { "Food name must be 1 to 100 characters." }
            require(calories in 0L..10000L) { "Calories must be between 0 and 10,000 kcal." }
            require(protein in 0.0..2000.0 && carbs in 0.0..2000.0 && fat in 0.0..2000.0) {
                "Macros must be between 0 and 2,000 g."
            }
            require(DATE_REGEX.matches(date)) { "Date must use YYYY-MM-DD format." }

            val docRef = db.collection("users").document(uid)
                .collection("foodEntries").document(entryId)
            docRef.update(
                mapOf(
                    "name" to trimmedName,
                    "calories" to calories,
                    "protein" to protein,
                    "carbs" to carbs,
                    "fat" to fat,
                    "date" to date,
                    "mealType" to mealType.name,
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

    suspend fun deleteFoodEntry(userId: String, entryId: String): Result<Unit> {
        val docPath = "users/$userId/foodEntries/$entryId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(entryId.isNotBlank()) { "Entry ID must not be blank." }
            db.collection("users").document(uid)
                .collection("foodEntries").document(entryId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private companion object {
        val DATE_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
    }
}
