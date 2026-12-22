package com.wind.ggbond.classtime.data.local.dao

import androidx.room.*
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import kotlinx.coroutines.flow.Flow

/**
 * 上下课时间配置数据访问对象
 */
@Dao
interface ClassTimeDao {
    
    @Query("SELECT * FROM class_times WHERE configName = :configName ORDER BY sectionNumber")
    fun getClassTimesByConfig(configName: String = "default"): Flow<List<ClassTime>>
    
    @Query("SELECT * FROM class_times WHERE configName = :configName ORDER BY sectionNumber")
    suspend fun getClassTimesByConfigSync(configName: String = "default"): List<ClassTime>
    
    @Query("SELECT * FROM class_times WHERE configName = :configName AND sectionNumber = :sectionNumber LIMIT 1")
    suspend fun getClassTime(configName: String = "default", sectionNumber: Int): ClassTime?
    
    @Query("SELECT * FROM class_times WHERE id = :id LIMIT 1")
    suspend fun getClassTimeById(id: Long): ClassTime?
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClassTime(classTime: ClassTime): Long
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClassTimes(classTimes: List<ClassTime>): List<Long>
    
    @Update
    suspend fun updateClassTime(classTime: ClassTime)
    
    @Delete
    suspend fun deleteClassTime(classTime: ClassTime)
    
    @Query("DELETE FROM class_times WHERE configName = :configName")
    suspend fun deleteAllByConfig(configName: String = "default")

    /** 清空全部作息配置（含各课表独立的 timetable-<id> 配置）。 */
    @Query("DELETE FROM class_times")
    suspend fun deleteAll()

    /**
     * 原子替换某套作息：先删后插在同一事务内完成。
     * 若插入失败，旧作息仍然保留，不会留下空作息导致课程时间无法计算。
     */
    @Transaction
    suspend fun replaceConfig(configName: String, times: List<ClassTime>) {
        deleteAllByConfig(configName)
        if (times.isNotEmpty()) insertClassTimes(times)
    }
}



