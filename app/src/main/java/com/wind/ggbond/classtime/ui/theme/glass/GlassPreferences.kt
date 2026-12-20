package com.wind.ggbond.classtime.ui.theme.glass

import android.os.Build
import androidx.compose.runtime.Immutable
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlin.math.roundToInt

/**
 * 全局玻璃材质模式。
 * - [NONE]：关闭玻璃效果，保持零额外图层与像素级原生渲染。
 * - [FROSTED]：毛玻璃（丝滑 Cupertino 风格，无噪点）。
 * - [MATTE]：磨砂玻璃（Fluent Acrylic 细腻颗粒质感 + 亮度稳定层）。
 * - [LIQUID]：液态玻璃（浅模糊 + 鲜活色彩增强 + 边缘折射与高光）。
 */
enum class GlassMaterial {
    NONE,
    FROSTED,
    MATTE,
    LIQUID,
}

/**
 * 当前设备与系统状态对应的玻璃渲染能力分级。
 */
enum class GlassCapabilityLevel {
    /** API 33+：支持 AGSL RuntimeShader 折射透镜与高光。 */
    FULL_LIQUID_AGSL,

    /** API 31–32（或低内存设备从 AGSL 降级）：支持 RenderEffect 硬件模糊。 */
    HARDWARE_BLUR,

    /** API 26–30（或动画关闭/低功耗降级）：高可读性半透明质感衬底 + 定向高光描边。 */
    SCRIM_FALLBACK,
}

/**
 * 持久化与实时预览共享的玻璃外观配置模型。
 *
 * 所有字段均使用 [SerializedName] 固定 JSON 键名，避免混淆或字段重命名导致读取失效。
 */
@Immutable
data class GlassPreferences(
    @SerializedName("material")
    val material: GlassMaterial = GlassMaterial.NONE,
    @SerializedName("intensity")
    val intensity: Float = DEFAULT_INTENSITY,
    @SerializedName("applyToCourseCards")
    val applyToCourseCards: Boolean = true,
    @SerializedName("applyToDialogs")
    val applyToDialogs: Boolean = true,
    @SerializedName("reduceEffectsOnLowPower")
    val reduceEffectsOnLowPower: Boolean = true,
) {
    /**
     * 规范化配置参数：
     * - 将 [intensity] 限制在 [MIN_INTENSITY]..[MAX_INTENSITY]（0.20f..1.00f）；
     * - 量化至 [INTENSITY_STEP]（0.02f，共 50 个离散刻度区间内的 41 档），
     *   防止拖动强度滑块时击穿 Haze 进程级 50 条 RenderEffect LRU 缓存。
     */
    fun normalized(): GlassPreferences {
        val safeIntensity = if (intensity.isFinite()) intensity else DEFAULT_INTENSITY
        val clamped = safeIntensity.coerceIn(MIN_INTENSITY, MAX_INTENSITY)
        val quantizedStep = (clamped * QUANTIZATION_STEPS).roundToInt()
            .coerceIn(MIN_QUANTIZED_STEP, MAX_QUANTIZED_STEP)
        val quantized = quantizedStep / QUANTIZATION_STEPS.toFloat()
        return if (quantized == intensity) this else copy(intensity = quantized)
    }

    companion object {
        const val MIN_INTENSITY: Float = 0.20f
        const val MAX_INTENSITY: Float = 1.00f
        const val DEFAULT_INTENSITY: Float = 0.70f
        const val INTENSITY_STEP: Float = 0.02f

        private const val QUANTIZATION_STEPS: Int = 50
        private const val MIN_QUANTIZED_STEP: Int = 10
        private const val MAX_QUANTIZED_STEP: Int = 50
    }
}

/**
 * 纯函数计算设备玻璃渲染能力，便于跨 API 级别与低功耗条件的确定性单元测试。
 */
fun resolveGlassCapability(
    sdkInt: Int,
    animatorsEnabled: Boolean,
    isLowRam: Boolean,
    reduceOnLowPower: Boolean,
): GlassCapabilityLevel {
    val hardwareLevel = when {
        sdkInt >= Build.VERSION_CODES.TIRAMISU -> GlassCapabilityLevel.FULL_LIQUID_AGSL
        sdkInt >= Build.VERSION_CODES.S -> GlassCapabilityLevel.HARDWARE_BLUR
        else -> GlassCapabilityLevel.SCRIM_FALLBACK
    }

    if (!reduceOnLowPower) {
        return hardwareLevel
    }

    return when {
        // 省电模式或无障碍关闭系统动画时，降级至零 GPU 着色器/模糊开销的衬底方案。
        !animatorsEnabled -> GlassCapabilityLevel.SCRIM_FALLBACK
        // 低内存设备降一级：AGSL 液态降为标准硬件模糊，硬件模糊降为衬底方案。
        isLowRam -> when (hardwareLevel) {
            GlassCapabilityLevel.FULL_LIQUID_AGSL -> GlassCapabilityLevel.HARDWARE_BLUR
            GlassCapabilityLevel.HARDWARE_BLUR -> GlassCapabilityLevel.SCRIM_FALLBACK
            GlassCapabilityLevel.SCRIM_FALLBACK -> GlassCapabilityLevel.SCRIM_FALLBACK
        }
        else -> hardwareLevel
    }
}

/**
 * 内部可空 DTO：解决 Gson 反序列化缺失字段或未知枚举名时破坏 Kotlin 默认值与非空约束的问题。
 */
private data class GlassPreferencesDto(
    @SerializedName("material")
    val material: String? = null,
    @SerializedName("intensity")
    val intensity: Float? = null,
    @SerializedName("applyToCourseCards")
    val applyToCourseCards: Boolean? = null,
    @SerializedName("applyToDialogs")
    val applyToDialogs: Boolean? = null,
    @SerializedName("reduceEffectsOnLowPower")
    val reduceEffectsOnLowPower: Boolean? = null,
)

private val glassPreferencesGson: Gson = Gson()

fun encodeGlassPreferences(prefs: GlassPreferences): String {
    val normalized = prefs.normalized()
    val dto = GlassPreferencesDto(
        material = normalized.material.name,
        intensity = normalized.intensity,
        applyToCourseCards = normalized.applyToCourseCards,
        applyToDialogs = normalized.applyToDialogs,
        reduceEffectsOnLowPower = normalized.reduceEffectsOnLowPower,
    )
    return glassPreferencesGson.toJson(dto)
}

fun decodeGlassPreferences(raw: String?): GlassPreferences {
    if (raw.isNullOrBlank()) return GlassPreferences()
    return try {
        val dto = glassPreferencesGson.fromJson(raw, GlassPreferencesDto::class.java)
            ?: return GlassPreferences()
        val defaults = GlassPreferences()
        val material = dto.material?.let { name ->
            GlassMaterial.entries.firstOrNull { it.name == name }
        } ?: defaults.material
        GlassPreferences(
            material = material,
            intensity = dto.intensity ?: defaults.intensity,
            applyToCourseCards = dto.applyToCourseCards ?: defaults.applyToCourseCards,
            applyToDialogs = dto.applyToDialogs ?: defaults.applyToDialogs,
            reduceEffectsOnLowPower = dto.reduceEffectsOnLowPower ?: defaults.reduceEffectsOnLowPower,
        ).normalized()
    } catch (_: Exception) {
        GlassPreferences()
    }
}
