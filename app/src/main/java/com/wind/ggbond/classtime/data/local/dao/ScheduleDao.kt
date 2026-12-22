package com.wind.ggbond.classtime.data.local.dao

import androidx.room.*
import com.wind.ggbond.classtime.data.local.entity.Schedule
import kotlinx.coroutines.flow.Flow

/**
 * 课表数据访问对象
 * 
 * 课表是用户管理的核心单位，包含昵称、学期时间和课程配置。
 * 已合并原 SemesterDao 的功能。
 */
@Dao
interface ScheduleDao {
    
    // 获取所有课表（按创建时间倒序）
    @Query("SELECT * FROM schedules ORDER BY createdAt DESC")
    fun getAllSchedules(): Flow<List<Schedule>>
    
    // 获取所有课表（挂起版本，非 Flow）
    @Query("SELECT * FROM schedules ORDER BY createdAt DESC")
    suspend fun getAllSchedulesList(): List<Schedule>
    
    // 根据 ID 获取课表
    @Query("SELECT * FROM schedules WHERE id = :scheduleId")
    suspend fun getScheduleById(scheduleId: Long): Schedule?
    
    // 获取当前使用的课表（排序保证即使历史数据出现多行也总是同一行）
    @Query("SELECT * FROM schedules WHERE isCurrent = 1 ORDER BY updatedAt DESC, id DESC LIMIT 1")
    suspend fun getCurrentSchedule(): Schedule?

    // 获取当前课表（Flow 版本，用于 UI 实时监听）
    @Query("SELECT * FROM schedules WHERE isCurrent = 1 ORDER BY updatedAt DESC, id DESC LIMIT 1")
    fun getCurrentScheduleFlow(): Flow<Schedule?>

    // 插入课表
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedule(schedule: Schedule): Long

    /**
     * 新建课表并设为当前：插入与切换在同一事务内，避免中途失败留下两张 current。
     * 插入时先写入 isCurrent=false，再由 switchCurrentSchedule 统一置位。
     */
    @Transaction
    suspend fun insertCurrentSchedule(schedule: Schedule): Long {
        val id = insertSchedule(schedule.copy(isCurrent = false))
        switchCurrentSchedule(id)
        return id
    }
    
    /**
     * 新建课表并按规则决定是否设为当前：库里已有 current 时保持它不动，没有时才把新表设为当前。
     * 判断与写入在同一事务内，避免依赖异步 Flow 的初值而插入第二张 current。
     */
    @Transaction
    suspend fun insertScheduleWithCurrentRule(schedule: Schedule): Long {
        val hasCurrent = getCurrentSchedule() != null
        val id = insertSchedule(schedule.copy(isCurrent = false))
        if (!hasCurrent) switchCurrentSchedule(id)
        return id
    }

    // 更新课表内容。刻意不写 isCurrent：当前课表只能经 switchCurrentSchedule 改变，
    // 否则 @Update 会把过期的 isCurrent=true 原样写回，产生多张 current。
    @Query(
        """
        UPDATE schedules SET name = :name, schoolName = :schoolName, startDate = :startDate,
            endDate = :endDate, totalWeeks = :totalWeeks, classTimeConfigName = :classTimeConfigName,
            datedTimeSlotsJson = :datedTimeSlotsJson, updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateScheduleDetails(
        id: Long,
        name: String,
        schoolName: String,
        startDate: java.time.LocalDate,
        endDate: java.time.LocalDate,
        totalWeeks: Int,
        classTimeConfigName: String,
        datedTimeSlotsJson: String?,
        updatedAt: Long
    )

    /**
     * 更新课表内容。刻意不写 isCurrent——当前课表只能由 [switchCurrentSchedule] 改变，
     * 否则携带过期 isCurrent=true 的整行覆盖会制造第二张当前课表。
     */
    suspend fun updateSchedule(schedule: Schedule) {
        updateScheduleDetails(
            id = schedule.id,
            name = schedule.name,
            schoolName = schedule.schoolName,
            startDate = schedule.startDate,
            endDate = schedule.endDate,
            totalWeeks = schedule.totalWeeks,
            classTimeConfigName = schedule.classTimeConfigName,
            datedTimeSlotsJson = schedule.datedTimeSlotsJson,
            updatedAt = schedule.updatedAt
        )
    }
    
    // 删除课表
    @Delete
    suspend fun deleteSchedule(schedule: Schedule)

    // 按 ID 删除课表（事务内部使用）
    @Query("DELETE FROM schedules WHERE id = :scheduleId")
    suspend fun deleteScheduleById(scheduleId: Long)

    // 获取除指定课表外最近更新的课表（用于删除当前课表后的兜底）
    @Query("SELECT * FROM schedules WHERE id != :excludeId ORDER BY updatedAt DESC, createdAt DESC LIMIT 1")
    suspend fun getLatestUpdatedScheduleExcluding(excludeId: Long): Schedule?

    /**
     * 删除课表并保证"只要还有课表，就有且仅有一个 current"。
     * 若删除后没有 current，则把剩余课表中最近更新的一张设为当前。
     * @return 被提升为 current 的课表 ID；无需提升时返回 null
     */
    @Transaction
    suspend fun deleteScheduleAndPromoteFallback(scheduleId: Long): Long? {
        deleteScheduleById(scheduleId)
        if (getCurrentSchedule() != null) return null
        val fallback = getLatestUpdatedScheduleExcluding(scheduleId) ?: return null
        switchCurrentSchedule(fallback.id)
        return fallback.id
    }

    // 删除所有课表（课程、调课记录、考试等通过外键级联删除）
    @Query("DELETE FROM schedules")
    suspend fun deleteAllSchedules()

    // 清除所有课表的当前状态
    @Query("UPDATE schedules SET isCurrent = 0")
    suspend fun clearCurrentSchedule()

    /**
     * 切换当前课表：一条语句同时清掉其它行的 current 并置位目标行，
     * 因此任何时刻最多只有一张 current。
     */
    @Query("UPDATE schedules SET isCurrent = CASE WHEN id = :scheduleId THEN 1 ELSE 0 END")
    suspend fun switchCurrentSchedule(scheduleId: Long)
}



