package com.echo.yatra.utils

import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.echo.yatra.R

object ImageUtils {

    private const val TAG = "ImageUtils"

    /**
     * Resolves any destination image source (Int resource ID, HTTP/HTTPS URL, android.resource:// URI,
     * file:///android_asset/ URI, plain drawable name, or local asset path) and loads it into an ImageView.
     */
    fun loadDestinationImage(
        imageView: ImageView,
        imageSource: Any?,
        placeholderRes: Int = R.drawable.placeholder,
        centerCrop: Boolean = true
    ) {
        val context = imageView.context ?: return

        if (imageSource == null) {
            imageView.setImageResource(placeholderRes)
            return
        }

        // 1. Direct Integer resource ID (e.g. R.drawable.place1)
        if (imageSource is Int) {
            if (imageSource != 0) {
                var request = Glide.with(context)
                    .load(imageSource)
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .placeholder(placeholderRes)
                    .error(placeholderRes)
                if (centerCrop) request = request.centerCrop()
                request.into(imageView)
            } else {
                imageView.setImageResource(placeholderRes)
            }
            return
        }

        val raw = imageSource.toString().trim()
        if (raw.isEmpty()) {
            imageView.setImageResource(placeholderRes)
            return
        }

        // 2. HTTP / HTTPS web URLs
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            var request = Glide.with(context)
                .load(raw)
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .placeholder(placeholderRes)
                .error(placeholderRes)
            if (centerCrop) request = request.centerCrop()
            request.into(imageView)
            return
        }

        // 3. Android Resource URI (resolve to direct integer resource ID to avoid Glide UriLoader failures)
        if (raw.startsWith("android.resource://", ignoreCase = true)) {
            val resName = raw.substringAfterLast("/")
            val resId = if (resName.isNotEmpty() && resName.all { it.isDigit() }) {
                resName.toIntOrNull() ?: 0
            } else {
                context.resources.getIdentifier(resName.lowercase(), "drawable", context.packageName)
            }
            if (resId != 0) {
                var request = Glide.with(context)
                    .load(resId)
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .placeholder(placeholderRes)
                    .error(placeholderRes)
                if (centerCrop) request = request.centerCrop()
                request.into(imageView)
                return
            }
        }

        // 4. Asset URI, Device Content/File URI
        if (raw.startsWith("file:///android_asset/", ignoreCase = true) ||
            raw.startsWith("content://", ignoreCase = true) ||
            raw.startsWith("file://", ignoreCase = true)
        ) {
            var request = Glide.with(context)
                .load(Uri.parse(raw))
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .placeholder(placeholderRes)
                .error(placeholderRes)
            if (centerCrop) request = request.centerCrop()
            request.into(imageView)
            return
        }

        // 4. Resolve drawable name (e.g., "ajanta_ellora", "drawable/ajanta_ellora", or filename from PC path)
        var cleanName = raw.substringAfterLast("/").substringAfterLast("\\")
        if (cleanName.contains(".")) {
            cleanName = cleanName.substringBeforeLast(".")
        }
        cleanName = cleanName.lowercase().replace(" ", "_").replace("-", "_")

        // Check if matching drawable resource exists in res/drawable
        val resId = context.resources.getIdentifier(cleanName, "drawable", context.packageName)
        if (resId != 0) {
            var request = Glide.with(context)
                .load(resId)
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .placeholder(placeholderRes)
                .error(placeholderRes)
            if (centerCrop) request = request.centerCrop()
            request.into(imageView)
            return
        }

        // 5. Check if matching asset exists in assets/images/
        try {
            val fileName = raw.substringAfterLast("/").substringAfterLast("\\")
            val assetList = context.assets.list("images") ?: emptyArray()
            val matchedAsset = assetList.find { it.equals(fileName, ignoreCase = true) || it.startsWith(cleanName, ignoreCase = true) }
            if (matchedAsset != null) {
                var request = Glide.with(context)
                    .load(Uri.parse("file:///android_asset/images/$matchedAsset"))
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .placeholder(placeholderRes)
                    .error(placeholderRes)
                if (centerCrop) request = request.centerCrop()
                request.into(imageView)
                return
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error checking assets for image: $raw", e)
        }

        // 6. Generic Glide fallback
        var request = Glide.with(context)
            .load(raw)
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .placeholder(placeholderRes)
            .error(placeholderRes)
        if (centerCrop) request = request.centerCrop()
        request.into(imageView)
    }
}
