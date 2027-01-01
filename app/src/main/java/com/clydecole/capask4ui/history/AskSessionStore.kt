package com.clydecole.capask4ui.history

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-memory hand-off from the accessibility service to the UI.
 *
 * Version 1 intentionally keeps only the latest [AskRecord]. The service and the activity live
 * in the same process, so a singleton is enough; if the process dies the record disappears.
 * A future history feature will add a disk-backed store behind the same `latest` API and a list.
 */
object AskSessionStore {

    private val mutableLatest = MutableStateFlow<AskRecord?>(null)
    val latest: StateFlow<AskRecord?> = mutableLatest.asStateFlow()

    fun publish(record: AskRecord) {
        mutableLatest.value = record
    }

    fun clear() {
        mutableLatest.value = null
    }
}
