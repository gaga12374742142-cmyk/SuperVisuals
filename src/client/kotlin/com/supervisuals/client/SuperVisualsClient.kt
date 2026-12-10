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
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.player.Player
import org.lwjgl.glfw.GLFW
import kotlin.math.*

enum class SvTheme(val title: String, val c1: Int, val c2: Int) {
    PULSE("Pulse", 0xFF9D4EDD.toInt(), 0xFF3A86FF.toInt()),
    REALLY("Really", 0xFFFF6D00.toInt(), 0xFFFF0055.toInt()),
    CYBER("Cyber", 0xFF00F5D4.toInt(), 0xFF00BBF9.toInt()),
    TOXIC("Toxic", 0xFF00E676.toInt(), 0xFF1DE9B6.toInt())
}

class Widget(val name: String, var x: Int, var y: Int, var w: Int = 100, var h: Int = 20, var on: Boolean = true)

class SuperVisualsClient : ClientModInitializer {
    companion object {
        var theme = SvTheme.PULSE
        val hud = Widget("Watermark", -1, 10, 180, 20)
        val target = Widget("TargetHUD", -1, -1, 140, 38)
        val near = Widget("Better Near", 10, 40, 130, 36)
        val keys = Widget("Keystrokes", 10, 130, 68, 56)
        val pots = Widget("Potions", 10, 195, 130, 30)
        var armorOn = true; var crossOn = true; var fpsOn = false
        val widgets = listOf(hud, target, near, keys, pots)
        var lastTarget: Player? = null; var timer = 0; var animHp = 20f
    }

