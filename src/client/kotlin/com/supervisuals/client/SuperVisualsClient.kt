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

enum class SvTheme(val title: String, val color: Int, val fog: Int) {
    ORANGE("Оранжевый", 0xFFFF6D00.toInt(), 0x1EFF6D00),
    PURPLE("Фиолетовый", 0xFF8A2BE2.toInt(), 0x1E8A2BE2),
    BLUE("Синий", 0xFF00B0FF.toInt(), 0x1E00B0FF),
    GREEN("Зелёный", 0xFF00E676.toInt(), 0x1E00E676)
}

class SuperVisualsClient : ClientModInitializer {
    companion object {
        var theme = SvTheme.ORANGE
        var hudOn = true
        var nearOn = true
        var fogOn = false
        var fpsOn = false

        // Позиции на экране (меняются перетаскиванием мышкой в меню)
        var hudX = 8; var hudY = 8
        var nearX = 8; var nearY = 32
    }

    override fun onInitializeClient() {
        val key = KeyBindingHelper.registerKeyBinding(KeyMapping("key.sv.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, KeyMapping.Category.MISC))

        ClientTickEvents.END_CLIENT_TICK.register(ClientTickEvents.EndTick { mc ->
            while (key.consumeClick()) if (mc.screen == null) mc.setScreen(CompactMenuScreen())
        })

        HudRenderCallback.EVENT.register(HudRenderCallback { g: GuiGraphics, _: DeltaTracker ->
            val mc = Minecraft.getInstance()
            val p = mc.player ?: return@HudRenderCallback
            val lvl = mc.level ?: return@HudRenderCallback
            if (mc.options.hideGui) return@HudRenderCallback
            val c = theme.color

            // Туман
            if (fogOn) g.fill(0, 0, g.guiWidth(), g.guiHeight(), theme.fog)

            // HUD (Ватермарка + FPS)
            if (hudOn) {
                val txt = "SuperVisuals | ${mc.fps} FPS"
                val w = mc.font.width(txt) + 14
                g.fill(hudX, hudY, hudX + w, hudY + 18, 0xCC121216.toInt())
                g.fill(hudX, hudY, hudX + 2, hudY + 18, c)
                g.drawString(mc.font, txt, hudX + 7, hudY + 5, -1, true)
            }

            // Better Near
            if (nearOn) {
                val near = lvl.players().filter { it != p && !it.isSpectator }.map { it.name.string to p.distanceTo(it).roundToInt() }.sortedBy { it.second }.take(6)
                val list = near.ifEmpty { if (mc.screen is CompactMenuScreen) listOf("Player" to 12) else emptyList() }
                if (list.isNotEmpty()) {
                    g.fill(nearX, nearY, nearX + 125, nearY + 16 + list.size * 11, 0xC5121216.toInt())
                    g.fill(nearX, nearY, nearX + 125, nearY + 2, c)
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

class CompactMenuScreen : Screen(Component.literal("SuperVisuals")) {
    private val w = 210; private val h = 185
    private var drag = 0; private var offX = 0; private var offY = 0

    override fun render(g: GuiGraphics, mx: Int, my: Int, pt: Float) {
        val l = width / 2 - w / 2; val t = height / 2 - h / 2; val c = SuperVisualsClient.theme.color

        // Красивое тёмное окно с верхней акцентной полоской
        g.fill(l, t, l + w, t + h, 0xF0111115.toInt())
        g.fill(l, t, l + w, t + 2, c)
        g.drawCenteredString(font, "SuperVisuals", width / 2, t + 10, c)

        drawCard(g, l + 12, t + 28, w - 24, "HUD (Ватермарка)", SuperVisualsClient.hudOn, c)
        drawCard(g, l + 12, t + 56, w - 24, "Better Near", SuperVisualsClient.nearOn, c)
        drawCard(g, l + 12, t + 84, w - 24, "Туман", SuperVisualsClient.fogOn, c)
        drawCard(g, l + 12, t + 112, w - 24, "FPS Boost", SuperVisualsClient.fpsOn, c)

        // Кнопка смены цвета
        g.fill(l + 12, t + 140, l + w - 12, t + 162, 0xFF1A1A22.toInt())
        g.fill(l + 18, t + 146, l + 28, t + 156, c)
        g.drawString(font, "Цвет: ${SuperVisualsClient.theme.title}", l + 34, t + 147, -1, true)

        g.drawCenteredString(font, "§7Двигай HUD и Near мышкой", width / 2, t + h - 13)
        super.render(g, mx, my, pt)
    }

    private fun drawCard(g: GuiGraphics, x: Int, y: Int, cw: Int, name: String, on: Boolean, c: Int) {
        g.fill(x, y, x + cw, y + 22, 0xFF1A1A22.toInt())
        g.drawString(font, name, x + 8, y + 7, -1, true)
        val sx = x + cw - 26; val sy = y + 6
        g.fill(sx, sy, sx + 20, sy + 10, if (on) c else 0xFF2E2E38.toInt())
        g.fill(if (on) sx + 11 else sx + 2, sy + 2, if (on) sx + 18 else sx + 9, sy + 8, -1)
    }

    override fun mouseClicked(mx: Double, my: Double, btn: Int): Boolean {
        if (btn == 0) {
            // Захват HUD или Near для перетаскивания
            if (SuperVisualsClient.hudOn && mx in SuperVisualsClient.hudX.toDouble()..(SuperVisualsClient.hudX + 125.0) && my in SuperVisualsClient.hudY.toDouble()..(SuperVisualsClient.hudY + 18.0)) {
                drag = 1; offX = mx.toInt() - SuperVisualsClient.hudX; offY = my.toInt() - SuperVisualsClient.hudY; return true
            }
            if (SuperVisualsClient.nearOn && mx in SuperVisualsClient.nearX.toDouble()..(SuperVisualsClient.nearX + 125.0) && my in SuperVisualsClient.nearY.toDouble()..(SuperVisualsClient.nearY + 40.0)) {
                drag = 2; offX = mx.toInt() - SuperVisualsClient.nearX; offY = my.toInt() - SuperVisualsClient.nearY; return true
            }

            val l = width / 2 - w / 2; val t = height / 2 - h / 2
            if (mx in (l + 12.0)..(l + w - 12.0)) {
                if (my in (t + 28.0)..(t + 50.0)) SuperVisualsClient.hudOn = !SuperVisualsClient.hudOn
                if (my in (t + 56.0)..(t + 78.0)) SuperVisualsClient.nearOn = !SuperVisualsClient.nearOn
                if (my in (t + 84.0)..(t + 106.0)) SuperVisualsClient.fogOn = !SuperVisualsClient.fogOn
                if (my in (t + 112.0)..(t + 134.0)) {
                    SuperVisualsClient.fpsOn = !SuperVisualsClient.fpsOn
                    val o = Minecraft.getInstance().options
                    o.cloudStatus().set(if (SuperVisualsClient.fpsOn) CloudStatus.OFF else CloudStatus.FANCY)
                    o.entityShadows().set(!SuperVisualsClient.fpsOn)
                    o.biomeBlendRadius().set(if (SuperVisualsClient.fpsOn) 0 else 2)
                    o.save()
                }
                if (my in (t + 140.0)..(t + 162.0)) {
                    val all = SvTheme.entries
                    SuperVisualsClient.theme = all[(SuperVisualsClient.theme.ordinal + 1) % all.size]
                }
            }
        }
        return super.mouseClicked(mx, my, btn)
    }

    override fun mouseDragged(mx: Double, my: Double, btn: Int, dx: Double, dy: Double): Boolean {
        if (drag == 1) { SuperVisualsClient.hudX = mx.toInt() - offX; SuperVisualsClient.hudY = my.toInt() - offY; return true }
        if (drag == 2) { SuperVisualsClient.nearX = mx.toInt() - offX; SuperVisualsClient.nearY = my.toInt() - offY; return true }
        return super.mouseDragged(mx, my, btn, dx, dy)
    }

    override fun mouseReleased(mx: Double, my: Double, btn: Int): Boolean { drag = 0; return super.mouseReleased(mx, my, btn) }
    override fun isPauseScreen() = false
}
 