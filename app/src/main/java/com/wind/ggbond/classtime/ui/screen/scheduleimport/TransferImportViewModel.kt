package com.wind.ggbond.classtime.ui.screen.scheduleimport

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.domain.transfer.TimetableJson
import com.wind.ggbond.classtime.domain.transfer.TimetableQr
import com.wind.ggbond.classtime.domain.transfer.TimetableTransfer
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore.ImportOptions
import com.wind.ggbond.classtime.domain.usecase.timetableWeek
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
internal class TransferImportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: TimetableTransferStore
) : ViewModel() {
    data class Preview(val timetable: TimetableTransfer, val newSchedule: Boolean, val current: Schedule?)
    private val _preview = MutableStateFlow<Preview?>(null)
    val preview = _preview.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()
    private val receiver = TimetableQr.Receiver()
    private val _qrProgress = MutableStateFlow(TimetableQr.Progress())
    val qrProgress = _qrProgress.asStateFlow()
    private val _qrPaused = MutableStateFlow(false)
    val qrPaused = _qrPaused.asStateFlow()
    private val _importedCount = MutableStateFlow<Int?>(null)
    val importedCount = _importedCount.asStateFlow()

    fun receiveQr(text: String) {
        if (_preview.value != null || _qrPaused.value || _importedCount.value != null) return
        request {
            try {
                val received = withContext(Dispatchers.Default) { receiver.accept(text) }
                _message.value = null
                received.timetable?.let { setPreview(it) }
            } finally {
                _qrProgress.value = receiver.progress
            }
        }
    }

    fun resetQr() {
        if (_busy.value) return
        receiver.reset()
        _qrProgress.value = receiver.progress
        _qrPaused.value = false
        _preview.value = null
        _importedCount.value = null
        _message.value = null
    }

    fun pauseQr() {
        if (_busy.value) return
        _qrPaused.value = true
        _preview.value = null
        _message.value = null
    }

    fun openFile(uri: Uri) = request {
        val draft = withContext(Dispatchers.IO) {
            val bytes = context.contentResolver.openInputStream(uri)?.use {
                val buffer = ByteArray(8192)
                val output = java.io.ByteArrayOutputStream()
                while (true) {
                    val count = it.read(buffer)
                    if (count == -1) break
                    require(output.size() + count <= TimetableJson.MAX_TEXT) { "JSON 文件超过 2 MB" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            } ?: error("无法打开文件")
            TimetableJson.decode(bytes.decodeToString(throwOnInvalidSequence = true))
        }
        setPreview(draft)
    }

    fun paste(text: String) = request { setPreview(withContext(Dispatchers.Default) { TimetableJson.decode(text) }) }

    private suspend fun setPreview(transfer: TimetableTransfer) {
        val current = store.currentSchedule()
        val today = LocalDate.now()
        val expired = current != null && (today > current.endDate || timetableWeek(current.startDate, today) > current.totalWeeks)
        _importedCount.value = null
        _preview.value = Preview(
            timetable = transfer,
            newSchedule = current == null || expired || transfer.schedule != null || transfer.classTimes.isNotEmpty(),
            current = current,
        )
    }

    fun dismiss() { if (!_busy.value) _preview.value = null }
    fun takeMessage() { _message.value = null }

    fun save(createSchedule: Boolean) = save(ImportOptions(createSchedule))

    fun save(options: ImportOptions) = request {
        val draft = _preview.value ?: return@request
        val count = store.save(draft.timetable, options)
        _importedCount.value = count
        _preview.value = null
        _message.value = if (count == 0) "课表已合并，没有新增课程" else "已导入 $count 条课程"
    }

    private fun request(work: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try { work() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { _message.value = e.message ?: "导入失败" }
            finally { _busy.value = false }
        }
    }
}
