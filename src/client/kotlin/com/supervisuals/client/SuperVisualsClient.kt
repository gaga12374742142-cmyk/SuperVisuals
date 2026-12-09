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
import net.minecraft.client.ParticleStatus
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import kotlin.math.roundToInt

class SuperVisualsClient : ClientModInitializer {

    companion object {
        var watermarkEnabled = true
        var crosshairEnabled = true
        var fpsBoostEnabled = false
        var betterNearEnabled = true
    }

    private lateinit var openMenuKey: KeyMapping

    override fun onInitializeClient() {
        // Регистрация кнопки открытия меню (Right Shift)
        openMenuKey = KeyBindingHelper.registerKeyBinding(
            KeyMapping(
                "key.supervisuals.menu",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                "SuperVisuals"
            )
        )

        // Проверка нажатия Right Shift в каждом тике
        ClientTickEvents.END_CLIENT_TICK.register(ClientTickEvents.EndTick { client ->
            while (openMenuKey.consumeClick()) {
                client.setScreen(SuperVisualsScreen())
            }
        })

        // Отрисовка всех визуалов на экране
        HudRenderCallback.EVENT.register(HudRenderCallback { guiGraphics: GuiGraphics, _: DeltaTracker ->
            val mc = Minecraft.getInstance()
            val player = mc.player ?: return@HudRenderCallback
            val level = mc.level ?: return@HudRenderCallback
            if (mc.options.hideGui) return@HudRenderCallback

            // 1. Ватермарка SuperVisuals + FPS
            if (watermarkEnabled) {
                val fps = mc.fps
                val text = "SuperVisuals | $fps FPS"
                val width = mc.font.width(text) + 12

                guiGraphics.fill(8, 8, 8 + width, 24, 0x95101018.toInt())
                guiGraphics.fill(8, 8, 8 + width, 10, 0xFF8A2BE2.toInt())
                guiGraphics.drawString(mc.font, text, 14, 13, 0xFFFFFFFF.toInt(), true)
            }

            // 2. Кастомный прицел
            if (crosshairEnabled) {
                val centerX = guiGraphics.guiWidth() / 2
                val centerY = guiGraphics.guiHeight() / 2
                guiGraphics.fill(centerX - 1, centerY - 1, centerX + 2, centerY + 2, 0xFF00FFFF.toInt())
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

                    guiGraphics.fill(8, startY, 8 + boxWidth, startY + boxHeight, 0x95101018.toInt())
                    guiGraphics.fill(8, startY, 8 + boxWidth, startY + 2, 0xFF00FFFF.toInt())
                    guiGraphics.drawString(mc.font, "Near Players (${nearbyPlayers.size})", 13, startY + 5, 0xFF00FFFF.toInt(), true)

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

// Графическое меню настроек (ClickGUI)
class SuperVisualsScreen : Screen(Component.literal("SuperVisuals Menu")) {

    override fun init() {
        val centerX = this.width / 2
        var startY = this.height / 2 - 55
        val btnWidth = 180
        val btnHeight = 20

        // Кнопка 1: Watermark
        this.addRenderableWidget(
            Button.builder(Component.literal("Watermark: ${status(SuperVisualsClient.watermarkEnabled)}")) { btn ->
                SuperVisualsClient.watermarkEnabled = !SuperVisualsClient.watermarkEnabled
                btn.message = Component.literal("Watermark: ${status(SuperVisualsClient.watermarkEnabled)}")
            }.bounds(centerX - btnWidth / 2, startY, btnWidth, btnHeight).build()
        )
        startY += 25

        // Кнопка 2: Custom Crosshair
        this.addRenderableWidget(
            Button.builder(Component.literal("Crosshair: ${status(SuperVisualsClient.crosshairEnabled)}")) { btn ->
                SuperVisualsClient.crosshairEnabled = !SuperVisualsClient.crosshairEnabled
                btn.message = Component.literal("Crosshair: ${status(SuperVisualsClient.crosshairEnabled)}")
            }.bounds(centerX - btnWidth / 2, startY, btnWidth, btnHeight).build()
        )
        startY += 25

        // Кнопка 3: Better Near
        this.addRenderableWidget(
            Button.builder(Component.literal("Better Near: ${status(SuperVisualsClient.betterNearEnabled)}")) { btn ->
                SuperVisualsClient.betterNearEnabled = !SuperVisualsClient.betterNearEnabled
                btn.message = Component.literal("Better Near: ${status(SuperVisualsClient.betterNearEnabled)}")
            }.bounds(centerX - btnWidth / 2, startY, btnWidth, btnHeight).build()
        )
        startY += 25

        // Кнопка 4: FPS Boost
        this.addRenderableWidget(
            Button.builder(Component.literal("FPS Boost: ${status(SuperVisualsClient.fpsBoostEnabled)}")) { btn ->
                SuperVisualsClient.fpsBoostEnabled = !SuperVisualsClient.fpsBoostEnabled
                applyFpsBoost(SuperVisualsClient.fpsBoostEnabled)
                btn.message = Component.literal("FPS Boost: ${status(SuperVisualsClient.fpsBoostEnabled)}")
            }.bounds(centerX - btnWidth / 2, startY, btnWidth, btnHeight).build()
        )
    }

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick)
        val centerX = this.width / 2
        val topY = this.height / 2 - 80

        // Окно меню
        guiGraphics.fill(centerX - 105, topY, centerX + 105, topY + 135, 0xCC12121A.toInt())
        guiGraphics.fill(centerX - 105, topY, centerX + 105, topY + 2, 0xFF8A2BE2.toInt())
        guiGraphics.drawCenteredString(this.font, "SuperVisuals 1.21.11", centerX, topY + 8, 0xFFFFFFFF.toInt())

        super.render(guiGraphics, mouseX, mouseY, partialTick)
    }

    private fun status(state: Boolean): String = if (state) "§aON" else "§cOFF"

    private fun applyFpsBoost(enable: Boolean) {
        val options = Minecraft.getInstance().options
        if (enable) {
            options.cloudStatus().set(CloudStatus.OFF)
            options.entityShadows().set(false)
            options.particles().set(ParticleStatus.MINIMAL)
        } else {
            options.cloudStatus().set(CloudStatus.FANCY)
            options.entityShadows().set(true)
            options.particles().set(ParticleStatus.ALL)
        }
        options.save()
    }

    override fun isPauseScreen(): Boolean = false
}

