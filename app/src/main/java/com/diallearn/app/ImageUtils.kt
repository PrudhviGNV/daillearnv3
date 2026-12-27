package com.diallearn.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.ImageView
import java.io.File
import java.io.FileOutputStream

object ImageUtils {

    fun avatarResForKey(key: String): Int {
        return when (key.lowercase()) {
            "mom", "amma" -> R.drawable.art_mom
            "grandpa", "thatha" -> R.drawable.art_grandpa
            "police" -> R.drawable.art_police
            "ambulance" -> R.drawable.art_ambulance
            "fire" -> R.drawable.art_fire
            "owl" -> R.drawable.art_owl
            "puppy_sleep" -> R.drawable.art_puppy_sleep
            "puppy_awake" -> R.drawable.art_puppy_awake
            "moon" -> R.drawable.art_moon_sleep
            "rocket" -> R.drawable.art_rocket
            "star" -> R.drawable.art_star
            else -> R.drawable.art_dad
        }
    }

    fun loadCardAvatar(imageView: ImageView, card: PhoneCard) {
        if (card.customPhotoPath.isNotBlank()) {
            val file = File(card.customPhotoPath)
            if (file.exists()) {
                try {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    val bmp = BitmapFactory.decodeFile(file.absolutePath, opts)
                    if (bmp != null) {
                        imageView.setImageBitmap(bmp)
                        return
                    }
                } catch (_: Exception) {
                }
            }
        }
        imageView.setImageResource(avatarResForKey(card.avatarKey))
    }

    /**
     * Copies and downscales a user-picked gallery Uri into app-internal storage
     * as a compact JPEG so no external permission expiry or OOM can ever occur.
     */
    fun saveDownscaledImage(context: Context, uri: Uri, filename: String, maxDim: Int): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val scale = minOf(
                maxDim.toFloat() / decoded.width.coerceAtLeast(1),
                maxDim.toFloat() / decoded.height.coerceAtLeast(1),
                1f
            )
            val finalBmp = if (scale < 1f) {
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                decoded.recycle()
                scaled
            } else {
                decoded
            }

            val dir = File(context.filesDir, "custom_media").apply { mkdirs() }
            val outFile = File(dir, filename)
            FileOutputStream(outFile).use { fos ->
                finalBmp.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            }
            finalBmp.recycle()
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }
}
