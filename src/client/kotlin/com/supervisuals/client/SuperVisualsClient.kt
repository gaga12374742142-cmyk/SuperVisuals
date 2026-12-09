package com.supervisuals.client

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback
import net.minecraft.client.*
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import kotlin.math.roundToInt

enum class SvTheme(val title: String, val color: Int) {
    ORANGE("Оранжевый", 0xFFFF6D00.toInt()),
    PURPLE("Фиолетовый", 0xFF8A2BE2.toInt()),
    BLUE("Синий", 0xFF00B0FF.toInt()),
    GREEN("Зелёный", 0xFF00E676.toInt())
}

enum class MenuTab(val title: String) { HUD("HUD"), HAND("Рука"), THEME("Цвет") }

class SuperVisualsClient : ClientModInitializer {
    companion object {
        var theme = SvTheme.ORANGE
        var tab = MenuTab.HUD

        // Модули
        var wmOn = true; var nearOn = true; var brightOn = true; var swingOn = true

        // Координаты перетаскиваемых элементов на экране
        var wmX = 8; var wmY = 8
        var nearX = 8; var nearY = 32

        // Настройки руки (X, Y, Z, Размер)
        @JvmField var handX = 0.0f
        @JvmField var handY = 0.0f
        @JvmField var handZ = 0.0f
        @JvmField var handScale = 0.85f
        @JvmField var customSwing = true
    }

