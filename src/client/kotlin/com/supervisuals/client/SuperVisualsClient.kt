package com.supervisuals.client

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback
import net.minecraft.client.*
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class SvTheme(val title: String, val color: Int) {
    ORANGE("Оранжевый", 0xFFFF6D00.toInt()),
    PURPLE("Фиолетовый", 0xFF8A2BE2.toInt()),
    BLUE("Синий", 0xFF00B0FF.toInt()),
    GREEN("Зелёный", 0xFF00E676.toInt())
}

class SuperVisualsClient : ClientModInitializer {
    companion object {
        var theme = SvTheme.ORANGE
        var hudOn = true
        var nearOn = true
        var fpsOn = false

        var hudX = -1; var hudY = 10
        var hudW = 150
        var nearX = 10; var nearY = 44
        var nearH = 38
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

            if (hudOn) {
                val ping = mc.connection?.getPlayerInfo(p.uuid)?.latency ?: 0
                val stats = "${ping} ms  •  ${mc.fps} FPS"
                hudW = 36 + mc.font.width(stats) + 12
                if (hudX < 0) hudX = (g.guiWidth() - hudW) / 2

                pill(g, hudX, hudY, hudW, 20, 0xEC09090D.toInt())
                pillBorder(g, hudX, hudY, hudW, 20, (c and 0x00FFFFFF) or 0x66000000)
                pill(g, hudX + 4, hudY + 3, 24, 14, c)
                g.drawCenteredString(mc.font, "SW", hudX + 16, hudY + 6, 0xFF09090D.toInt())
                g.drawString(mc.font, stats, hudX + 34, hudY + 6, 0xFFF4F4F8.toInt(), false)
            }

            if (nearOn) {
                val conn = mc.connection
                val near = lvl.players().filter {
                    val name = it.name.string
                    it != p && !it.isSpectator && it.uuid.version() == 4 &&
                        name.isNotBlank() && !name.startsWith("CIT-") &&
                        conn?.getPlayerInfo(it.uuid) != null
                }.map { it.name.string to p.distanceTo(it).roundToInt() }.sortedBy { it.second }.take(6)

                val list = near.ifEmpty { if (mc.screen is CompactMenuScreen) listOf("Player" to 12) else emptyList() }
                if (list.isNotEmpty()) {
                    nearH = 20 + list.size * 12
                    pill(g, nearX, nearY, 134, nearH, 0xE209090D.toInt())
                    pillBorder(g, nearX, nearY, 134, nearH, 0x33FFFFFF)
                    g.fill(nearX + 8, nearY + 16, nearX + 126, nearY + 17, (c and 0x00FFFFFF) or 0x66000000)
                    g.drawString(mc.font, "Near", nearX + 8, nearY + 5, c, false)
                    g.drawString(mc.font, "${near.size}", nearX + 118, nearY + 5, 0xFF8E8E98.toInt(), false)

                    var ny = nearY + 20
                    for ((name, d) in list) {
                        val col = if (d <= 15) 0xFFFF5252.toInt() else 0xFFEAEAF0.toInt()
                        g.drawString(mc.font, name, nearX + 8, ny, col, false)
                        val ds = "${d}m"
                        g.drawString(mc.font, ds, nearX + 126 - mc.font.width(ds), ny, 0xFF9A9AA6.toInt(), false)
                        ny += 12
                    }
                }
            }
        })
    }
}

fun pill(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, col: Int) {
    val r = (h / 2).coerceAtMost(w / 2)
    for (dy in 0 until h) {
        val cy = if (dy < r) r - dy - 0.5 else if (dy >= h - r) dy - (h - r) + 0.5 else 0.0
        val inset = if (cy > 0) (r - sqrt((r * r - cy * cy).coerceAtLeast(0.0))).roundToInt() else 0
        g.fill(x + inset, y + dy, x + w - inset, y + dy + 1, col)
    }
}

fun pillBorder(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, col: Int) {
    val r = (h / 2).coerceAtMost(w / 2)
    for (dy in 0 until h) {
        val cy = if (dy < r) r - dy - 0.5 else if (dy >= h - r) dy - (h - r) + 0.5 else 0.0
        val inset = if (cy > 0) (r - sqrt((r * r - cy * cy).coerceAtLeast(0.0))).roundToInt() else 0
        if (dy == 0 || dy == h - 1) {
            g.fill(x + inset, y + dy, x + w - inset, y + dy + 1, col)
        } else {
            g.fill(x + inset, y + dy, x + inset + 1, y + dy + 1, col)
            g.fill(x + w - inset - 1, y + dy, x + w - inset, y + dy + 1, col)
        }
    }
}

class CompactMenuScreen : Screen(Component.literal("SuperVisuals")) {
    private val w = 216; private val h = 158
    private var drag = 0; private var offX = 0; private var offY = 0

