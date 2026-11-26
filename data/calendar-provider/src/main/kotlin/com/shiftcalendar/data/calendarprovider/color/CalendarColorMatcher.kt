package com.shiftcalendar.data.calendarprovider.color

import android.content.ContentResolver
import android.database.sqlite.SQLiteException
import android.provider.CalendarContract
import com.shiftcalendar.core.domain.model.ArgbColor
import javax.inject.Inject

internal data class ProviderColorEntry(
    val colorKey: String,
    val argb: Int,
)

internal class CalendarColorMatcher
    @Inject
    constructor() {
        fun findNearestColorKey(
            contentResolver: ContentResolver,
            accountName: String,
            accountType: String,
            targetColor: ArgbColor,
        ): String? {
            if (accountName.isBlank() || accountType.isBlank()) return null
            val entries = queryAccountColors(contentResolver, accountName, accountType)
            return selectNearestKey(targetColor, entries)
        }

        fun selectNearestKey(
            targetColor: ArgbColor,
            entries: List<ProviderColorEntry>,
        ): String? =
            entries.minByOrNull { entry -> weightedColorDistanceSquared(targetColor.value, entry.argb) }?.colorKey

        private fun queryAccountColors(
            contentResolver: ContentResolver,
            accountName: String,
            accountType: String,
        ): List<ProviderColorEntry> {
            val projection =
                arrayOf(
                    CalendarContract.Colors.COLOR_KEY,
                    CalendarContract.Colors.COLOR,
                )
            val selection =
                "${CalendarContract.Colors.COLOR_TYPE} = ? AND " +
                    "${CalendarContract.Colors.ACCOUNT_NAME} = ? AND " +
                    "${CalendarContract.Colors.ACCOUNT_TYPE} = ?"
            val selectionArgs =
                arrayOf(
                    CalendarContract.Colors.TYPE_EVENT.toString(),
                    accountName,
                    accountType,
                )
            return try {
                contentResolver
                    .query(
                        CalendarContract.Colors.CONTENT_URI,
                        projection,
                        selection,
                        selectionArgs,
                        null,
                    )?.use { cursor ->
                        val keyIdx = cursor.getColumnIndexOrThrow(CalendarContract.Colors.COLOR_KEY)
                        val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Colors.COLOR)
                        buildList {
                            while (cursor.moveToNext()) {
                                val key = cursor.getString(keyIdx)
                                if (!key.isNullOrBlank()) {
                                    add(ProviderColorEntry(colorKey = key, argb = cursor.getInt(colorIdx)))
                                }
                            }
                        }
                    }.orEmpty()
            } catch (_: SecurityException) {
                emptyList()
            } catch (_: SQLiteException) {
                emptyList()
            } catch (_: IllegalArgumentException) {
                emptyList()
            }
        }

        private fun weightedColorDistanceSquared(
            argb1: Int,
            argb2: Int,
        ): Double {
            val r1 = (argb1 ushr SHIFT_RED) and BYTE_MASK
            val g1 = (argb1 ushr SHIFT_GREEN) and BYTE_MASK
            val b1 = argb1 and BYTE_MASK
            val r2 = (argb2 ushr SHIFT_RED) and BYTE_MASK
            val g2 = (argb2 ushr SHIFT_GREEN) and BYTE_MASK
            val b2 = argb2 and BYTE_MASK

            val rMean = (r1 + r2) / 2.0
            val dr = (r1 - r2).toDouble()
            val dg = (g1 - g2).toDouble()
            val db = (b1 - b2).toDouble()

            val redWeight = BASE_WEIGHT + rMean / COLOR_SCALE
            val blueWeight = BASE_WEIGHT + (MAX_BYTE - rMean) / COLOR_SCALE
            return redWeight * dr * dr + GREEN_WEIGHT * dg * dg + blueWeight * db * db
        }

        private companion object {
            const val SHIFT_RED = 16
            const val SHIFT_GREEN = 8
            const val BYTE_MASK = 0xFF
            const val BASE_WEIGHT = 2.0
            const val GREEN_WEIGHT = 4.0
            const val COLOR_SCALE = 256.0
            const val MAX_BYTE = 255.0
        }
    }
