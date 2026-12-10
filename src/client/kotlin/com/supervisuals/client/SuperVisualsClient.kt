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
    PULSE("Pulse Violet", 0xFF9D4EDD.toInt(), 0xFF3A86FF.toInt()),
    SUNSET("Really Orange", 0xFFFF6D00.toInt(), 0xFFFF0055.toInt()),
    CYBER("Cyber Cyan", 0xFF00F5D4.toInt(), 0xFF00BBF9.toInt()),
    EMERALD("Toxic Green", 0xFF00E676.toInt(), 0xFF1DE9B6.toInt()),
    CRIMSON("Blood Red", 0xFFFF1744.toInt(), 0xFFFF9100.toInt())
}

class SuperVisualsClient : ClientModInitializer {
    companion object {
        var theme = SvTheme.PULSE
        var hudOn = true
        var targetHudOn = true
        var nearOn = true
        var keystrokesOn = true
        var armorHudOn = true
        var potionsOn = true
        var crosshairOn = true
        var fpsOn = false

        // Позиции виджетов (перетаскиваются мышкой в меню)
        var hudX = -1; var hudY = 10; var hudW = 190
        var targetX = -1; var targetY = -1
        var nearX = 10; var nearY = 44; var nearH = 40
        var keysX = 10; var keysY = 140
        var potX = 10; var potY = 210; var potH = 30

        var lastTarget: Player? = null
        var targetTimer = 0
        var animHealth = 20f
    }

