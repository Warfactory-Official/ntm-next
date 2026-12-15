/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-FileCopyrightText: HbmMods (The Bobcat)
 * SPDX-License-Identifier: LGPL-3.0-only
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 * Copyright (C) HbmMods (The Bobcat). All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License version 3 only,
 * as published by the Free Software Foundation.
 * This code is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public
 * License for more details.
 * 
 * You should have received a copy of the GNU Lesser General Public License
 * along with this code. If not, see <https://www.gnu.org/licenses/>.
 *
 * Under GPLv3 §7(c) and §7(e), these additional terms apply to LGPL-covered
 * material authored by movblock:
 *
 * - the license grants no rights to the name "NTM NEXT";
 * - a modified version must not be named NTM NEXT or presented as the
 *   official release, and must be marked as different from it.
 *
 * Accurately identifying a work as derived from NTM NEXT does not violate
 * these additional terms, provided it is clearly distinguished from the
 * official release and does not imply endorsement. Ports are encouraged to
 * acknowledge NTM NEXT as their upstream project and provide a link to it.
 */

package com.hbm.client.gui;

import com.hbm.blockentity.machine.TrackingRadarBlockEntity;
import com.hbm.inventory.container.TrackingRadarMenu;
import com.hbm.packet.PacketWire;
import com.hbm.packet.layout.TrackingRadarModeLayout;
import com.hbm.util.RegistryUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.CommonColors;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

public class TrackingRadarScreen extends InfoContainerScreen<TrackingRadarMenu> {

    private static final Identifier TEXTURE =
            RegistryUtil.id("textures/gui/machine/gui_tracking_radar.png");
    private static final int GREEN = 0xFF00FF00;
    private static final int YELLOW = 0xFFFFFF00;
    private static final int LINES = 7;
    private static final int KNOB_TRAVEL = 88 - 15;
    private static final int DRAG_TRAVEL = 74;
    private static final Component NO_MODE =
            Component.translatable("desc.gui.machineTrackingRadar.noModeSelected");
    private static final Component NO_SATELLITES =
            Component.translatable("desc.gui.machineTrackingRadar.noKnownSatellites");
    private static final Component SECONDARY =
            Component.translatable("desc.gui.machineTrackingRadar.secondaryTrackingRadar");
    private static final Component TERTIARY =
            Component.translatable("desc.gui.machineTrackingRadar.tertiaryTrackingRadar");

    private int scrollIndex;
    private int scrollBounds;
    private boolean draggingScroll;

