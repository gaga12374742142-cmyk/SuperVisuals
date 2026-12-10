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
import net.minecraft.server.level.ParticleStatus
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

class Widget(val name: String, var x: Float, var y: Float, var w: Float = 100f, var h: Float = 20f, var on: Boolean = true) {
    var tx = x; var ty = y; var anim = if (on) 1f else 0f
}

class SuperVisualsClient : ClientModInitializer {
    companion object {
        var theme = SvTheme.PULSE
        val hud = Widget("Watermark", -1f, 8f, 110f, 16f)
        val target = Widget("TargetHUD", -1f, -1f, 134f, 36f)
        val near = Widget("Better Near", 10f, 34f, 124f, 34f)
        val keys = Widget("Keystrokes", 10f, 120f, 64f, 52f)
        val pots = Widget("Potions", 10f, 182f, 124f, 28f)
        var armorOn = true; var crossOn = true; var fpsOn = false
        val widgets = listOf(hud, target, near, keys, pots)

        var lastTarget: Player? = null; var timer = 0; var animHp = 20f; var targetAlpha = 0f
        var nearAnimH = 20f; var potsAnimH = 20f
        val keyAnims = FloatArray(5)
        var cachedNear: List<Pair<String, Int>> = emptyList()
        var cachedMini = "0 FPS • 0ms"
        var tick = 0; var savedDist = 8; var lastNs = System.nanoTime()
    }

