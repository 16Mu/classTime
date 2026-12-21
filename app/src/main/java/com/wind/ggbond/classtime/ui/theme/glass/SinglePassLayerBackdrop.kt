package com.wind.ggbond.classtime.ui.theme.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.DefaultCameraDistance
import androidx.compose.ui.graphics.DefaultShadowColor
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.toIntSize
import com.kyant.backdrop.Backdrop

/**
 * 单遍录制 [Backdrop] 实现：
 * 彻底消除 `io.github.kyant0:backdrop:1.0.6` 中 `LayerBackdropNode.draw` 连续两次执行
 * `drawContent()` 的性能缺陷。
 *
 * 录制阶段仅调用一次 `drawContent()` 写入 [graphicsLayer]，再立即通过 `drawLayer(graphicsLayer)`
 * 回放到屏幕；采样阶段直接复用同一个 [graphicsLayer] 并通过坐标对齐与逆变换精准还原底层内容。
 */
@Stable
class SinglePassLayerBackdrop(
    val graphicsLayer: GraphicsLayer,
) : Backdrop {

    override val isCoordinatesDependent: Boolean = true

    internal var layerCoordinates: LayoutCoordinates? by mutableStateOf(null)

    private val layerScope = SinglePassGraphicsLayerScope()

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        if (graphicsLayer.isReleased) return
        val targetCoordinates = coordinates ?: return
        val sourceCoordinates = layerCoordinates ?: return
        if (!targetCoordinates.isAttached || !sourceCoordinates.isAttached) return

        val offset = try {
            sourceCoordinates.localPositionOf(targetCoordinates, Offset.Zero)
        } catch (_: Exception) {
            targetCoordinates.positionInWindow() - sourceCoordinates.positionInWindow()
        }

        withTransform({
            if (layerBlock != null) {
                layerScope.reset(density = density, size = size)
                layerScope.layerBlock()
                // targetCoordinates 已包含 graphicsLayer(layerBlock) 的平移与中心锚点偏移，
                // 此处仅需绕 Offset.Zero 逆向抵消缩放与旋转，避免与 offset 重复平移。
                if (layerScope.scaleX != 1f || layerScope.scaleY != 1f) {
                    val invScaleX = if (layerScope.scaleX != 0f) 1f / layerScope.scaleX else 1f
                    val invScaleY = if (layerScope.scaleY != 0f) 1f / layerScope.scaleY else 1f
                    scale(scaleX = invScaleX, scaleY = invScaleY, pivot = Offset.Zero)
                }
                if (layerScope.rotationZ != 0f) {
                    rotate(degrees = -layerScope.rotationZ, pivot = Offset.Zero)
                }
            }
            translate(-offset.x, -offset.y)
        }) {
            drawLayer(graphicsLayer)
        }
    }
}

private class SinglePassGraphicsLayerScope : GraphicsLayerScope {
    override var size: Size = Size.Unspecified
    override var density: Float = 1f
    override var fontScale: Float = 1f
    override var scaleX: Float = 1f
    override var scaleY: Float = 1f
    override var alpha: Float = 1f
    override var translationX: Float = 0f
    override var translationY: Float = 0f
    override var shadowElevation: Float = 0f
    override var ambientShadowColor: Color = DefaultShadowColor
    override var spotShadowColor: Color = DefaultShadowColor
    override var rotationX: Float = 0f
    override var rotationY: Float = 0f
    override var rotationZ: Float = 0f
    override var cameraDistance: Float = DefaultCameraDistance
    override var transformOrigin: TransformOrigin = TransformOrigin.Center
    override var shape: Shape = RectangleShape
    override var clip: Boolean = false
    override var renderEffect: RenderEffect? = null
    override var compositingStrategy: CompositingStrategy = CompositingStrategy.Auto
    override var blendMode: BlendMode = BlendMode.SrcOver
    override var colorFilter: ColorFilter? = null

    fun reset(density: Density, size: Size) {
        this.size = size
        this.density = density.density
        this.fontScale = density.fontScale
        this.scaleX = 1f
        this.scaleY = 1f
        this.alpha = 1f
        this.translationX = 0f
        this.translationY = 0f
        this.shadowElevation = 0f
        this.ambientShadowColor = DefaultShadowColor
        this.spotShadowColor = DefaultShadowColor
        this.rotationX = 0f
        this.rotationY = 0f
        this.rotationZ = 0f
        this.cameraDistance = DefaultCameraDistance
        this.transformOrigin = TransformOrigin.Center
        this.shape = RectangleShape
        this.clip = false
        this.renderEffect = null
        this.compositingStrategy = CompositingStrategy.Auto
        this.blendMode = BlendMode.SrcOver
        this.colorFilter = null
    }
}

/**
 * 记住一个生命周期跟随当前组合节点的 [SinglePassLayerBackdrop]。
 */
@Composable
fun rememberSinglePassLayerBackdrop(
    graphicsLayer: GraphicsLayer = rememberGraphicsLayer(),
): SinglePassLayerBackdrop = remember(graphicsLayer) {
    SinglePassLayerBackdrop(graphicsLayer)
}

/**
 * 将当前节点的绘制内容单遍录制到 [backdrop] 中，供上层液态玻璃采样折射。
 */
fun Modifier.singlePassLayerBackdrop(backdrop: SinglePassLayerBackdrop): Modifier =
    this then SinglePassLayerBackdropElement(backdrop)

private data class SinglePassLayerBackdropElement(
    val backdrop: SinglePassLayerBackdrop,
) : ModifierNodeElement<SinglePassLayerBackdropNode>() {
    override fun create(): SinglePassLayerBackdropNode = SinglePassLayerBackdropNode(backdrop)

    override fun update(node: SinglePassLayerBackdropNode) {
        if (node.backdrop !== backdrop) {
            node.clearOwnedCoordinates()
            node.backdrop = backdrop
            node.rebindOwnedCoordinates()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "singlePassLayerBackdrop"
        properties["backdrop"] = backdrop
    }
}

internal class SinglePassLayerBackdropNode(
    var backdrop: SinglePassLayerBackdrop,
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {

    private var lastCoordinates: LayoutCoordinates? = null

    override fun ContentDrawScope.draw() {
        val layer = backdrop.graphicsLayer
        val intSize = size.toIntSize()
        if (layer.isReleased || intSize.width <= 0 || intSize.height <= 0) {
            drawContent()
            return
        }
        layer.record(size = intSize) {
            this@draw.drawContent()
        }
        drawLayer(layer)
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            lastCoordinates = coordinates
            backdrop.layerCoordinates = coordinates
        }
    }

    override fun onDetach() {
        clearOwnedCoordinates()
        lastCoordinates = null
    }

    fun clearOwnedCoordinates() {
        val owned = lastCoordinates
        if (owned != null && backdrop.layerCoordinates === owned) {
            backdrop.layerCoordinates = null
        }
    }

    fun rebindOwnedCoordinates() {
        val owned = lastCoordinates
        if (owned != null && owned.isAttached) {
            backdrop.layerCoordinates = owned
        }
    }
}
