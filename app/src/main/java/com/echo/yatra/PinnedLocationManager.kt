package com.echo.yatra

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class PinnedDestination(
    val id: String = "",
    val destination: String = "",
    val location: String = "",
    val imageUrl: String = "",
    val imageRes: Int = 0,
    val rating: String = "",
    val price: String = "",
    val destinationId: String = "",
    val createdAt: Timestamp? = null
)

object PinnedLocationManager {

    private const val PREFS_NAME = "yatra_pinned_prefs"
    private const val KEY_PINNED_SET = "pinned_destinations_set"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isPinned(context: Context, placeName: String): Boolean {
        val set = getPrefs(context).getStringSet(KEY_PINNED_SET, emptySet()) ?: emptySet()
        val key = placeName.trim().lowercase()
        val simplified = key.replace("[^a-z0-9]".toRegex(), "")
        return set.contains(key) || set.any { it.trim().lowercase() == key || it.trim().lowercase().replace("[^a-z0-9]".toRegex(), "") == simplified }
    }

    fun setLocalPinned(context: Context, placeName: String, pinned: Boolean) {
        val prefs = getPrefs(context)
        val set = prefs.getStringSet(KEY_PINNED_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
        val key = placeName.trim().lowercase()
        val simplified = key.replace("[^a-z0-9]".toRegex(), "")
        if (pinned) {
            set.add(key)
        } else {
            set.remove(key)
            set.removeAll {
                it.trim().lowercase() == key ||
                it.trim().lowercase().replace("[^a-z0-9]".toRegex(), "") == simplified
            }
        }
        prefs.edit().putStringSet(KEY_PINNED_SET, set).apply()
    }

    fun togglePin(
        context: Context,
        travel: TravelModel,
        onComplete: (Boolean) -> Unit
    ) {
        val currentlyPinned = isPinned(context, travel.place)
        val newPinned = !currentlyPinned
        travel.isPinned = newPinned

        if (newPinned) {
            setLocalPinned(context, travel.place, true)
            val user = FirebaseAuth.getInstance().currentUser
            val userId = user?.uid ?: "guest_user"
            val slug = travel.place.lowercase().trim().replace("[^a-z0-9_]".toRegex(), "_")
            val docId = "${userId}_pinned_${slug}"

            val db = FirebaseFirestore.getInstance()

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val imgUrl = if (travel.image is String) travel.image as String else ""
                    val imgRes = if (travel.image is Int) travel.image as Int else 0

                    val docData = hashMapOf(
                        "userId" to userId,
                        "destination" to travel.place,
                        "location" to travel.location,
                        "imageUrl" to imgUrl,
                        "imageRes" to imgRes,
                        "rating" to travel.rating,
                        "price" to travel.price,
                        "destinationId" to travel.id,
                        "isPinned" to true,
                        "type" to "pinned",
                        "noteTitle" to "Pinned Location",
                        "noteContent" to "${travel.place}, ${travel.location}",
                        "checklist" to emptyList<String>(),
                        "createdAt" to Timestamp.now()
                    )
                    db.collection("travel_history").document(docId).set(docData, SetOptions.merge()).await()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            onComplete(true)
        } else {
            unpin(context, travel.place) {
                onComplete(false)
            }
        }
    }

    fun unpin(
        context: Context,
        placeName: String,
        documentId: String? = null,
        onComplete: (() -> Unit)? = null
    ) {
        setLocalPinned(context, placeName, false)
        val user = FirebaseAuth.getInstance().currentUser
        val userId = user?.uid ?: "guest_user"
        val slug = placeName.lowercase().trim().replace("[^a-z0-9_]".toRegex(), "_")
        val docId = "${userId}_pinned_${slug}"

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = FirebaseFirestore.getInstance()
                // 1. Delete standard docId
                try {
                    db.collection("travel_history").document(docId).delete().await()
                } catch (_: Exception) {}

                // 2. Delete exact documentId if provided
                if (!documentId.isNullOrBlank()) {
                    try {
                        db.collection("travel_history").document(documentId).delete().await()
                    } catch (_: Exception) {}
                }

                // 3. Clean up any matching documents in travel_history for this user
                if (user != null) {
                    val duplicates = db.collection("travel_history")
                        .whereEqualTo("userId", userId)
                        .get().await()
                    for (doc in duplicates.documents) {
                        val isPinned = doc.getBoolean("isPinned") ?: false
                        val type = doc.getString("type") ?: ""
                        val dest = doc.getString("destination")?.trim() ?: ""
                        val matchesPlace = dest.equals(placeName.trim(), ignoreCase = true)
                        val isPinnedType = isPinned || type == "pinned"
                        if (doc.id == docId || doc.id == documentId || (matchesPlace && isPinnedType)) {
                            try {
                                doc.reference.delete().await()
                            } catch (_: Exception) {}
                        }
                    }
                }

                // 4. Also clean legacy "_pinned_" if present
                try {
                    val legacy = db.collection("travel_history").document("_pinned_").get().await()
                    if (legacy.exists()) {
                        val legacyDest = legacy.getString("destination")
                        if (legacyDest.isNullOrBlank() || legacyDest.equals(placeName, ignoreCase = true)) {
                            legacy.reference.delete().await()
                        }
                    }
                } catch (_: Exception) {}
            } catch (e: Exception) {
                e.printStackTrace()
            }
            CoroutineScope(Dispatchers.Main).launch {
                onComplete?.invoke()
            }
        }
    }

    fun loadPinnedFromFirestore(
        context: Context,
        onComplete: ((Set<String>) -> Unit)? = null
    ) {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            val local = getPrefs(context).getStringSet(KEY_PINNED_SET, emptySet()) ?: emptySet()
            onComplete?.invoke(local)
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val snapshot = FirebaseFirestore.getInstance()
                    .collection("travel_history")
                    .whereEqualTo("userId", user.uid)
                    .whereEqualTo("isPinned", true)
                    .get()
                    .await()

                val placesSet = mutableSetOf<String>()
                for (doc in snapshot.documents) {
                    val dest = doc.getString("destination") ?: ""
                    if (dest.isNotEmpty()) {
                        placesSet.add(dest.trim().lowercase())
                    }
                }
                getPrefs(context).edit().putStringSet(KEY_PINNED_SET, placesSet).apply()
                CoroutineScope(Dispatchers.Main).launch {
                    onComplete?.invoke(placesSet)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                val local = getPrefs(context).getStringSet(KEY_PINNED_SET, emptySet()) ?: emptySet()
                CoroutineScope(Dispatchers.Main).launch {
                    onComplete?.invoke(local)
                }
            }
        }
    }
}
