package com.wind.ggbond.classtime.service.shiguang

import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore

internal fun TimetableTransferStore.AutoSyncResult.status(): String = when {
    added == 0 && updated == 0 && unmatchedLocal == 0 && reconciledAdjustments == 0 -> "课表已是最新"
    else -> buildString {
        if (added + updated > 0) append("新增 $added 门，更新 $updated 门")
        else append("已与教务课表核对")
        if (unmatchedLocal > 0) append("；保留 $unmatchedLocal 门未匹配的本地课程")
        if (reconciledAdjustments > 0) append("；已按教务安排更新 $reconciledAdjustments 条调课记录")
    }
}
