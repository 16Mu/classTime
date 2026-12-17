package com.wind.ggbond.classtime.ui.theme

import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.datastore.preferences.core.*
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.util.WallpaperImageStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class WallpaperImageStoreTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun 静态图片统一尺寸并恢复相机旋转方向() = runBlocking {
        val file = File(context.cacheDir, "orientation-${UUID.randomUUID()}.jpg")
        val source = Bitmap.createBitmap(100, 50, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        try {
            file.outputStream().use { source.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            source.recycle()
            ExifInterface(file.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "6"); saveAttributes() }
            val store = WallpaperImageStore(context)
            val decoded = store.read(Uri.fromFile(file), 60)
            assertEquals(30, decoded.width)
            assertEquals(60, decoded.height)
            decoded.recycle()
            val saved = store.save(Uri.fromFile(file))
            val result = store.read(saved)
            assertEquals(50, result.width)
            assertEquals(100, result.height)
            result.recycle()
            store.delete(saved.toString())
            assertFalse(File(requireNotNull(saved.path)).exists())
        } finally { file.delete() }
    }

    @Test fun 伪装扩展名的动图与无效文件都拒绝且不生成壁纸() = runBlocking {
        val store = WallpaperImageStore(context)
        val directory = File(context.filesDir, "backgrounds")
        val before = directory.list()?.toSet().orEmpty()
        val file = File(context.cacheDir, "invalid-${UUID.randomUUID()}.png")
        try {
            file.writeBytes(Base64.decode("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7", Base64.DEFAULT))
            assertTrue(runCatching { store.save(Uri.fromFile(file)) }.isFailure)
            file.writeText("invalid image")
            assertTrue(runCatching { store.save(Uri.fromFile(file)) }.isFailure)
            assertEquals(before, directory.list()?.toSet().orEmpty())
        } finally { file.delete() }
    }

    @Test fun 迁移只在保存后删除废弃私有文件并移除旧设置() = runBlocking {
        val directory = File(context.filesDir, "backgrounds").apply { mkdirs() }
        val keep = File(directory, "keep-${UUID.randomUUID()}.png").apply { writeText("keep") }
        val retired = File(directory, "retired-${UUID.randomUUID()}.bin").apply { writeText("retired") }
        val outside = File(context.cacheDir, "external-${UUID.randomUUID()}.bin").apply { writeText("external") }
        val json = """[{"id":"retired","uri":"${Uri.fromFile(retired)}","type":"retired"},{"id":"keep","uri":"${Uri.fromFile(keep)}","type":"image"},{"id":"outside","uri":"${Uri.fromFile(outside)}","type":"retired"}]"""
        val prefs = mutablePreferencesOf(stringPreferencesKey("backgrounds_json") to json,
            intPreferencesKey("active_background_index") to 1, booleanPreferencesKey("use_dynamic_theme") to true,
            booleanPreferencesKey("desktop_mode_enabled") to true, intPreferencesKey("blur_radius") to 30)
        try {
            val migration = WallpaperPreferencesMigration(context)
            val result = migration.migrate(prefs)
            assertEquals("keep", result[stringPreferencesKey("active_background_id")])
            assertNull(result[booleanPreferencesKey("desktop_mode_enabled")])
            assertNull(result[intPreferencesKey("blur_radius")])
            assertTrue(retired.exists())
            migration.cleanUp()
            assertFalse(retired.exists())
            assertTrue(keep.exists())
            assertTrue(outside.exists())
            assertFalse(migration.shouldMigrate(result))
        } finally { keep.delete(); retired.delete(); outside.delete() }
    }
}