    override fun render(g: GuiGraphics, mx: Int, my: Int, pt: Float) {
        val l = width / 2 - w / 2; val t = height / 2 - h / 2; val c = SuperVisualsClient.theme.color

        g.fill(l, t, l + w, t + h, 0xEE0D0D12.toInt())
        g.fill(l, t, l + w, t + 2, c)
        g.drawCenteredString(font, "SuperVisuals", width / 2, t + 10, c)

        drawCard(g, l + 12, t + 28, w - 24, "HUD (SW)", SuperVisualsClient.hudOn, c)
        drawCard(g, l + 12, t + 56, w - 24, "Better Near", SuperVisualsClient.nearOn, c)
        drawCard(g, l + 12, t + 84, w - 24, "FPS Boost", SuperVisualsClient.fpsOn, c)

        g.fill(l + 12, t + 112, l + w - 12, t + 134, 0xFF17171F.toInt())
        g.fill(l + 18, t + 118, l + 28, t + 128, c)
        g.drawString(font, "Цвет: ${SuperVisualsClient.theme.title}", l + 34, t + 119, -1, false)

        g.drawCenteredString(font, "§7Тяни SW и Near мышкой", width / 2, t + h - 13, -1)
        super.render(g, mx, my, pt)
    }

    private fun drawCard(g: GuiGraphics, x: Int, y: Int, cw: Int, name: String, on: Boolean, c: Int) {
        g.fill(x, y, x + cw, y + 22, 0xFF17171F.toInt())
        g.drawString(font, name, x + 8, y + 7, -1, false)
        val sx = x + cw - 26; val sy = y + 6
        g.fill(sx, sy, sx + 20, sy + 10, if (on) c else 0xFF2B2B36.toInt())
        g.fill(if (on) sx + 11 else sx + 2, sy + 2, if (on) sx + 18 else sx + 9, sy + 8, -1)
    }

    override fun mouseClicked(event: MouseButtonEvent, isDoubleClick: Boolean): Boolean {
        if (event.button() == 0) {
            val mx = event.x(); val my = event.y()
            if (SuperVisualsClient.hudOn && mx in SuperVisualsClient.hudX.toDouble()..(SuperVisualsClient.hudX + SuperVisualsClient.hudW).toDouble() && my in SuperVisualsClient.hudY.toDouble()..(SuperVisualsClient.hudY + 20.0)) {
                drag = 1; offX = mx.toInt() - SuperVisualsClient.hudX; offY = my.toInt() - SuperVisualsClient.hudY; return true
            }
            if (SuperVisualsClient.nearOn && mx in SuperVisualsClient.nearX.toDouble()..(SuperVisualsClient.nearX + 134.0) && my in SuperVisualsClient.nearY.toDouble()..(SuperVisualsClient.nearY + SuperVisualsClient.nearH).toDouble()) {
                drag = 2; offX = mx.toInt() - SuperVisualsClient.nearX; offY = my.toInt() - SuperVisualsClient.nearY; return true
            }

            val l = width / 2 - w / 2; val t = height / 2 - h / 2
            if (mx in (l + 12.0)..(l + w - 12.0)) {
                if (my in (t + 28.0)..(t + 50.0)) SuperVisualsClient.hudOn = !SuperVisualsClient.hudOn
                if (my in (t + 56.0)..(t + 78.0)) SuperVisualsClient.nearOn = !SuperVisualsClient.nearOn
                if (my in (t + 84.0)..(t + 106.0)) {
                    SuperVisualsClient.fpsOn = !SuperVisualsClient.fpsOn
                    val o = Minecraft.getInstance().options
                    o.cloudStatus().set(if (SuperVisualsClient.fpsOn) CloudStatus.OFF else CloudStatus.FANCY)
                    o.entityShadows().set(!SuperVisualsClient.fpsOn)
                    o.biomeBlendRadius().set(if (SuperVisualsClient.fpsOn) 0 else 2)
                    o.save()
                }
                if (my in (t + 112.0)..(t + 134.0)) {
                    val all = SvTheme.entries
                    SuperVisualsClient.theme = all[(SuperVisualsClient.theme.ordinal + 1) % all.size]
                }
            }
        }
        return super.mouseClicked(event, isDoubleClick)
    }

    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        if (drag == 1) { SuperVisualsClient.hudX = event.x().toInt() - offX; SuperVisualsClient.hudY = event.y().toInt() - offY; return true }
        if (drag == 2) { SuperVisualsClient.nearX = event.x().toInt() - offX; SuperVisualsClient.nearY = event.y().toInt() - offY; return true }
        return super.mouseDragged(event, dx, dy)
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        drag = 0
        return super.mouseReleased(event)
    }

    override fun isPauseScreen() = false
}
