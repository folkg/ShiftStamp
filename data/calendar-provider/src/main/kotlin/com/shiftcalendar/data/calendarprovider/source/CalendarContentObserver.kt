package com.shiftcalendar.data.calendarprovider.source

import android.content.ContentResolver
import android.database.ContentObserver
import android.net.Uri
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.onStart

@OptIn(FlowPreview::class)
internal fun ContentResolver.observeCalendarChanges(
    uri: Uri,
    debounceMs: Long,
): Flow<Unit> =
    observeCalendarChanges(
        debounceMs = debounceMs,
        register = { observer -> registerContentObserver(uri, true, observer) },
        unregister = { observer -> unregisterContentObserver(observer) },
    )

@OptIn(FlowPreview::class)
internal fun observeCalendarChanges(
    debounceMs: Long,
    register: (ContentObserver) -> Unit,
    unregister: (ContentObserver) -> Unit,
): Flow<Unit> =
    callbackFlow {
        val observer =
            object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    trySend(Unit)
                }
            }
        val registered =
            try {
                register(observer)
                true
            } catch (_: SecurityException) {
                false
            }
        awaitClose {
            if (registered) {
                unregister(observer)
            }
        }
    }.debounce(debounceMs)
        .onStart { emit(Unit) }