    override fun onInitializeClient() {
        val key = KeyBindingHelper.registerKeyBinding(
            KeyMapping("key.sv.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, KeyMapping.Category.MISC)
        )

        ClientTickEvents.END_CLIENT_TICK.register(ClientTickEvents.EndTick { mc ->
            while (key.consumeClick()) {
                if (mc.screen == null) mc.setScreen(PulseMenuScreen())
            }
            val p = mc.player
            if (p != null) {
                val hit = mc.crosshairPickEntity
                if (hit is Player && !hit.isSpectator && isRealPlayer(mc, hit)) {
                    lastTarget = hit
                    targetTimer = 80
                } else if (targetTimer > 0) {
                    targetTimer--
                } else {
                    lastTarget = null
                }
            }
        })

        HudRenderCallback.EVENT.register(HudRenderCallback { g: GuiGraphics, _: DeltaTracker ->
            val mc = Minecraft.getInstance()
            val p = mc.player ?: return@HudRenderCallback
            val lvl = mc.level ?: return@HudRenderCallback
            if (mc.options.hideGui) return@HudRenderCallback

            val sw = g.guiWidth()
            val sh = g.guiHeight()
            val t = System.currentTimeMillis()
            val accent = getWaveColor(theme.c1, theme.c2, t, 0)

            // 1. WATERMARK CAPSULE (Стиль Pulse / ReallyVisuals)
            if (hudOn) {
                val ping = mc.connection?.getPlayerInfo(p.uuid)?.latency ?: 0
                val coords = "${p.blockX} ${p.blockY} ${p.blockZ}"
                val info = "${mc.fps} FPS  |  ${ping}ms  |  $coords"
                hudW = 46 + mc.font.width(info) + 12
                if (hudX < 0) hudX = (sw - hudW) / 2

                drawGlow(g, hudX, hudY, hudW, 22, accent)
                roundRect(g, hudX, hudY, hudW, 22, 6, 0xEA0B0B10.toInt())
                roundGradRect(g, hudX + 4, hudY + 4, 34, 14, 4, theme.c1, theme.c2)
                g.drawCenteredString(mc.font, "SV 2.0", hudX + 21, hudY + 7, 0xFFFFFFFF.toInt())
                g.drawString(mc.font, info, hudX + 44, hudY + 7, 0xFFEAEAF2.toInt(), false)
            }

            // 2. TARGET HUD (Появляется при наведении на игрока или в меню)
            if (targetHudOn) {
                val target = lastTarget ?: if (mc.screen is PulseMenuScreen) p else null
                if (target != null) {
                    val tw = 148
                    val th = 42
                    if (targetX < 0) targetX = sw / 2 + 18
                    if (targetY < 0) targetY = sh / 2 + 12

                    val hp = target.health.coerceIn(0f, target.maxHealth)
                    animHealth += (hp - animHealth) * 0.15f
                    val hpPercent = (animHealth / target.maxHealth).coerceIn(0f, 1f)

                    drawGlow(g, targetX, targetY, tw, th, accent)
                    roundRect(g, targetX, targetY, tw, th, 7, 0xEA0B0B10.toInt())

                    // Иконка / аватарка
                    roundGradRect(g, targetX + 6, targetY + 6, 30, 30, 5, theme.c1, theme.c2)
                    val initial = target.name.string.take(1).uppercase()
                    g.drawCenteredString(mc.font, initial, targetX + 21, targetY + 17, 0xFFFFFFFF.toInt())

                    // Ник и дистанция
                    val dist = p.distanceTo(target).roundToInt()
                    g.drawString(mc.font, target.name.string, targetX + 42, targetY + 7, 0xFFFFFFFF.toInt(), false)
                    g.drawString(mc.font, "§7Dist: §f${dist}m  §7HP: §f${String.format("%.1f", hp)}", targetX + 42, targetY + 18, -1, false)

                    // Полоска HP
                    roundRect(g, targetX + 42, targetY + 29, 98, 7, 3, 0xFF1C1C26.toInt())
                    val barW = (98 * hpPercent).toInt().coerceAtLeast(6)
                    roundGradRect(g, targetX + 42, targetY + 29, barW, 7, 3, theme.c1, theme.c2)
                }
            }

            // 3. BETTER NEAR (Игроки рядом без NPC)
            if (nearOn) {
                val near = lvl.players()
                    .filter { it != p && !it.isSpectator && isRealPlayer(mc, it) }
                    .map { it.name.string to p.distanceTo(it).roundToInt() }
                    .sortedBy { it.second }
                    .take(6)

                val list = near.ifEmpty { if (mc.screen is PulseMenuScreen) listOf("ReallyPlayer" to 8, "PulseUser" to 24) else emptyList() }
                if (list.isNotEmpty()) {
                    nearH = 22 + list.size * 12
                    roundRect(g, nearX, nearY, 138, nearH, 6, 0xE20B0B10.toInt())
                    g.fill(nearX + 6, nearY + 17, nearX + 132, nearY + 18, (accent and 0x00FFFFFF) or 0x66000000)
                    g.drawString(mc.font, "Near Players", nearX + 8, nearY + 6, accent, false)
                    val cnt = "${near.size}"
                    g.drawString(mc.font, cnt, nearX + 130 - mc.font.width(cnt), nearY + 6, 0xFF8E8E9E.toInt(), false)

                    var ny = nearY + 21
                    for ((name, d) in list) {
                        val col = when {
                            d <= 12 -> 0xFFFF4D6D.toInt()
                            d <= 25 -> 0xFFFFB703.toInt()
                            else -> 0xFFEAEAF2.toInt()
                        }
                        g.drawString(mc.font, name, nearX + 8, ny, col, false)
                        val ds = "${d}m"
                        g.drawString(mc.font, ds, nearX + 130 - mc.font.width(ds), ny, 0xFF9A9AA8.toInt(), false)
                        ny += 12
                    }
                }
            }

            // 4. KEYSTROKES (WASD + SPACE)
            if (keystrokesOn) {
                val opts = mc.options
                drawKey(g, mc, keysX + 24, keysY, 22, 20, "W", opts.keyUp.isDown, accent)
                drawKey(g, mc, keysX, keysY + 22, 22, 20, "A", opts.keyLeft.isDown, accent)
                drawKey(g, mc, keysX + 24, keysY + 22, 22, 20, "S", opts.keyDown.isDown, accent)
                drawKey(g, mc, keysX + 48, keysY + 22, 22, 20, "D", opts.keyRight.isDown, accent)
                drawKey(g, mc, keysX, keysY + 44, 70, 16, "SPACE", opts.keyJump.isDown, accent)
            }

            // 5. POTIONS HUD (Активные эффекты)
            if (potionsOn) {
                val effects = p.activeEffects.toList()
                if (effects.isNotEmpty() || mc.screen is PulseMenuScreen) {
                    val count = if (effects.isEmpty()) 1 else effects.size
                    potH = 20 + count * 12
                    roundRect(g, potX, potY, 138, potH, 6, 0xE20B0B10.toInt())
                    g.drawString(mc.font, "Potions", potX + 8, potY + 6, accent, false)

                    var py = potY + 20
                    if (effects.isEmpty()) {
                        g.drawString(mc.font, "Strength II", potX + 8, py, 0xFFEAEAF2.toInt(), false)
                        g.drawString(mc.font, "01:45", potX + 102, py, 0xFF9A9AA8.toInt(), false)
                    } else {
                        for (eff in effects) {
                            val name = eff.effect.value().displayName.string
                            val amp = if (eff.amplifier > 0) " ${eff.amplifier + 1}" else ""
                            val secs = eff.duration / 20
                            val timeStr = String.format("%02d:%02d", secs / 60, secs % 60)
                            g.drawString(mc.font, "$name$amp", potX + 8, py, 0xFFEAEAF2.toInt(), false)
                            g.drawString(mc.font, timeStr, potX + 130 - mc.font.width(timeStr), py, accent, false)
                            py += 12
                        }
                    }
                }
            }

            // 6. ARMOR HUD (Броня над хотбаром)
            if (armorHudOn) {
                val slots = listOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)
                var ax = sw / 2 + 12
                val ay = sh - 56
for (slot in slots) {
val stack = p.getItemBySlot(slot)
if (!stack.isEmpty) {
roundRect(g, ax, ay, 18, 18, 4, 0xCC0B0B10.toInt())
g.renderItem(stack, ax + 1, ay + 1)
g.renderItemDecorations(mc.font, stack, ax + 1, ay + 1)
ax += 20
}
}
}
// 7. PULSE CROSSHAIR (Кастомный прицел)
if (crosshairOn) {
val cx = sw / 2
val cy = sh / 2
g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFFFFF.toInt())
g.fill(cx - 6, cy, cx - 3, cy + 1, accent)
g.fill(cx + 4, cy, cx + 7, cy + 1, accent)
g.fill(cx, cy - 6, cx + 1, cy - 3, accent)
g.fill(cx, cy + 4, cx + 1, cy + 7, accent)
}
})
}
}
private fun isRealPlayer(mc: Minecraft, player: Player): Boolean {
val name = player.name.string
return player.uuid.version() == 4 &&
name.isNotBlank() &&
!name.startsWith("CIT-") &&
mc.connection?.getPlayerInfo(player.uuid) != null
}
private fun drawKey(g: GuiGraphics, mc: Minecraft, x: Int, y: Int, w: Int, h: Int, label: String, pressed: Boolean, accent: Int) {
val bg = if (pressed) accent else 0xDC0B0B10.toInt()
val txtCol = if (pressed) 0xFF09090D.toInt() else 0xFFEAEAF2.toInt()
roundRect(g, x, y, w, h, 4, bg)
g.drawCenteredString(mc.font, label, x + w / 2, y + (h - 8) / 2, txtCol)
}
fun roundRect(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, r: Int, col: Int) {
val rad = r.coerceAtMost(min(w, h) / 2)
for (dy in 0 until h) {
val cy = when {
dy < rad -> rad - dy - 0.5
dy >= h - rad -> dy - (h - rad) + 0.5
else -> 0.0
}
val inset = if (cy > 0) (rad - sqrt((rad * rad - cy * cy).coerceAtLeast(0.0))).roundToInt() else 0
g.fill(x + inset, y + dy, x + w - inset, y + dy + 1, col)
}
}
fun roundGradRect(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, r: Int, c1: Int, c2: Int) {
val rad = r.coerceAtMost(min(w, h) / 2)
for (dy in 0 until h) {
val cy = when {
dy < rad -> rad - dy - 0.5
dy >= h - rad -> dy - (h - rad) + 0.5
else -> 0.0
}
val inset = if (cy > 0) (rad - sqrt((rad * rad - cy * cy).coerceAtLeast(0.0))).roundToInt() else 0
for (dx in inset until (w - inset)) {
val ratio = dx.toFloat() / w.coerceAtLeast(1)
g.fill(x + dx, y + dy, x + dx + 1, y + dy + 1, lerpColor(c1, c2, ratio))
}
}
}
fun drawGlow(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, col: Int) {
val glowCol = (col and 0x00FFFFFF) or 0x26000000
roundRect(g, x - 2, y - 2, w + 4, h + 4, 8, glowCol)
}
fun lerpColor(c1: Int, c2: Int, t: Float): Int {
val f = t.coerceIn(0f, 1f)
val a = (((c1 ushr 24) and 0xFF) + (((c2 ushr 24) and 0xFF) - ((c1 ushr 24) and 0xFF)) * f).toInt()
val r = (((c1 ushr 16) and 0xFF) + (((c2 ushr 16) and 0xFF) - ((c1 ushr 16) and 0xFF)) * f).toInt()
val g = (((c1 ushr 8) and 0xFF) + (((c2 ushr 8) and 0xFF) - ((c1 ushr 8) and 0xFF)) * f).toInt()
val b = ((c1 and 0xFF) + ((c2 and 0xFF) - (c1 and 0xFF)) * f).toInt()
return (a shl 24) or (r shl 16) or (g shl 8) or b
}
fun getWaveColor(c1: Int, c2: Int, time: Long, offset: Int): Int {
val wave = (sin((time + offset) / 600.0) + 1.0) / 2.0
return lerpColor(c1, c2, wave.toFloat())
}
// СТИЛЬНОЕ CLICKGUI МЕНЮ (RIGHT SHIFT)
class PulseMenuScreen : Screen(Component.literal("SuperVisuals")) {
private val w = 310
private val h = 210
private var drag = 0
private var offX = 0
private var offY = 0
override fun render(g: GuiGraphics, mx: Int, my: Int, pt: Float) {
val l = width / 2 - w / 2
val t = height / 2 - h / 2
val th = SuperVisualsClient.theme
drawGlow(g, l, t, w, h, th.c1)
roundRect(g, l, t, w, h, 10, 0xF20B0B10.toInt())
roundGradRect(g, l, t, w, 3, 2, th.c1, th.c2)
g.drawString(font, "SUPERVISUALS", l + 14, t + 12, th.c1, false)
g.drawString(font, "§71.21.11", l + 94, t + 12, -1, false)
// Левая колонка модулей
val col1 = l + 12
val cw = 138
drawToggle(g, col1, t + 32, cw, "Watermark HUD", SuperVisualsClient.hudOn, th.c1)
drawToggle(g, col1, t + 60, cw, "Target HUD", SuperVisualsClient.targetHudOn, th.c1)
drawToggle(g, col1, t + 88, cw, "Better Near", SuperVisualsClient.nearOn, th.c1)
drawToggle(g, col1, t + 116, cw, "Keystrokes", SuperVisualsClient.keystrokesOn, th.c1)
// Правая колонка модулей
val col2 = l + 160
drawToggle(g, col2, t + 32, cw, "Potions HUD", SuperVisualsClient.potionsOn, th.c1)
drawToggle(g, col2, t + 60, cw, "Armor HUD", SuperVisualsClient.armorHudOn, th.c1)
drawToggle(g, col2, t + 88, cw, "Pulse Crosshair", SuperVisualsClient.crosshairOn, th.c1)
drawToggle(g, col2, t + 116, cw, "FPS Boost", SuperVisualsClient.fpsOn, th.c1)
// Переключатель тем
roundRect(g, l + 12, t + 148, w - 24, 26, 6, 0xFF14141D.toInt())
roundGradRect(g, l + 18, t + 154, 24, 14, 4, th.c1, th.c2)
g.drawString(font, "Тема оформления: §f${th.title}", l + 50, t + 157, 0xFFB0B0C0.toInt(), false)
g.drawCenteredString(font, "§8Перетаскивай любой элемент HUD прямо мышкой", width / 2, t + h - 15, -1)
super.render(g, mx, my, pt)
}
private fun drawToggle(g: GuiGraphics, x: Int, y: Int, cw: Int, name: String, on: Boolean, accent: Int) {
roundRect(g, x, y, cw, 22, 5, 0xFF14141D.toInt())
g.drawString(font, name, x + 8, y + 7, if (on) -1 else 0xFF8E8E9E.toInt(), false)
val sx = x + cw - 26
val sy = y + 6
roundRect(g, sx, sy, 20, 10, 5, if (on) accent else 0xFF282834.toInt())
roundRect(g, if (on) sx + 11 else sx + 2, sy + 2, 7, 6, 3, -1)
}
override fun mouseClicked(e: MouseButtonEvent, isDoubleClick: Boolean): Boolean {
if (e.button() == 0) {
val mx = e.x().toInt()
val my = e.y().toInt()
// Перетаскивание виджетов HUD
if (SuperVisualsClient.hudOn && inBox(mx, my, SuperVisualsClient.hudX, SuperVisualsClient.hudY, SuperVisualsClient.hudW, 22)) {
drag = 1; offX = mx - SuperVisualsClient.hudX; offY = my - SuperVisualsClient.hudY; return true
}
if (SuperVisualsClient.targetHudOn && inBox(mx, my, SuperVisualsClient.targetX, SuperVisualsClient.targetY, 148, 42)) {
drag = 2; offX = mx - SuperVisualsClient.targetX; offY = my - SuperVisualsClient.targetY; return true
}
if (SuperVisualsClient.nearOn && inBox(mx, my, SuperVisualsClient.nearX, SuperVisualsClient.nearY, 138, SuperVisualsClient.nearH)) {
drag = 3; offX = mx - SuperVisualsClient.nearX; offY = my - SuperVisualsClient.nearY; return true
}
if (SuperVisualsClient.keystrokesOn && inBox(mx, my, SuperVisualsClient.keysX, SuperVisualsClient.keysY, 70, 60)) {
drag = 4; offX = mx - SuperVisualsClient.keysX; offY = my - SuperVisualsClient.keysY; return true
}
if (SuperVisualsClient.potionsOn && inBox(mx, my, SuperVisualsClient.potX, SuperVisualsClient.potY, 138, SuperVisualsClient.potH)) {
drag = 5; offX = mx - SuperVisualsClient.potX; offY = my - SuperVisualsClient.potY; return true
}
// Клики по кнопкам в меню
val l = width / 2 - w / 2
val t = height / 2 - h / 2
val col1 = l + 12
val col2 = l + 160
val cw = 138
if (inBox(mx, my, col1, t + 32, cw, 22)) SuperVisualsClient.hudOn = !SuperVisualsClient.hudOn
if (inBox(mx, my, col1, t + 60, cw, 22)) SuperVisualsClient.targetHudOn = !SuperVisualsClient.targetHudOn
if (inBox(mx, my, col1, t + 88, cw, 22)) SuperVisualsClient.nearOn = !SuperVisualsClient.nearOn
if (inBox(mx, my, col1, t + 116, cw, 22)) SuperVisualsClient.keystrokesOn = !SuperVisualsClient.keystrokesOn
if (inBox(mx, my, col2, t + 32, cw, 22)) SuperVisualsClient.potionsOn = !SuperVisualsClient.potionsOn
if (inBox(mx, my, col2, t + 60, cw, 22)) SuperVisualsClient.armorHudOn = !SuperVisualsClient.armorHudOn
if (inBox(mx, my, col2, t + 88, cw, 22)) SuperVisualsClient.crosshairOn = !SuperVisualsClient.crosshairOn
if (inBox(mx, my, col2, t + 116, cw, 22)) {
SuperVisualsClient.fpsOn = !SuperVisualsClient.fpsOn
val o = Minecraft.getInstance().options
o.cloudStatus().set(if (SuperVisualsClient.fpsOn) CloudStatus.OFF else CloudStatus.FANCY)
o.entityShadows().set(!SuperVisualsClient.fpsOn)
o.biomeBlendRadius().set(if (SuperVisualsClient.fpsOn) 0 else 2)
o.save()
}
if (inBox(mx, my, l + 12, t + 148, w - 24, 26)) {
val all = SvTheme.entries
SuperVisualsClient.theme = all[(SuperVisualsClient.theme.ordinal + 1) % all.size]
}
}
return super.mouseClicked(e, isDoubleClick)
}
override fun mouseDragged(e: MouseButtonEvent, dx: Double, dy: Double): Boolean {
val mx = e.x().toInt()
val my = e.y().toInt()
when (drag) {
1 -> { SuperVisualsClient.hudX = mx - offX; SuperVisualsClient.hudY = my - offY; return true }
2 -> { SuperVisualsClient.targetX = mx - offX; SuperVisualsClient.targetY = my - offY; return true }
3 -> { SuperVisualsClient.nearX = mx - offX; SuperVisualsClient.nearY = my - offY; return true }
4 -> { SuperVisualsClient.keysX = mx - offX; SuperVisualsClient.keysY = my - offY; return true }
5 -> { SuperVisualsClient.potX = mx - offX; SuperVisualsClient.potY = my - offY; return true }
}
return super.mouseDragged(e, dx, dy)
}
override fun mouseReleased(e: MouseButtonEvent): Boolean {
drag = 0
return super.mouseReleased(e)
}
private fun inBox(mx: Int, my: Int, x: Int, y: Int, w: Int, h: Int) = mx in x..(x + w) && my in y..(y + h)
override fun isPauseScreen() = false
}
