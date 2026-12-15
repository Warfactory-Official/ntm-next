/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-License-Identifier: Apache-2.0
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * You may not use this file under the Apache License except in
 * compliance with that License. You may obtain a copy at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Apache License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Apache License for the specific language governing permissions
 * and limitations under the License.
 */

package com.hbm.client.gui;

import com.hbm.blockentity.GhostFilters;
import com.hbm.blockentity.UpgradeInfoProvider;
import com.hbm.inventory.container.BlockEntityMenu;
import com.hbm.inventory.fluid.NTMFluidProperties;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.inventory.fluid.trait.FluidTraitTooltip;
import com.hbm.items.machine.RTGPelletItem;
import com.hbm.items.machine.upgrade.UpgradeLimits;
import com.hbm.items.machine.upgrade.UpgradeType;
import com.hbm.module.ModulePatternMatcher;
import com.hbm.modules.machine.ModuleMachineBase;
import com.hbm.packet.PacketWire;
import com.hbm.packet.layout.GhostFilterStackLayout;
import com.hbm.uninos.ConnectionPriority;
import com.hbm.util.Blink;
import com.hbm.util.NumberFormatter;
import com.hbm.util.RegistryUtil;
import com.hbm.util.TooltipStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public abstract class InfoContainerScreen<T extends AbstractContainerMenu>
        extends AbstractContainerScreen<T> {

    private static final Identifier GUI_UTILITY = RegistryUtil.id("textures/gui/gui_utility.png");
    private static final Identifier GAUGE_ROUND_SMALL =
            RegistryUtil.id("textures/gui/gauges/small_round.png");
    private static final int GAUGE_ROUND_SMALL_FRAMES = 13;
    private static final int GAUGE_ROUND_SMALL_SIZE = 18;
    private static final int SLOT_TOOLTIP_LIFT = 30;

    public InfoContainerScreen(T menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    public InfoContainerScreen(
            T menu, Inventory inventory, Component title, int imageWidth, int imageHeight) {
        super(menu, inventory, title, imageWidth, imageHeight);
    }

    protected static List<Component> resolveLines(String... keys) {
        List<Component> lines = new ArrayList<>(keys.length);
        for (String key : keys) lines.add(Component.translatable(key));
        return lines;
    }

    protected static List<Component> lineArray(String key) {
        return TooltipStyle.lines(Component.translatable(key));
    }

    protected static List<Component> pelletLines(String key, int perHeat) {
        List<RTGPelletItem> pellets = RTGPelletItem.pelletList;
        List<Component> lines = new ArrayList<>(pellets.size() + 1);
        lines.add(Component.translatable("desc.gui.rtg.pellets"));
        for (RTGPelletItem pellet : pellets) {
            lines.add(
                    Component.translatable(
                            key,
                            Component.translatable(pellet.getDescriptionId()),
                            pellet.getHeat() * perHeat));
        }
        return lines;
    }

    protected static void playClick() {
        Minecraft.getInstance()
                .getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    public List<Slot> ghostFilterSlots() {
        if (!(menu instanceof BlockEntityMenu<?> owner)
                || !(owner.blockEntity() instanceof GhostFilters filters)) {
            return List.of();
        }
        List<Slot> slots = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (slot.container == filters
                    && filters.filterWindow().contains(slot.getContainerSlot())) slots.add(slot);
        }
        return slots;
    }

    public Rect2i slotArea(Slot slot) {
        return new Rect2i(leftPos + slot.x, topPos + slot.y, 16, 16);
    }

    public void sendGhostFilter(Slot slot, ItemStack stack) {
        PacketWire.sendToServer(
                GhostFilterStackLayout.encode(menu.containerId, slot.getContainerSlot(), stack));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        EditBox box = typingField();
        if (box == null || event.isEscape()) return super.keyPressed(event);
        if (box.keyPressed(event)) fieldKeyTaken(box);
        return true;
    }

    protected @Nullable EditBox typingField() {
        return getFocused() instanceof EditBox box && box.canConsumeInput() ? box : null;
    }

    protected void fieldKeyTaken(EditBox box) {}

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (drawTitle()) {
            int tx = titleCenterX() - font.width(title) / 2;
            graphics.text(font, title, tx, titleLabelY, titleColor(), false);
        }
        graphics.text(
                font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, -12566464, false);
    }

    protected void drawConstrainedLabel(
            GuiGraphicsExtractor graphics, Component label, int centerX, int centerY, int color) {
        int width = font.width(label);
        float scale = Math.min(1F, 22F / width);
        graphics.pose().pushMatrix();
        graphics.pose().scale(scale, scale);
        graphics.text(
                font,
                label,
                (int) (centerX / scale - width / 2F),
                (int) (centerY / scale - font.lineHeight / 2F),
                color,
                false);
        graphics.pose().popMatrix();
    }

    protected int titleCenterX() {
        return imageWidth / 2;
    }

    protected int titleColor() {
        return -12566464;
    }

    protected boolean drawTitle() {
        return true;
    }

    protected void submitEntity(
            GuiGraphicsExtractor graphics,
            EntityRenderState state,
            float scale,
            Vector3fc translation,
            Quaternionfc rotation,
            int left,
            int top,
            int sizeX,
            int sizeY) {
        graphics.entity(
                state,
                scale,
                translation,
                rotation,
                null,
                leftPos + left,
                topPos + top,
                leftPos + left + sizeX,
                topPos + top + sizeY);
    }

    protected boolean checkClick(int x, int y, int left, int top, int sizeX, int sizeY) {
        return leftPos + left <= x
                && leftPos + left + sizeX > x
                && topPos + top < y
                && topPos + top + sizeY >= y;
    }

    protected void drawCustomInfoStat(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            int x,
            int y,
            int width,
            int height,
            List<Component> lines) {
        drawCustomInfoStat(
                graphics,
                mouseX,
                mouseY,
                x,
                y,
                width,
                height,
                mouseX - leftPos,
                mouseY - topPos,
                lines);
    }

    protected void drawCustomInfoStat(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            int x,
            int y,
            int width,
            int height,
            int tPosX,
            int tPosY,
            List<Component> lines) {
        if (checkClick(mouseX, mouseY, x, y, width, height)) {
            graphics.setComponentTooltipForNextFrame(font, lines, leftPos + tPosX, topPos + tPosY);
        }
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
        if (hoveredSlot == null || !menu.getCarried().isEmpty()) return;
        List<Component> lines = slotTooltip(hoveredSlot);
        if (lines.isEmpty()) return;
        List<ClientTooltipComponent> components =
                lines.stream()
                        .map(line -> ClientTooltipComponent.create(line.getVisualOrderText()))
                        .toList();
        GUIElements.defer(
                graphics,
                deferred ->
                        deferred.tooltip(
                                font,
                                components,
                                mouseX,
                                mouseY - SLOT_TOOLTIP_LIFT,
                                DefaultTooltipPositioner.INSTANCE,
                                null));
    }

    protected List<Component> slotTooltip(Slot slot) {
        return List.of();
    }

    protected static List<Component> lateInputCue(
            Slot slot, Container machine, ModuleMachineBase module, boolean processing) {
        if (processing
                || slot.container != machine
                || !module.awaitsLateInput(slot.getContainerSlot())) {
            return List.of();
        }
        return List.of(
                Component.translatable("gui.recipe.late_input_waiting")
                        .withStyle(ChatFormatting.YELLOW));
    }

    protected static List<Component> patternModeLines(@Nullable String mode) {
        if (mode == null) return List.of();
        return List.of(
                Component.translatable("desc.shared.rightClickToChange")
                        .withStyle(ChatFormatting.RED),
                ModulePatternMatcher.getLabel(mode));
    }

    protected List<Component> upgradeInfo(UpgradeInfoProvider provider, UpgradeType... shown) {
        int selected = 0;
        for (UpgradeType kind : shown) selected |= 1 << kind.ordinal();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("upgrade.gui.title"));
        UpgradeLimits caps = provider.upgradeCaps();
        for (int i = 0; i < UpgradeType.COUNT; i++) {
            UpgradeType kind = UpgradeType.byOrdinal(i);
            if (kind.panelKey == null || (selected & 1 << i) == 0) continue;
            int level = caps.max(kind);
            if (level > 0) lines.add(Component.translatable(kind.panelKey, level));
        }
        return lines;
    }

    protected static List<Component> priorityInfo(int ordinal) {
        String lang =
                switch (ConnectionPriority.VALUES[ordinal]) {
                    case LOW -> "low";
                    case HIGH -> "high";
                    default -> "normal";
                };
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("battery.priority." + lang));
        lines.add(Component.translatable("battery.priority.recommended"));
        lines.addAll(lineArray("battery.priority." + lang + ".desc"));
        return lines;
    }

    protected void drawInfoPanel(
            GuiGraphicsExtractor graphics, int x, int y, int w, int h, int index) {
        int u, v;
        switch (index) {
            case 0 -> {
                u = 0;
                v = 0;
            }
            case 1 -> {
                u = 0;
                v = 8;
            }
            case 2 -> {
                u = 8;
                v = 0;
            }
            case 3 -> {
                u = 24;
                v = 0;
            }
            case 4 -> {
                u = 0;
                v = 16;
            }
            case 5 -> {
                u = 0;
                v = 24;
            }
            case 6 -> {
                u = 8;
                v = 16;
            }
            case 7 -> {
                u = 24;
                v = 16;
            }
            case 8 -> {
                u = 0;
                v = 32;
            }
            case 9 -> {
                u = 0;
                v = 40;
            }
            case 10 -> {
                u = 8;
                v = 32;
            }
            case 11 -> {
                u = 24;
                v = 32;
            }
            default -> {
                return;
            }
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, GUI_UTILITY, x, y, u, v, w, h, 256, 256);
    }

    protected void drawFluidInfo(
            GuiGraphicsExtractor graphics, int mouseX, int mouseY, String... text) {
        Component[] lines = new Component[text.length];
        for (int i = 0; i < text.length; i++) lines[i] = Component.literal(text[i]);
        graphics.setComponentTooltipForNextFrame(font, List.of(lines), mouseX, mouseY);
    }

    protected void drawElectricityInfo(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            int x,
            int y,
            int width,
            int height,
            long power,
            long maxPower) {
        if (checkClick(mouseX, mouseY, x, y, width, height)) {
            graphics.setComponentTooltipForNextFrame(
                    font,
                    List.of(
                            Component.translatable(
                                    "unit.energy",
                                    NumberFormatter.formatCompact(power)
                                            + "/"
                                            + NumberFormatter.formatCompact(maxPower))),
                    mouseX,
                    mouseY);
        }
    }

    protected void drawFluidBar(
            GuiGraphicsExtractor graphics, int x, int y, int width, int height, FluidTankNTM tank) {
        Fluid type = tank.getFluid();
        int max = tank.getMaxFill();
        if (type == null || max <= 0 || tank.getFill() <= 0) return;
        int filled = (int) Math.min(height, (long) tank.getFill() * height / max);
        if (filled <= 0) return;
        FluidGauge.vertical(graphics, x, y + height - filled, width, filled, type);
    }

    protected void drawFluidBarH(
            GuiGraphicsExtractor graphics, int x, int y, int width, int height, FluidTankNTM tank) {
        Fluid type = tank.getFluid();
        int max = tank.getMaxFill();
        if (type == null || max <= 0 || tank.getFill() <= 0) return;
        int filled = (int) Math.min(width, (long) tank.getFill() * width / max);
        if (filled <= 0) return;
        FluidGauge.horizontal(graphics, x, y, filled, height, type);
    }

    protected void drawRoundGauge(GuiGraphicsExtractor graphics, int x, int y, float progress) {
        int frame = Math.round((GAUGE_ROUND_SMALL_FRAMES - 1) * Mth.clamp(progress, 0F, 1F));
        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                GAUGE_ROUND_SMALL,
                x,
                y,
                0,
                frame * GAUGE_ROUND_SMALL_SIZE,
                GAUGE_ROUND_SMALL_SIZE,
                GAUGE_ROUND_SMALL_SIZE,
                GAUGE_ROUND_SMALL_SIZE,
                GAUGE_ROUND_SMALL_FRAMES * GAUGE_ROUND_SMALL_SIZE);
    }

    protected void drawFluidGaugeInfo(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            int x,
            int y,
            int width,
            int height,
            FluidTankNTM tank) {
        if (!checkClick(mouseX, mouseY, x, y, width, height)) return;
        Fluid type = tank.getTankType();
        List<Component> lines = new ArrayList<>();
        lines.add(NTMFluidProperties.getDisplayName(tank.getFluid()));
        lines.add(
                Component.translatable(
                        "unit.millibuckets", tank.getFill() + "/" + tank.getMaxFill()));
        if (tank.getPressure() != 0) {
            lines.add(
                    Component.translatable("desc.gui.infoContainer.pressure", tank.getPressure())
                            .withStyle(ChatFormatting.RED));
            lines.add(
                    Component.translatable("desc.shared.pressurizedUseCompressor")
                            .withStyle(Blink.lit() ? ChatFormatting.RED : ChatFormatting.DARK_RED));
        }
        FluidTraitTooltip.describe(type, lines::add);
        graphics.setTooltipForNextFrame(
                font,
                lines.stream().map(Component::getVisualOrderText).toList(),
                Optional.of(FluidTooltipFrame.of(type)),
                DefaultTooltipPositioner.INSTANCE,
                mouseX,
                mouseY,
                false,
                null);
    }
}
