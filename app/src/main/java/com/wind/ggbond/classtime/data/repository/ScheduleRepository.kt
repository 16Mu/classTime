package com.wind.ggbond.classtime.data.repository

import com.wind.ggbond.classtime.data.local.dao.ScheduleDao
import com.wind.ggbond.classtime.data.local.entity.Schedule
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 课表数据仓库
 * 
 * 课表是用户管理的核心单位，已合并原 SemesterRepository 的功能。
 * 每个课表包含昵称、学期时间信息和课程配置。
 */
@Singleton
class ScheduleRepository @Inject constructor(
    private val scheduleDao: ScheduleDao
) {
    
    // 获取所有课表（Flow 版本，用于 UI 实时监听）
    fun getAllSchedules(): Flow<List<Schedule>> {
        return scheduleDao.getAllSchedules()
    }
    
    // 获取所有课表（挂起版本，用于一次性读取）
    suspend fun getAllSchedulesList(): List<Schedule> {
        return scheduleDao.getAllSchedulesList()
    }
    
    // 根据 ID 获取课表
    suspend fun getScheduleById(scheduleId: Long): Schedule? {
        return scheduleDao.getScheduleById(scheduleId)
    }
    
    // 获取当前使用的课表
    suspend fun getCurrentSchedule(): Schedule? {
        return scheduleDao.getCurrentSchedule()
    }
    
    // 获取当前课表（Flow 版本）
    fun getCurrentScheduleFlow(): Flow<Schedule?> {
        return scheduleDao.getCurrentScheduleFlow()
    }
    
    // 插入课表
    suspend fun insertSchedule(schedule: Schedule): Long {
        return scheduleDao.insertSchedule(schedule)
    }

    /** 新建课表并设为当前（插入与切换同事务）。 */
    suspend fun insertCurrentSchedule(schedule: Schedule): Long {
        return scheduleDao.insertCurrentSchedule(schedule)
    }
    
    /** 新建课表；库里没有当前课表时才把新表设为当前（判断与写入同事务）。 */
    suspend fun insertScheduleForAdding(schedule: Schedule): Long {
        return scheduleDao.insertScheduleWithCurrentRule(schedule)
    }

    // 更新课表内容。isCurrent 不在这里写：当前课表只能经 switchCurrentSchedule 改变，
    // 否则携带过期 isCurrent=true 的整行覆盖会制造第二张当前课表。
    suspend fun updateSchedule(schedule: Schedule) {
        scheduleDao.updateScheduleDetails(
            id = schedule.id,
            name = schedule.name,
            schoolName = schedule.schoolName,
            startDate = schedule.startDate,
            endDate = schedule.endDate,
            totalWeeks = schedule.totalWeeks,
            classTimeConfigName = schedule.classTimeConfigName,
            datedTimeSlotsJson = schedule.datedTimeSlotsJson,
            updatedAt = System.currentTimeMillis()
        )
    }
    
    // 删除课表
    suspend fun deleteSchedule(schedule: Schedule) {
        // 事务内删除；若删掉的是 current，则把最近更新的剩余课表提升为 current
        scheduleDao.deleteScheduleAndPromoteFallback(schedule.id)
    }

    // 删除所有课表（课程与调课记录随外键级联删除）
    suspend fun deleteAllSchedules() {
        scheduleDao.deleteAllSchedules()
    }
    
    /**
     * 设置当前课表
     * 先清除所有课表的当前状态，再将指定课表设为当前
     */
    suspend fun setCurrentSchedule(scheduleId: Long) {
        scheduleDao.switchCurrentSchedule(scheduleId)
    }
}