    override fun onInitializeClient() {
        val key = KeyBindingHelper.registerKeyBinding(KeyMapping("key.sv.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, KeyMapping.Category.MISC))

        ClientTickEvents.END_CLIENT_TICK.register(ClientTickEvents.EndTick { mc ->
            while (key.consumeClick()) if (mc.screen == null) mc.setScreen(RvCompactScreen())
            if (brightOn) mc.options.gamma().set(10.0)
        })

        HudRenderCallback.EVENT.register(HudRenderCallback { g: GuiGraphics, _: DeltaTracker ->
            val mc = Minecraft.getInstance()
            val p = mc.player ?: return@HudRenderCallback
            val lvl = mc.level ?: return@HudRenderCallback
            if (mc.options.hideGui) return@HudRenderCallback
            val c = theme.color

            // 1. Watermark
            if (wmOn) {
                val txt = "SuperVisuals | ${mc.fps} FPS"
                g.fill(wmX, wmY, wmX + mc.font.width(txt) + 14, wmY + 18, 0xCC121216.toInt())
                g.fill(wmX, wmY, wmX + 2, wmY + 18, c)
                g.drawString(mc.font, txt, wmX + 7, wmY + 5, -1, true)
            }

            // 2. Better Near
            if (nearOn) {
                val near = lvl.players().filter { it != p && !it.isSpectator }.map { it.name.string to p.distanceTo(it).roundToInt() }.sortedBy { it.second }.take(6)
                val list = near.ifEmpty { if (mc.screen is RvCompactScreen) listOf("Player" to 12) else emptyList() }
                if (list.isNotEmpty()) {
                    g.fill(nearX, nearY, nearX + 130, nearY + 16 + list.size * 11, 0xC5121216.toInt())
                    g.fill(nearX, nearY, nearX + 130, nearY + 2, c)
                    g.drawString(mc.font, "Near (${near.size})", nearX + 5, nearY + 5, c, true)
                    var ny = nearY + 16
                    for ((name, d) in list) {
                        g.drawString(mc.font, "$name §7[${d}m]", nearX + 5, ny, if (d <= 15) 0xFFFF5252.toInt() else -1, true)
                        ny += 11
                    }
                }
            }
        })
    }
}

class RvCompactScreen : Screen(Component.literal("SuperVisuals")) {
    private val w = 310; private val h = 195
    private var dragTarget = 0 // 1 = Watermark, 2 = Near
    private var dragOffX = 0; private var dragOffY = 0

    override fun render(g: GuiGraphics, mx: Int, my: Int, pt: Float) {
        val l = width / 2 - w / 2; val t = height / 2 - h / 2; val c = SuperVisualsClient.theme.color
        g.fill(l, t, l + w, t + h, 0xF0111114.toInt())
        g.fill(l, t, l + 78, t + h, 0xFF16161B.toInt())
        g.drawString(font, "SuperVisuals", l + 10, t + 12, c, true)

        var ty = t + 36
        for (tb in MenuTab.entries) {
            if (SuperVisualsClient.tab == tb) g.fill(l + 6, ty, l + 72, ty + 18, c)
            g.drawString(font, tb.title, l + 12, ty + 5, if (SuperVisualsClient.tab == tb) -1 else 0xFF9E9EA8.toInt(), true)
            ty += 23
        }
        g.drawString(font, "§7* Элементы HUD можно двигать мышкой", l + 88, t + h - 14, -1, false)

        val cx = l + 88; val cw = w - 98
        when (SuperVisualsClient.tab) {
            MenuTab.HUD -> {
                drawToggle(g, cx, t + 16, cw, "Watermark", SuperVisualsClient.wmOn, c)
                drawToggle(g, cx, t + 48, cw, "Better Near", SuperVisualsClient.nearOn, c)
                drawToggle(g, cx, t + 80, cw, "FullBright", SuperVisualsClient.brightOn, c)
            }
            MenuTab.HAND -> {
                drawToggle(g, cx, t + 16, cw, "Swing Animation", SuperVisualsClient.swingOn, c)
                drawAdjuster(g, cx, t + 48, cw, "Позиция X: ${"%.2f".format(SuperVisualsClient.handX)}", c)
                drawAdjuster(g, cx, t + 76, cw, "Позиция Y: ${"%.2f".format(SuperVisualsClient.handY)}", c)
                drawAdjuster(g, cx, t + 104, cw, "Позиция Z: ${"%.2f".format(SuperVisualsClient.handZ)}", c)
                drawAdjuster(g, cx, t + 132, cw, "Размер руки: ${"%.2f".format(SuperVisualsClient.handScale)}", c)
            }
            MenuTab.THEME -> {
                var y = t + 16
                for (th in SvTheme.entries) {
                    g.fill(cx, y, cx + cw, y + 28, 0xFF1A1A20.toInt())
                    if (SuperVisualsClient.theme == th) g.fill(cx, y, cx + 3, y + 28, th.color)
                    g.fill(cx + 8, y + 7, cx + 20, y + 21, th.color)
                    g.drawString(font, th.title, cx + 28, y + 10, -1, true)
                    y += 34
                }
            }
        }
        super.render(g, mx, my, pt)
    }

    private fun drawToggle(g: GuiGraphics, x: Int, y: Int, w: Int, name: String, on: Boolean, c: Int) {
        g.fill(x, y, x + w, y + 26, 0xFF1A1A20.toInt())
        g.drawString(font, name, x + 8, y + 9, -1, true)
        g.fill(x + w - 28, y + 8, x + w - 6, y + 18, if (on) c else 0xFF2E2E38.toInt())
    }

    private fun drawAdjuster(g: GuiGraphics, x: Int, y: Int, w: Int, text: String, c: Int) {
        g.fill(x, y, x + w, y + 22, 0xFF1A1A20.toInt())
        g.drawString(font, text, x + 8, y + 7, -1, true)
        g.fill(x + w - 42, y + 4, x + w - 24, y + 18, c)
        g.drawCenteredString(font, "-", x + w - 33, y + 7, -1)
        g.fill(x + w - 20, y + 4, x + w - 2, y + 18, c)
        g.drawCenteredString(font, "+", x + w - 11, y + 7, -1)
    }

    override fun mouseClicked(mx: Double, my: Double, btn: Int): Boolean {
        if (btn == 0) {
            // Проверка захвата HUD для перетаскивания
            if (SuperVisualsClient.wmOn && mx in SuperVisualsClient.wmX.toDouble()..(SuperVisualsClient.wmX + 130.0) && my in SuperVisualsClient.wmY.toDouble()..(SuperVisualsClient.wmY + 18.0)) {
                dragTarget = 1; dragOffX = mx.toInt() - SuperVisualsClient.wmX; dragOffY = my.toInt() - SuperVisualsClient.wmY; return true
            }
            if (SuperVisualsClient.nearOn && mx in SuperVisualsClient.nearX.toDouble()..(SuperVisualsClient.nearX + 130.0) && my in SuperVisualsClient.nearY.toDouble()..(SuperVisualsClient.nearY + 40.0)) {
                dragTarget = 2; dragOffX = mx.toInt() - SuperVisualsClient.nearX; dragOffY = my.toInt() - SuperVisualsClient.nearY; return true
            }

            val l = width / 2 - w / 2; val t = height / 2 - h / 2
            var ty = t + 36
            for (tb in MenuTab.entries) {
                if (mx in (l + 6.0)..(l + 72.0) && my in ty.toDouble()..(ty + 18.0)) { SuperVisualsClient.tab = tb; return true }
                ty += 23
            }

            val cx = l + 88; val cw = w - 98
            when (SuperVisualsClient.tab) {
                MenuTab.HUD -> {
                    if (mx in cx.toDouble()..(cx + cw).toDouble()) {
                        if (my in (t + 16.0)..(t + 42.0)) SuperVisualsClient.wmOn = !SuperVisualsClient.wmOn
                        if (my in (t + 48.0)..(t + 74.0)) SuperVisualsClient.nearOn = !SuperVisualsClient.nearOn
                        if (my in (t + 80.0)..(t + 106.0)) {
                            SuperVisualsClient.brightOn = !SuperVisualsClient.brightOn
                            if (!SuperVisualsClient.brightOn) Minecraft.getInstance().options.gamma().set(1.0)
                        }
                    }
                }
                MenuTab.HAND -> {
                    if (mx in cx.toDouble()..(cx + cw).toDouble() && my in (t + 16.0)..(t + 42.0)) {
                        SuperVisualsClient.swingOn = !SuperVisualsClient.swingOn
                        SuperVisualsClient.customSwing = SuperVisualsClient.swingOn
                    }
                    val minusX = (cx + cw - 42.0)..(cx + cw - 24.0)
                    val plusX = (cx + cw - 20.0)..(cx + cw - 2.0)
                    if (my in (t + 48.0)..(t + 70.0)) {
                        if (mx in minusX) SuperVisualsClient.handX -= 0.05f else if (mx in plusX) SuperVisualsClient.handX += 0.05f
                    }
                    if (my in (t + 76.0)..(t + 98.0)) {
                        if (mx in minusX) SuperVisualsClient.handY -= 0.05f else if (mx in plusX) SuperVisualsClient.handY += 0.05f
                    }
                    if (my in (t + 104.0)..(t + 126.0)) {
                        if (mx in minusX) SuperVisualsClient.handZ -= 0.05f else if (mx in plusX) SuperVisualsClient.handZ += 0.05f
                    }
                    if (my in (t + 132.0)..(t + 154.0)) {
                    if (mx in minusX) SuperVisualsClient.handScale = (SuperVisualsClient.handScale - 0.05f).coerceAtLeast(0.2f)
else if (mx in plusX) SuperVisualsClient.handScale = (SuperVisualsClient.handScale + 0.05f).coerceAtMost(2.0f)
}
}
MenuTab.THEME -> {
var y = t + 16
for (th in SvTheme.entries) {
if (mx in cx.toDouble()..(cx + cw).toDouble() && my in y.toDouble()..(y + 28.0)) SuperVisualsClient.theme = th
y += 34
}
}
}
}
return super.mouseClicked(mx, my, btn)
}
override fun mouseDragged(mx: Double, my: Double, btn: Int, dx: Double, dy: Double): Boolean {
if (dragTarget == 1) { SuperVisualsClient.wmX = mx.toInt() - dragOffX; SuperVisualsClient.wmY = my.toInt() - dragOffY; return true }
if (dragTarget == 2) { SuperVisualsClient.nearX = mx.toInt() - dragOffX; SuperVisualsClient.nearY = my.toInt() - dragOffY; return true }
return super.mouseDragged(mx, my, btn, dx, dy)
}
override fun mouseReleased(mx: Double, my: Double, btn: Int): Boolean { dragTarget = 0; return super.mouseReleased(mx, my, btn) }
override fun isPauseScreen() = false
}
---

### Шаг 2. Код для миксина руки (уменьшение, X/Y/Z и Swing Animation)
Чтобы рука в игре реально уменьшалась, двигалась по X/Y/Z и имела плавную анимацию взмаха:
1. В левой колонке редактора откройте файл миксина в папке `src/client/java/com/supervisuals/client/mixin/` (он называется `ExampleClientMixin.java` или `SupervisualsClientMixin.java` — **оставьте имя класса таким же, как название файла**).
2. Замените его содержимое на этот код:

```java
package com.supervisuals.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.supervisuals.client.SuperVisualsClient;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class SupervisualsClientMixin {

    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void onRenderArmHead(AbstractClientPlayer player, float partialTicks, float pitch, InteractionHand hand, float swingProgress, ItemStack stack, float equippedProgress, PoseStack poseStack, SubmitNodeCollector collector, int combinedLight, CallbackInfo ci) {
        if (hand == InteractionHand.MAIN_HAND) {
            poseStack.translate(SuperVisualsClient.handX, SuperVisualsClient.handY, SuperVisualsClient.handZ);
            float s = SuperVisualsClient.handScale;
            poseStack.scale(s, s, s);

            if (SuperVisualsClient.customSwing && swingProgress > 0.0f) {
                float angle = (float) Math.sin(swingProgress * Math.PI);
                poseStack.mulPose(Axis.XP.rotationDegrees(-angle * 45.0f));
                poseStack.mulPose(Axis.YP.rotationDegrees(angle * 25.0f));
            }
        }
    }
}  