    public TrackingRadarScreen(TrackingRadarMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 256, 240);
        inventoryLabelX = 48;
        inventoryLabelY = imageHeight - 96 + 2;
    }

    @Override
    protected int titleCenterX() {
        return 110;
    }

    @Override
    protected int titleColor() {
        return CommonColors.WHITE;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        TrackingRadarBlockEntity radar = menu.blockEntity();
        var contacts = radar.contacts();
        scrollBounds = Math.max(contacts.size() - LINES, 0);
        setScroll(scrollIndex);

        blit(graphics, 0, 0, 0, 0, imageWidth, 132);
        blit(graphics, 40, 140, 40, 140, 176, 100);

        switch (radar.mode()) {
            case TrackingRadarBlockEntity.MODE_PRIMARY -> {
                blit(graphics, 7, 17, 232, 155, 18, 9);
                blit(graphics, 19, 56, 9, 140, 9, 24);
                if (radar.progress() > 0) {
                    blit(graphics, 44, 117, 0, 240, (int) Math.ceil(radar.progress() * 168), 9);
                }
                if (radar.secondaryTicks() > 0) {
                    graphics.blit(
                            RenderPipelines.GUI_TEXTURED,
                            TEXTURE,
                            10,
                            81,
                            0,
                            165,
                            14,
                            35,
                            256,
                            256,
                            YELLOW);
                }
                if (radar.tertiaryTicks() > 0) {
                    graphics.blit(
                            RenderPipelines.GUI_TEXTURED,
                            TEXTURE,
                            26,
                            81,
                            16,
                            165,
                            11,
                            35,
                            256,
                            256,
                            YELLOW);
                }
            }
            case TrackingRadarBlockEntity.MODE_SECONDARY -> {
                blit(graphics, 7, 26, 232, 164, 18, 9);
                blit(graphics, 10, 81, 0, 165, 14, 35);
            }
            case TrackingRadarBlockEntity.MODE_TERTIARY -> {
                blit(graphics, 7, 35, 232, 173, 18, 9);
                blit(graphics, 26, 81, 16, 165, 11, 35);
            }
            default -> {}
        }

        blit(
                graphics,
                200,
                18 + (int) ((double) scrollIndex / Math.max(scrollBounds, 1) * KNOB_TRAVEL),
                draggingScroll ? 244 : 232,
                140,
                12,
                15);
        int bar = (int) (radar.getPower() * 88 / radar.getMaxPower());
        blit(graphics, 232, 106 - bar, 216, 228 - bar, 16, bar);

        switch (radar.mode()) {
            case TrackingRadarBlockEntity.MODE_NONE ->
                    graphics.text(font, NO_MODE, 48, 22, GREEN, false);
            case TrackingRadarBlockEntity.MODE_PRIMARY -> {
                if (contacts.isEmpty()) graphics.text(font, NO_SATELLITES, 48, 22, GREEN, false);
                for (int k = 0; k < LINES && k + scrollIndex < contacts.size(); k++) {
                    var contact = contacts.get(k + scrollIndex);
                    int y = 22 + k * 12;
                    graphics.text(
                            font,
                            contact.x() + "-" + contact.y() + "-" + contact.z(),
                            58,
                            y,
                            GREEN,
                            false);
                    graphics.pose().pushMatrix();
                    graphics.pose().scale(0.5F, 0.5F);
                    graphics.item(contact.kind().item().getDefaultInstance(), 48 * 2, y * 2);
                    graphics.pose().popMatrix();
                }
            }
            case TrackingRadarBlockEntity.MODE_SECONDARY ->
                    graphics.text(font, SECONDARY, 48, 22, GREEN, false);
            case TrackingRadarBlockEntity.MODE_TERTIARY ->
                    graphics.text(font, TERTIARY, 48, 22, GREEN, false);
            default -> {}
        }

        drawElectricityInfo(
                graphics, mouseX, mouseY, 232, 18, 16, 88, radar.getPower(), radar.getMaxPower());
        super.extractLabels(graphics, mouseX, mouseY);
    }

    private static void blit(
            GuiGraphicsExtractor graphics, int x, int y, int u, int v, int width, int height) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, u, v, width, height, 256, 256);
    }

    private void setScroll(int scroll) {
        scrollIndex = Mth.clamp(scroll, 0, scrollBounds);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int x = (int) event.x(), y = (int) event.y();
        if (checkClick(x, y, 200, 18, 48, 88)) {
            draggingScroll = true;
            dragScroll(y);
        }
        for (int mode = 0; mode < 3; mode++) {
            if (checkClick(x, y, 7, 17 + 9 * mode, 18, 9)) {
                playClick();
                PacketWire.sendToServer(TrackingRadarModeLayout.encode(menu.containerId, mode));
                break;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingScroll) {
            dragScroll((int) event.y());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    private void dragScroll(int mouseY) {
        int travel = Mth.clamp(mouseY - topPos - 24, 0, DRAG_TRAVEL);
        setScroll((int) Math.round(scrollBounds * ((double) travel / DRAG_TRAVEL)));
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingScroll = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && checkClick((int) mouseX, (int) mouseY, 0, 0, imageWidth, imageHeight)) {
            setScroll(scrollIndex - (int) Math.signum(scrollY));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
