package com.wind.ggbond.classtime.service.shiguang

import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject
import javax.inject.Singleton

/** 周期同步和立即同步共享一次完整运行锁，避免旧抓取结果覆盖较新的落库结果。 */
@Singleton
internal class ShiguangAutoSyncRunCoordinator @Inject constructor() {
    val mutex = Mutex()
}
