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
        return set.contains(placeName.trim().lowercase())
    }

    private fun setLocalPinned(context: Context, placeName: String, pinned: Boolean) {
        val prefs = getPrefs(context)
        val set = prefs.getStringSet(KEY_PINNED_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
        val key = placeName.trim().lowercase()
        if (pinned) {
            set.add(key)
        } else {
            set.remove(key)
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
        setLocalPinned(context, travel.place, newPinned)

        val user = FirebaseAuth.getInstance().currentUser
        val userId = user?.uid ?: "guest_user"
        val slug = travel.place.lowercase().trim().replace(" ", "_")
        val docId = "_pinned_"

        val db = FirebaseFirestore.getInstance()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (newPinned) {
                    val imgUrl = if (travel.image is String) travel.image else ""
                    val imgRes = if (travel.image is Int) travel.image else 0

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
                        "noteContent" to ", ",
                        "checklist" to emptyList<String>(),
                        "createdAt" to Timestamp.now()
                    )
                    db.collection("travel_history").document(docId).set(docData, SetOptions.merge()).await()
                } else {
                    db.collection("travel_history").document(docId).delete().await()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        onComplete(newPinned)
    }

    fun unpin(
        context: Context,
        placeName: String,
        onComplete: () -> Unit
    ) {
        setLocalPinned(context, placeName, false)
        val user = FirebaseAuth.getInstance().currentUser
        val userId = user?.uid ?: "guest_user"
        val slug = placeName.lowercase().trim().replace(" ", "_")
        val docId = "_pinned_"

        CoroutineScope(Dispatchers.IO).launch {
            try {
                FirebaseFirestore.getInstance().collection("travel_history").document(docId).delete().await()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        onComplete()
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
