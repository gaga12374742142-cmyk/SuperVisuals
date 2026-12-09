package com.supervisuals.client

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback
import net.minecraft.client.CloudStatus
import net.minecraft.client.DeltaTracker
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import kotlin.math.roundToInt

enum class ClientTheme(val title: String, val hexColor: Int, val fogTint: Int) {
    PURPLE("Фиолетовый", 0xFF8A2BE2.toInt(), 0x228A2BE2),
    ORANGE("Оранжевый", 0xFFFF8C00.toInt(), 0x22FF8C00),
    BLUE("Синий", 0xFF00BFFF.toInt(), 0x2200BFFF),
    GREEN("Зелёный", 0xFF00E676.toInt(), 0x2200E676)
}

class SuperVisualsClient : ClientModInitializer {

    companion object {
        var watermarkEnabled = true
        var crosshairEnabled = true
        var fpsBoostEnabled = false
        var betterNearEnabled = true
        var customFogEnabled = false
        var currentTheme = ClientTheme.PURPLE
    }

    private lateinit var openMenuKey: KeyMapping

    override fun onInitializeClient() {
        openMenuKey = KeyBindingHelper.registerKeyBinding(
            KeyMapping(
                "key.supervisuals.menu",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyMapping.Category.MISC
            )
        )

        ClientTickEvents.END_CLIENT_TICK.register(ClientTickEvents.EndTick { client ->
            while (openMenuKey.consumeClick()) {
                if (client.screen == null) {
                    client.setScreen(SuperVisualsScreen())
                }
            }
        })

        HudRenderCallback.EVENT.register(HudRenderCallback { guiGraphics: GuiGraphics, _: DeltaTracker ->
            val mc = Minecraft.getInstance()
            val player = mc.player ?: return@HudRenderCallback
            val level = mc.level ?: return@HudRenderCallback
            if (mc.options.hideGui) return@HudRenderCallback

            val themeColor = currentTheme.hexColor

            // Атмосферный цветной туман (дымка в цвет клиента)
            if (customFogEnabled) {
                guiGraphics.fill(0, 0, guiGraphics.guiWidth(), guiGraphics.guiHeight(), currentTheme.fogTint)
            }

            // 1. Ватермарка SuperVisuals + FPS
            if (watermarkEnabled) {
                val fps = mc.fps
                val text = "SuperVisuals | $fps FPS"
                val width = mc.font.width(text) + 12

                guiGraphics.fill(8, 8, 8 + width, 24, 0xA0101018.toInt())
                guiGraphics.fill(8, 8, 8 + width, 10, themeColor)
                guiGraphics.drawString(mc.font, text, 14, 13, 0xFFFFFFFF.toInt(), true)
            }

            // 2. Кастомный прицел в цвет темы
            if (crosshairEnabled) {
                val centerX = guiGraphics.guiWidth() / 2
                val centerY = guiGraphics.guiHeight() / 2
                guiGraphics.fill(centerX - 1, centerY - 1, centerX + 2, centerY + 2, themeColor)
            }

            // 3. Better Near (Игроки рядом)
            if (betterNearEnabled) {
                val nearbyPlayers = level.players()
                    .filter { it != player && !it.isSpectator }
                    .map { Pair(it.name.string, player.distanceTo(it).roundToInt()) }
                    .sortedBy { it.second }
                    .take(8)

                if (nearbyPlayers.isNotEmpty()) {
                    var startY = 34
                    val boxWidth = 135
                    val boxHeight = 16 + nearbyPlayers.size * 11

                    guiGraphics.fill(8, startY, 8 + boxWidth, startY + boxHeight, 0xA0101018.toInt())
                    guiGraphics.fill(8, startY, 8 + boxWidth, startY + 2, themeColor)
                    guiGraphics.drawString(mc.font, "Near Players (${nearbyPlayers.size})", 13, startY + 5, themeColor, true)

                    startY += 16
                    for ((name, dist) in nearbyPlayers) {
                        val color = if (dist <= 15) 0xFFFF5555.toInt() else 0xFFFFFFFF.toInt()
                        guiGraphics.drawString(mc.font, "$name - ${dist}m", 13, startY, color, true)
                        startY += 11
                    }
                }
            }
        })
    }
}

// Квадратное графическое меню (ClickGUI) без краша размытия
class SuperVisualsScreen : Screen(Component.literal("SuperVisuals")) {

    private val boxSize = 185

