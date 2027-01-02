package com.clydecole.capask4ui.history

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 從無障礙服務交給 UI 的記憶體交接。
 *
 * 第 1 版刻意只保留最新的 [AskRecord]。Service 與 Activity 在同一個行程內，所以單例就夠；
 * 行程結束紀錄就消失。未來的歷史功能會在同一個 `latest` API 背後加上磁碟儲存與清單。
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