    override fun onInitializeClient() {
        val key = KeyBindingHelper.registerKeyBinding(KeyMapping("key.sv.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, KeyMapping.Category.MISC))
        ClientTickEvents.END_CLIENT_TICK.register(ClientTickEvents.EndTick { mc ->
            while (key.consumeClick()) if (mc.screen == null) mc.setScreen(SvMenu())
            val hit = mc.crosshairPickEntity
            if (hit is Player && !hit.isSpectator && isReal(mc, hit)) { lastTarget = hit; timer = 80 }
            else if (timer > 0) timer-- else lastTarget = null
        })

        HudRenderCallback.EVENT.register(HudRenderCallback { g, _ ->
            val mc = Minecraft.getInstance(); val p = mc.player ?: return@HudRenderCallback; val lvl = mc.level ?: return@HudRenderCallback
            if (mc.options.hideGui) return@HudRenderCallback
            val sw = g.guiWidth(); val sh = g.guiHeight()
            val acc = lerp(theme.c1, theme.c2, ((sin(System.currentTimeMillis() / 600.0) + 1.0) / 2.0).toFloat())

            if (hud.on) {
                val ping = mc.connection?.getPlayerInfo(p.uuid)?.latency ?: 0
                val txt = "${mc.fps} FPS | ${ping}ms | ${p.blockX} ${p.blockY} ${p.blockZ}"
                hud.w = 42 + mc.font.width(txt); if (hud.x < 0) hud.x = (sw - hud.w) / 2
                box(g, hud.x, hud.y, hud.w, 20, acc); grad(g, hud.x + 3, hud.y + 3, 30, 14, theme.c1, theme.c2)
                g.drawCenteredString(mc.font, "SV", hud.x + 18, hud.y + 6, -1)
                g.drawString(mc.font, txt, hud.x + 38, hud.y + 6, 0xFFEAEAF2.toInt(), false)
            }
            if (target.on) {
                val t = lastTarget ?: if (mc.screen is SvMenu) p else null
                if (t != null) {
                    if (target.x < 0) { target.x = sw / 2 + 16; target.y = sh / 2 + 10 }
                    val hp = t.health.coerceIn(0f, t.maxHealth); animHp += (hp - animHp) * 0.15f
                    box(g, target.x, target.y, 140, 38, acc); grad(g, target.x + 5, target.y + 5, 28, 28, theme.c1, theme.c2)
                    g.drawCenteredString(mc.font, t.name.string.take(1).uppercase(), target.x + 19, target.y + 15, -1)
                    g.drawString(mc.font, t.name.string, target.x + 38, target.y + 6, -1, false)
                    g.drawString(mc.font, "§7${p.distanceTo(t).roundToInt()}m  §f${String.format("%.1f", hp)} HP", target.x + 38, target.y + 16, -1, false)
                    g.fill(target.x + 38, target.y + 27, target.x + 134, target.y + 33, 0xFF1C1C26.toInt())
                    grad(g, target.x + 38, target.y + 27, (96 * (animHp / t.maxHealth)).toInt().coerceAtLeast(4), 6, theme.c1, theme.c2)
                }
            }
            if (near.on) {
                val list = lvl.players().filter { it != p && !it.isSpectator && isReal(mc, it) }
                    .map { it.name.string to p.distanceTo(it).roundToInt() }.sortedBy { it.second }.take(6)
                    .ifEmpty { if (mc.screen is SvMenu) listOf("Player" to 10) else emptyList() }
                if (list.isNotEmpty()) {
                    near.h = 20 + list.size * 11; box(g, near.x, near.y, 130, near.h, acc)
                    g.drawString(mc.font, "Near (${list.size})", near.x + 6, near.y + 5, acc, false)
                    list.forEachIndexed { i, (n, d) ->
                        val ny = near.y + 19 + i * 11
                        g.drawString(mc.font, n, near.x + 6, ny, if (d <= 15) 0xFFFF4D6D.toInt() else -1, false)
                        val ds = "${d}m"; g.drawString(mc.font, ds, near.x + 124 - mc.font.width(ds), ny, 0xFF9A9AA8.toInt(), false)
                    }
                }
            }
            if (keys.on) {
                val o = mc.options
                listOf(Triple(23, 0, "W" to o.keyUp.isDown), Triple(0, 19, "A" to o.keyLeft.isDown),
                    Triple(23, 19, "S" to o.keyDown.isDown), Triple(46, 19, "D" to o.keyRight.isDown)).forEach { (dx, dy, kp) ->
                    keyBox(g, mc, keys.x + dx, keys.y + dy, 21, 17, kp.first, kp.second, acc)
                }
                keyBox(g, mc, keys.x, keys.y + 38, 67, 15, "SPACE", o.keyJump.isDown, acc)
            }
            if (pots.on) {
                val effs = p.activeEffects.toList()
                if (effs.isNotEmpty() || mc.screen is SvMenu) {
                    pots.h = 20 + max(1, effs.size) * 11; box(g, pots.x, pots.y, 130, pots.h, acc)
                    g.drawString(mc.font, "Potions", pots.x + 6, pots.y + 5, acc, false)
                    if (effs.isEmpty()) g.drawString(mc.font, "Strength II  01:30", pots.x + 6, pots.y + 19, -1, false)
                    else effs.forEachIndexed { i, e ->
                        val py = pots.y + 19 + i * 11; val s = e.duration / 20
                        g.drawString(mc.font, "${e.effect.value().displayName.string} ${e.amplifier + 1}", pots.x + 6, py, -1, false)
                        val ts = String.format("%02d:%02d", s / 60, s % 60)
                        g.drawString(mc.font, ts, pots.x + 124 - mc.font.width(ts), py, acc, false)
                    }
                }
            }
            if (armorOn) listOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET).forEachIndexed { i, sl ->
                val st = p.getItemBySlot(sl)
                if (!st.isEmpty) { g.renderItem(st, sw / 2 + 12 + i * 18, sh - 55); g.renderItemDecorations(mc.font, st, sw / 2 + 12 + i * 18, sh - 55) }
            }
            if (crossOn) {
                val cx = sw / 2; val cy = sh / 2
                g.fill(cx - 5, cy, cx - 2, cy + 1, acc); g.fill(cx + 3, cy, cx + 6, cy + 1, acc)
                g.fill(cx, cy - 5, cx + 1, cy - 2, acc); g.fill(cx, cy + 3, cx + 1, cy + 6, acc)
            }
        })
    }
}

private fun isReal(mc: Minecraft, p: Player): Boolean {
    val n = p.name.string
    return n.isNotBlank() && !n.startsWith("CIT-") && !n.contains(" ") && mc.connection?.getPlayerInfo(p.uuid) != null
}
private fun boostFps(on: Boolean) {
    val o = Minecraft.getInstance().options
    o.cloudStatus().set(if (on) CloudStatus.OFF else CloudStatus.FANCY)
    o.entityShadows().set(!on)
    o.biomeBlendRadius().set(if (on) 0 else 2)
    o.simulationDistance().set(if (on) 5 else 12)
    o.renderDistance().set(if (on) 8 else 12)
    o.bobView().set(!on)
    o.save()
}
private fun box(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, acc: Int) {
    g.fill(x - 1, y - 1, x + w + 1, y + h + 1, (acc and 0x00FFFFFF) or 0x44000000)
    g.fill(x, y, x + w, y + h, 0xE60B0B10.toInt())
}
private fun grad(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, c1: Int, c2: Int) {
    for (dx in 0 until w) g.fill(x + dx, y, x + dx + 1, y + h, lerp(c1, c2, dx.toFloat() / w.coerceAtLeast(1)))
}
private fun keyBox(g: GuiGraphics, mc: Minecraft, x: Int, y: Int, w: Int, h: Int, t: String, on: Boolean, acc: Int) {
    g.fill(x, y, x + w, y + h, if (on) acc else 0xDC0B0B10.toInt())
    g.drawCenteredString(mc.font, t, x + w / 2, y + (h - 8) / 2, if (on) 0xFF09090D.toInt() else -1)
}
private fun lerp(c1: Int, c2: Int, t: Float): Int {
    val f = t.coerceIn(0f, 1f)
    fun ch(s: Int) = (((c1 ushr s) and 0xFF) + (((c2 ushr s) and 0xFF) - ((c1 ushr s) and 0xFF)) * f).toInt()
    return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

class SvMenu : Screen(Component.literal("SV")) {
    private var drag: Widget? = null; private var ox = 0; private var oy = 0
    override fun render(g: GuiGraphics, mx: Int, my: Int, pt: Float) {
        val w = 260; val h = 165; val l = width / 2 - w / 2; val t = height / 2 - h / 2; val th = SuperVisualsClient.theme
        box(g, l, t, w, h, th.c1); grad(g, l, t, w, 2, th.c1, th.c2)
        g.drawString(font, "SUPERVISUALS", l + 10, t + 9, th.c1, false)
        val items = listOf("Watermark" to SuperVisualsClient.hud.on, "TargetHUD" to SuperVisualsClient.target.on,
            "Better Near" to SuperVisualsClient.near.on, "Keystrokes" to SuperVisualsClient.keys.on,
            "Potions" to SuperVisualsClient.pots.on, "Armor HUD" to SuperVisualsClient.armorOn,
            "Crosshair" to SuperVisualsClient.crossOn, "FPS Boost" to SuperVisualsClient.fpsOn)
        items.forEachIndexed { i, (name, on) ->
val bx = l + 10 + (i % 2) * 122; val by = t + 26 + (i / 2) * 24
g.fill(bx, by, bx + 118, by + 20, 0xFF15151E.toInt())
g.drawString(font, name, bx + 6, by + 6, if (on) -1 else 0xFF777788.toInt(), false)
g.fill(bx + 104, by + 6, bx + 112, by + 14, if (on) th.c1 else 0xFF2B2B38.toInt())
}
g.fill(l + 10, t + 126, l + w - 10, t + 146, 0xFF15151E.toInt())
g.drawCenteredString(font, "Тема: ${th.title} (клик)", width / 2, t + 132, th.c1)
g.drawCenteredString(font, "§8Тяни элементы HUD мышкой", width / 2, t + 152, -1)
super.render(g, mx, my, pt)
}
override fun mouseClicked(e: MouseButtonEvent, dbl: Boolean): Boolean {
if (e.button() == 0) {
val mx = e.x().toInt(); val my = e.y().toInt()
SuperVisualsClient.widgets.firstOrNull { it.on && mx in it.x..(it.x + it.w) && my in it.y..(it.y + it.h) }?.let {
drag = it; ox = mx - it.x; oy = my - it.y; return true
}
val l = width / 2 - 130; val t = height / 2 - 82
for (i in 0..7) {
val bx = l + 10 + (i % 2) * 122; val by = t + 26 + (i / 2) * 24
if (mx in bx..(bx + 118) && my in by..(by + 20)) when (i) {
0 -> SuperVisualsClient.hud.on = !SuperVisualsClient.hud.on
1 -> SuperVisualsClient.target.on = !SuperVisualsClient.target.on
2 -> SuperVisualsClient.near.on = !SuperVisualsClient.near.on
3 -> SuperVisualsClient.keys.on = !SuperVisualsClient.keys.on
4 -> SuperVisualsClient.pots.on = !SuperVisualsClient.pots.on
5 -> SuperVisualsClient.armorOn = !SuperVisualsClient.armorOn
6 -> SuperVisualsClient.crossOn = !SuperVisualsClient.crossOn
7 -> { SuperVisualsClient.fpsOn = !SuperVisualsClient.fpsOn; boostFps(SuperVisualsClient.fpsOn) }
}
}
if (mx in (l + 10)..(l + 250) && my in (t + 126)..(t + 146)) {
val all = SvTheme.entries; SuperVisualsClient.theme = all[(SuperVisualsClient.theme.ordinal + 1) % all.size]
}
}
return super.mouseClicked(e, dbl)
}
override fun mouseDragged(e: MouseButtonEvent, dx: Double, dy: Double): Boolean {
drag?.let { it.x = e.x().toInt() - ox; it.y = e.y().toInt() - oy; return true }
return super.mouseDragged(e, dx, dy)
}
override fun mouseReleased(e: MouseButtonEvent): Boolean { drag = null; return super.mouseReleased(e) }
override fun isPauseScreen() = false
}