    override fun init() {
        val centerX = this.width / 2
        val centerY = this.height / 2
        var startY = centerY - 62
        val btnWidth = 155
        val btnHeight = 20

        // 1. Watermark
        this.addRenderableWidget(
            Button.builder(Component.literal("Watermark: ${status(SuperVisualsClient.watermarkEnabled)}")) { btn ->
                SuperVisualsClient.watermarkEnabled = !SuperVisualsClient.watermarkEnabled
                btn.message = Component.literal("Watermark: ${status(SuperVisualsClient.watermarkEnabled)}")
            }.bounds(centerX - btnWidth / 2, startY, btnWidth, btnHeight).build()
        )
        startY += 23

        // 2. Better Near
        this.addRenderableWidget(
            Button.builder(Component.literal("Better Near: ${status(SuperVisualsClient.betterNearEnabled)}")) { btn ->
                SuperVisualsClient.betterNearEnabled = !SuperVisualsClient.betterNearEnabled
                btn.message = Component.literal("Better Near: ${status(SuperVisualsClient.betterNearEnabled)}")
            }.bounds(centerX - btnWidth / 2, startY, btnWidth, btnHeight).build()
        )
        startY += 23

        // 3. FPS Boost
        this.addRenderableWidget(
            Button.builder(Component.literal("FPS Boost: ${status(SuperVisualsClient.fpsBoostEnabled)}")) { btn ->
                SuperVisualsClient.fpsBoostEnabled = !SuperVisualsClient.fpsBoostEnabled
                applyFpsBoost(SuperVisualsClient.fpsBoostEnabled)
                btn.message = Component.literal("FPS Boost: ${status(SuperVisualsClient.fpsBoostEnabled)}")
            }.bounds(centerX - btnWidth / 2, startY, btnWidth, btnHeight).build()
        )
        startY += 23

        // 4. Цветной туман
        this.addRenderableWidget(
            Button.builder(Component.literal("Туман: ${status(SuperVisualsClient.customFogEnabled)}")) { btn ->
                SuperVisualsClient.customFogEnabled = !SuperVisualsClient.customFogEnabled
                btn.message = Component.literal("Туман: ${status(SuperVisualsClient.customFogEnabled)}")
            }.bounds(centerX - btnWidth / 2, startY, btnWidth, btnHeight).build()
        )
        startY += 23

        // 5. Выбор цвета клиента
        this.addRenderableWidget(
            Button.builder(Component.literal("Цвет: ${SuperVisualsClient.currentTheme.title}")) { btn ->
                val themes = ClientTheme.entries
                val nextIndex = (SuperVisualsClient.currentTheme.ordinal + 1) % themes.size
                SuperVisualsClient.currentTheme = themes[nextIndex]
                btn.message = Component.literal("Цвет: ${SuperVisualsClient.currentTheme.title}")
            }.bounds(centerX - btnWidth / 2, startY, btnWidth, btnHeight).build()
        )
    }

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        val centerX = this.width / 2
        val centerY = this.height / 2
        val half = boxSize / 2
        val themeColor = SuperVisualsClient.currentTheme.hexColor

        // Квадратное окно 185x185
        guiGraphics.fill(centerX - half, centerY - half, centerX + half, centerY + half, 0xD812121A.toInt())

        // Неоновая рамка по периметру квадрата в цвет темы
        guiGraphics.fill(centerX - half, centerY - half, centerX + half, centerY - half + 2, themeColor)
        guiGraphics.fill(centerX - half, centerY + half - 2, centerX + half, centerY + half, themeColor)
        guiGraphics.fill(centerX - half, centerY - half, centerX - half + 2, centerY + half, themeColor)
        guiGraphics.fill(centerX + half - 2, centerY - half, centerX + half, centerY + half, themeColor)

        // Заголовок
        guiGraphics.drawCenteredString(this.font, "SuperVisuals", centerX, centerY - half + 10, themeColor)

        super.render(guiGraphics, mouseX, mouseY, partialTick)
    }

    private fun status(state: Boolean): String = if (state) "§aON" else "§cOFF"

    private fun applyFpsBoost(enable: Boolean) {
        val options = Minecraft.getInstance().options
        if (enable) {
            options.cloudStatus().set(CloudStatus.OFF)
            options.entityShadows().set(false)
            options.biomeBlendRadius().set(0)
            options.entityDistanceScaling().set(0.5)
        } else {
            options.cloudStatus().set(CloudStatus.FANCY)
            options.entityShadows().set(true)
            options.biomeBlendRadius().set(2)
            options.entityDistanceScaling().set(1.0)
        }
        options.save()
    }

    override fun isPauseScreen(): Boolean = false
}
