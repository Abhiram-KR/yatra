package com.echo.yatra

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.view.View
import android.widget.ImageView

object NavigationUtils {

    private val COLOR_ACTIVE   = Color.parseColor("#EBB207")   // Vibrant Yellow  (active tab)
    private val COLOR_INACTIVE = Color.parseColor("#3B6BB8")   // Soft Blue        (inactive tab)

    fun setupBottomNavigation(activity: Activity, rootView: View) {
        val ivHome     = rootView.findViewById<ImageView>(R.id.ivHome)
        val ivMenu     = rootView.findViewById<ImageView>(R.id.ivMenu)
        val ivLocation = rootView.findViewById<ImageView>(R.id.ivLocation)

        // ── Apply active tint for current screen ──────────────────────────────
        when (activity) {
            is Dashboard       -> {
                ivHome?.setColorFilter(COLOR_ACTIVE)
                ivMenu?.setColorFilter(COLOR_INACTIVE)
                ivLocation?.setColorFilter(COLOR_INACTIVE)
            }
            is TripPlanActivity, is ItinerarySearchActivity -> {
                ivHome?.setColorFilter(COLOR_INACTIVE)
                ivMenu?.setColorFilter(COLOR_ACTIVE)
                ivLocation?.setColorFilter(COLOR_INACTIVE)
            }
            is EarthViewActivity -> {
                ivHome?.setColorFilter(COLOR_INACTIVE)
                ivMenu?.setColorFilter(COLOR_INACTIVE)
                ivLocation?.setColorFilter(COLOR_ACTIVE)
            }
            else -> {
                ivHome?.setColorFilter(COLOR_INACTIVE)
                ivMenu?.setColorFilter(COLOR_INACTIVE)
                ivLocation?.setColorFilter(COLOR_INACTIVE)
            }
        }

        // ── Click handlers — NO transition animation so the bar stays frozen ──
        ivHome?.setOnClickListener {
            if (activity !is Dashboard) {
                val intent = Intent(activity, Dashboard::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                activity.startActivity(intent)
                applyNoAnimation(activity)
            }
        }

        ivMenu?.setOnClickListener {
            if (activity is ItinerarySearchActivity) {
                return@setOnClickListener
            }
            if (activity is Dashboard) {
                // When directly pressed from dashboard, show destination search before calendar
                val intent = Intent(activity, ItinerarySearchActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                activity.startActivity(intent)
                applyNoAnimation(activity)
            } else if (activity !is DateSelectionActivity &&
                activity !is CategorySelectionActivity &&
                activity !is TripPlanActivity) {
                if (activity is DestinationDetailsActivity) {
                    val intent = Intent(activity, DateSelectionActivity::class.java)
                    intent.putExtra("DESTINATION_NAME", activity.getDestinationName())
                    activity.getDestinationImageUrl()?.let {
                        intent.putExtra("DESTINATION_IMAGE_URL", it)
                    }
                    intent.putExtra("DESTINATION_PRICE", activity.getDestinationPrice())
                    intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    activity.startActivity(intent)
                    applyNoAnimation(activity)
                } else {
                    val destName = activity.intent.getStringExtra("DESTINATION_NAME")
                    if (!destName.isNullOrBlank()) {
                        val intent = Intent(activity, DateSelectionActivity::class.java)
                        intent.putExtra("DESTINATION_NAME", destName)
                        activity.intent.getStringExtra("DESTINATION_IMAGE_URL")?.let {
                            intent.putExtra("DESTINATION_IMAGE_URL", it)
                        }
                        activity.intent.getStringExtra("DESTINATION_PRICE")?.let {
                            intent.putExtra("DESTINATION_PRICE", it)
                        }
                        intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                        activity.startActivity(intent)
                        applyNoAnimation(activity)
                    } else {
                        val intent = Intent(activity, ItinerarySearchActivity::class.java)
                        intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                        activity.startActivity(intent)
                        applyNoAnimation(activity)
                    }
                }
            }
        }

        ivLocation?.setOnClickListener {
            if (activity !is EarthViewActivity) {
                val intent = Intent(activity, EarthViewActivity::class.java)
                if (activity is DestinationDetailsActivity) {
                    intent.putExtra("DESTINATION_NAME", activity.getDestinationName())
                    val (lat, lng) = activity.getDestinationCoordinates()
                    intent.putExtra("LATITUDE", lat)
                    intent.putExtra("LONGITUDE", lng)
                } else {
                    val dest = activity.intent.getStringExtra("DESTINATION_NAME")
                    if (!dest.isNullOrBlank()) {
                        intent.putExtra("DESTINATION_NAME", dest)
                        intent.putExtra("LATITUDE", activity.intent.getDoubleExtra("LATITUDE", 0.0))
                        intent.putExtra("LONGITUDE", activity.intent.getDoubleExtra("LONGITUDE", 0.0))
                    }
                }
                intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                activity.startActivity(intent)
                applyNoAnimation(activity)
            }
        }
    }

    private fun applyNoAnimation(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(0, 0)
        }
    }
}