    override fun onInitializeClient() {
        val key = KeyBindingHelper.registerKeyBinding(KeyMapping("key.sv.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, KeyMapping.Category.MISC))
        ClientTickEvents.END_CLIENT_TICK.register(ClientTickEvents.EndTick { mc ->
            while (key.consumeClick()) if (mc.screen == null) mc.setScreen(SvMenu())
            val p = mc.player ?: return@EndTick; val lvl = mc.level ?: return@EndTick
            val hit = mc.crosshairPickEntity
            if (hit is Player && hit != p && !hit.isSpectator && isReal(mc, hit)) { lastTarget = hit; timer = 70 }
            else if (timer > 0) timer-- else lastTarget = null

            if (++tick % 5 == 0) {
                val ping = mc.connection?.getPlayerInfo(p.uuid)?.latency ?: 0
                cachedMini = "${mc.fps} FPS • ${ping}ms"
                cachedNear = lvl.players().asSequence().filter { it != p && !it.isSpectator && isReal(mc, it) }
                    .map { it.name.string to p.distanceTo(it).roundToInt() }.sortedBy { it.second }.take(6).toList()
            }
        })

        HudRenderCallback.EVENT.register(HudRenderCallback { g, _ ->
            val mc = Minecraft.getInstance(); val p = mc.player ?: return@HudRenderCallback
            if (mc.options.hideGui) return@HudRenderCallback
            val now = System.nanoTime()
            val dt = ((now - lastNs) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
            lastNs = now
            val sp = 1f - exp(-14f * dt)

            val sw = g.guiWidth(); val sh = g.guiHeight()
            val wave = ((sin(System.currentTimeMillis() / 550.0) + 1.0) / 2.0).toFloat()
            val acc = lerp(theme.c1, theme.c2, wave)

            widgets.forEach {
                it.x += (it.tx - it.x) * sp; it.y += (it.ty - it.y) * sp
                it.anim += ((if (it.on) 1f else 0f) - it.anim) * sp
            }

            // 1. МАЛЕНЬКАЯ ГЛАДКАЯ КАПСУЛА SV
            if (hud.anim > 0.02f) {
                val tw = mc.font.width(cachedMini)
                hud.w = 28f + tw
                if (hud.tx < 0f) { hud.tx = (sw - hud.w) / 2f; hud.x = hud.tx }
                val hx = hud.x.roundToInt(); val hy = (hud.y - (1f - hud.anim) * 10f).roundToInt(); val hw = hud.w.roundToInt()
                pillGlow(g, hx, hy, hw, 16, withAlpha(acc, (0x38 * hud.anim).toInt()))
                pill(g, hx, hy, hw, 16, withAlpha(0x0B0B10, (0xE8 * hud.anim).toInt()))
                pillGrad(g, hx + 2, hy + 2, 18, 12, withAlpha(theme.c1, (255 * hud.anim).toInt()), withAlpha(theme.c2, (255 * hud.anim).toInt()))
                g.drawCenteredString(mc.font, "SV", hx + 11, hy + 4, withAlpha(0xFFFFFF, (255 * hud.anim).toInt()))
                g.drawString(mc.font, cachedMini, hx + 24, hy + 4, withAlpha(0xEAEAF2, (255 * hud.anim).toInt()), false)
            }

            // 2. ПЛАВНЫЙ TARGET HUD
            val activeT = if (target.on) (lastTarget ?: if (mc.screen is SvMenu) p else null) else null
            targetAlpha += ((if (activeT != null) 1f else 0f) - targetAlpha) * sp
            if (targetAlpha > 0.02f) {
                if (target.tx < 0f) { target.tx = sw / 2f + 16f; target.ty = sh / 2f + 10f; target.x = target.tx; target.y = target.ty }
                val t = activeT ?: lastTarget ?: p
                val hp = t.health.coerceIn(0f, t.maxHealth)
                animHp += (hp - animHp) * sp
                val tx = (target.x + (1f - targetAlpha) * 8f).roundToInt(); val ty = target.y.roundToInt()
                val a255 = (255 * targetAlpha).toInt()
                roundGlow(g, tx, ty, 134, 36, 8, withAlpha(acc, (0x35 * targetAlpha).toInt()))
                roundBox(g, tx, ty, 134, 36, 8, withAlpha(0x0B0B10, (0xE8 * targetAlpha).toInt()))
                roundGrad(g, tx + 5, ty + 5, 26, 26, 6, withAlpha(theme.c1, a255), withAlpha(theme.c2, a255))
                g.drawCenteredString(mc.font, t.name.string.take(1).uppercase(), tx + 18, ty + 14, withAlpha(0xFFFFFF, a255))
                g.drawString(mc.font, t.name.string, tx + 36, ty + 6, withAlpha(0xFFFFFF, a255), false)
                g.drawString(mc.font, "${p.distanceTo(t).roundToInt()}m • ${String.format("%.1f", hp)} HP", tx + 36, ty + 16, withAlpha(0xB4B4C4, a255), false)
                pill(g, tx + 36, ty + 26, 90, 5, withAlpha(0x1C1C26, a255))
                val bw = (90f * (animHp / t.maxHealth)).roundToInt().coerceIn(5, 90)
                pillGrad(g, tx + 36, ty + 26, bw, 5, withAlpha(theme.c1, a255), withAlpha(theme.c2, a255))
            }

            // 3. BETTER NEAR С ПЛАВНОЙ ВЫСОТОЙ
            if (near.anim > 0.02f) {
                val list = cachedNear.ifEmpty { if (mc.screen is SvMenu) listOf("Player" to 10) else emptyList() }
                if (list.isNotEmpty()) {
                    val goalH = 19f + list.size * 11f
                    nearAnimH += (goalH - nearAnimH) * sp
                    val nx = near.x.roundToInt(); val ny = near.y.roundToInt(); val nh = nearAnimH.roundToInt()
                    val a255 = (255 * near.anim).toInt()
                    roundBox(g, nx, ny, 124, nh, 7, withAlpha(0x0B0B10, (0xE4 * near.anim).toInt()))
                    g.drawString(mc.font, "Near (${cachedNear.size})", nx + 7, ny + 5, withAlpha(acc, a255), false)
                    list.forEachIndexed { i, (n, d) ->
                        val iy = ny + 18 + i * 11
                        if (iy + 9 <= ny + nh) {
                            g.drawString(mc.font, n, nx + 7, iy, withAlpha(if (d <= 15) 0xFF4D6D else 0xFFFFFF, a255), false)
                            val ds = "${d}m"; g.drawString(mc.font, ds, nx + 117 - mc.font.width(ds), iy, withAlpha(0x9A9AA8, a255), false)
                        }
                    }
                }
            }

            // 4. KEYSTROKES С ПЛАВНОЙ ПОДСВЕТКОЙ НАЖАТИЙ
            if (keys.anim > 0.02f) {
                val o = mc.options
                val states = booleanArrayOf(o.keyUp.isDown, o.keyLeft.isDown, o.keyDown.isDown, o.keyRight.isDown, o.keyJump.isDown)
                for (i in 0..4) keyAnims[i] += ((if (states[i]) 1f else 0f) - keyAnims[i]) * (sp * 1.4f).coerceAtMost(1f)
                val kx = keys.x.roundToInt(); val ky = keys.y.roundToInt()
                keyPill(g, mc, kx + 22, ky, 20, 16, "W", keyAnims[0], keys.anim, acc)
                keyPill(g, mc, kx, ky + 18, 20, 16, "A", keyAnims[1], keys.anim, acc)
                keyPill(g, mc, kx + 22, ky + 18, 20, 16, "S", keyAnims[2], keys.anim, acc)
                keyPill(g, mc, kx + 44, ky + 18, 20, 16, "D", keyAnims[3], keys.anim, acc)
                keyPill(g, mc, kx, ky + 36, 64, 14, "SPACE", keyAnims[4], keys.anim, acc)
            }

            // 5. POTIONS С ПЛАВНОЙ ВЫСОТОЙ
            if (pots.anim > 0.02f) {
                val effs = p.activeEffects
                if (effs.isNotEmpty() || mc.screen is SvMenu) {
                    val goalH = 19f + max(1, effs.size) * 11f
                    potsAnimH += (goalH - potsAnimH) * sp
                    val px = pots.x.roundToInt(); val py = pots.y.roundToInt(); val ph = potsAnimH.roundToInt()
                    val a255 = (255 * pots.anim).toInt()
                    roundBox(g, px, py, 124, ph, 7, withAlpha(0x0B0B10, (0xE4 * pots.anim).toInt()))
                    g.drawString(mc.font, "Potions", px + 7, py + 5, withAlpha(acc, a255), false)
                    if (effs.isEmpty()) g.drawString(mc.font, "Strength II  01:30", px + 7, py + 18, withAlpha(0xFFFFFF, a255), false)
                    else {
                        var i = 0
                        for (e in effs) {
                            val iy = py + 18 + i++ * 11
                            if (iy + 9 <= py + ph) {
                                val s = e.duration / 20
g.drawString(mc.font, "${e.effect.value().displayName.string} ${e.amplifier + 1}", px + 7, iy, withAlpha(0xFFFFFF, a255), false)
val ts = String.format("%02d:%02d", s / 60, s % 60)
g.drawString(mc.font, ts, px + 117 - mc.font.width(ts), iy, withAlpha(acc, a255), false)
}
}
}
}
}
// 6. ARMOR HUD
if (armorOn) {
val slots = arrayOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)
for (i in 0..3) {
val st = p.getItemBySlot(slots[i])
if (!st.isEmpty) { g.renderItem(st, sw / 2 + 12 + i * 18, sh - 55); g.renderItemDecorations(mc.font, st, sw / 2 + 12 + i * 18, sh - 55) }
}
}
// 7. PULSE CROSSHAIR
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
if (on) SuperVisualsClient.savedDist = o.renderDistance().get()
o.cloudStatus().set(if (on) CloudStatus.OFF else CloudStatus.FANCY)
o.entityShadows().set(!on)
o.biomeBlendRadius().set(if (on) 0 else 2)
o.particles().set(if (on) ParticleStatus.MINIMAL else ParticleStatus.ALL)
o.renderDistance().set(if (on) min(6, SuperVisualsClient.savedDist) else SuperVisualsClient.savedDist)
o.bobView().set(!on)
o.save()
}
private fun withAlpha(col: Int, a: Int) = (col and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)
private fun pill(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, col: Int) = roundBox(g, x, y, w, h, h / 2, col)
private fun pillGrad(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, c1: Int, c2: Int) = roundGrad(g, x, y, w, h, h / 2, c1, c2)
private fun pillGlow(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, col: Int) = roundGlow(g, x, y, w, h, h / 2, col)
private fun roundGlow(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, r: Int, col: Int) = roundBox(g, x - 2, y - 2, w + 4, h + 4, r + 2, col)
private fun roundBox(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, r: Int, col: Int) {
if (w <= 0 || h <= 0) return
val rad = r.coerceAtMost(min(w, h) / 2)
for (dy in 0 until h) {
val cy = if (dy < rad) rad - dy - 0.5 else if (dy >= h - rad) dy - (h - rad) + 0.5 else 0.0
val ins = if (cy > 0) (rad - sqrt((rad * rad - cy * cy).coerceAtLeast(0.0))).roundToInt() else 0
g.fill(x + ins, y + dy, x + w - ins, y + dy + 1, col)
}
}
private fun roundGrad(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, r: Int, c1: Int, c2: Int) {
if (w <= 0 || h <= 0) return
val rad = r.coerceAtMost(min(w, h) / 2)
for (dy in 0 until h) {
val cy = if (dy < rad) rad - dy - 0.5 else if (dy >= h - rad) dy - (h - rad) + 0.5 else 0.0
val ins = if (cy > 0) (rad - sqrt((rad * rad - cy * cy).coerceAtLeast(0.0))).roundToInt() else 0
val span = w - ins * 2
if (span > 0) {
val step = max(1, span / 16)
var dx = ins
while (dx < w - ins) {
val ew = min(dx + step, w - ins)
g.fill(x + dx, y + dy, x + ew, y + dy + 1, lerp(c1, c2, dx.toFloat() / w.coerceAtLeast(1)))
dx += step
}
}
}
}
private fun keyPill(g: GuiGraphics, mc: Minecraft, x: Int, y: Int, w: Int, h: Int, t: String, pressAnim: Float, visAnim: Float, acc: Int) {
val bg = lerp(withAlpha(0x0B0B10, (0xE0 * visAnim).toInt()), withAlpha(acc, (255 * visAnim).toInt()), pressAnim)
val tc = lerp(withAlpha(0xEAEAF2, (255 * visAnim).toInt()), withAlpha(0x09090D, (255 * visAnim).toInt()), pressAnim)
roundBox(g, x, y, w, h, 4, bg)
g.drawCenteredString(mc.font, t, x + w / 2, y + (h - 8) / 2, tc)
}
private fun lerp(c1: Int, c2: Int, t: Float): Int {
val f = t.coerceIn(0f, 1f)
fun ch(s: Int) = (((c1 ushr s) and 0xFF) + (((c2 ushr s) and 0xFF) - ((c1 ushr s) and 0xFF)) * f).toInt()
return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}
class SvMenu : Screen(Component.literal("SV")) {
private var drag: Widget? = null; private var ox = 0f; private var oy = 0f
private var openAnim = 0f; private var lastNs = System.nanoTime()
private val swAnims = FloatArray(8)
override fun init() {
val states = getStates()
for (i in 0..7) swAnims[i] = if (states[i]) 1f else 0f
}
private fun getStates() = booleanArrayOf(
SuperVisualsClient.hud.on, SuperVisualsClient.target.on, SuperVisualsClient.near.on, SuperVisualsClient.keys.on,
SuperVisualsClient.pots.on, SuperVisualsClient.armorOn, SuperVisualsClient.crossOn, SuperVisualsClient.fpsOn
)
override fun render(g: GuiGraphics, mx: Int, my: Int, pt: Float) {
val now = System.nanoTime()
val dt = ((now - lastNs) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
lastNs = now
val sp = 1f - exp(-16f * dt)
openAnim += (1f - openAnim) * sp
val w = 264; val h = 168
val l = width / 2 - w / 2
val t = (height / 2 - h / 2 + (1f - openAnim) * 14f).roundToInt()
val th = SuperVisualsClient.theme
val a255 = (255 * openAnim).toInt()
roundGlow(g, l, t, w, h, 10, withAlpha(th.c1, (0x35 * openAnim).toInt()))
roundBox(g, l, t, w, h, 10, withAlpha(0x0B0B10, (0xF2 * openAnim).toInt()))
pillGrad(g, l + 12, t + 4, w - 24, 2, withAlpha(th.c1, a255), withAlpha(th.c2, a255))
g.drawString(font, "SUPERVISUALS", l + 12, t + 11, withAlpha(th.c1, a255), false)
val names = arrayOf("Watermark", "TargetHUD", "Better Near", "Keystrokes", "Potions", "Armor HUD", "Crosshair", "FPS Boost")
val states = getStates()
for (i in 0..7) {
swAnims[i] += ((if (states[i]) 1f else 0f) - swAnims[i]) * sp
val bx = l + 12 + (i % 2) * 122; val by = t + 28 + (i / 2) * 24
roundBox(g, bx, by, 118, 20, 5, withAlpha(0x15151E, (0xF0 * openAnim).toInt()))
g.drawString(font, names[i], bx + 7, by + 6, lerp(withAlpha(0x777788, a255), withAlpha(0xFFFFFF, a255), swAnims[i]), false)
val sx = bx + 94; val sy = by + 6
pill(g, sx, sy, 18, 8, lerp(withAlpha(0x282834, a255), withAlpha(th.c1, a255), swAnims[i]))
val knobX = sx + 2 + (8f * swAnims[i]).roundToInt()
pill(g, knobX, sy + 1, 6, 6, withAlpha(0xFFFFFF, a255))
}
pill(g, l + 12, t + 128, w - 24, 20, withAlpha(0x15151E, (0xF0 * openAnim).toInt()))
g.drawCenteredString(font, "Тема: ${th.title} (клик)", width / 2, t + 134, withAlpha(th.c1, a255))
g.drawCenteredString(font, "Тяни элементы HUD мышкой", width / 2, t + 153, withAlpha(0x6E6E7E, a255))
super.render(g, mx, my, pt)
}
override fun mouseClicked(e: MouseButtonEvent, dbl: Boolean): Boolean {
if (e.button() == 0) {
val mx = e.x().toFloat(); val my = e.y().toFloat()
SuperVisualsClient.widgets.firstOrNull { it.on && mx in it.x..(it.x + it.w) && my in it.y..(it.y + it.h) }?.let {
drag = it; ox = mx - it.tx; oy = my - it.ty; return true
}
val l = width / 2 - 132; val t = height / 2 - 84
for (i in 0..7) {
val bx = l + 12 + (i % 2) * 122; val by = t + 28 + (i / 2) * 24
if (mx.toInt() in bx..(bx + 118) && my.toInt() in by..(by + 20)) when (i) {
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
if (mx.toInt() in (l + 12)..(l + 252) && my.toInt() in (t + 128)..(t + 148)) {
val all = SvTheme.entries; SuperVisualsClient.theme = all[(SuperVisualsClient.theme.ordinal + 1) % all.size]
}
}
return super.mouseClicked(e, dbl)
}
override fun mouseDragged(e: MouseButtonEvent, dx: Double, dy: Double): Boolean {
drag?.let { it.tx = e.x().toFloat() - ox; it.ty = e.y().toFloat() - oy; return true }
return super.mouseDragged(e, dx, dy)
}
override fun mouseReleased(e: MouseButtonEvent): Boolean { drag = null; return super.mouseReleased(e) }
override fun isPauseScreen() = false
}