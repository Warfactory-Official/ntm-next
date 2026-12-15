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

import com.hbm.blockentity.machine.BlockEntityLaunchpadLambda;
import com.hbm.blockentity.machine.LaunchpadSoyuzBlockEntity;
import com.hbm.inventory.container.MenuLaunchpadLambda;
import com.hbm.packet.PacketWire;
import com.hbm.packet.layout.LambdaPadAutoLayout;
import com.hbm.packet.layout.LambdaPadLaunchLayout;
import com.hbm.util.RegistryUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

public final class ScreenLaunchpadLambda extends InfoContainerScreen<MenuLaunchpadLambda> {

    private static final Identifier TEXTURE =
            RegistryUtil.id("textures/gui/machine/gui_launchpad_lambda.png");

    public ScreenLaunchpadLambda(MenuLaunchpadLambda menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 226);
        inventoryLabelY = imageHeight - 96 + 2;
    }

    @Override
    protected boolean drawTitle() {
        return false;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        BlockEntityLaunchpadLambda pad = menu.blockEntity();
        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                0,
                0,
                0,
                0,
                imageWidth,
                imageHeight,
                256,
                256);
        int power = (int) (pad.power * 52 / BlockEntityLaunchpadLambda.MAX_POWER);
        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                89,
                78 - power,
                194,
                52 - power,
                16,
                power,
                256,
                256);
        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                pad.autolaunch ? 52 : 34,
                43,
                pad.autolaunch ? 228 : 210,
                26,
                18,
                18,
                256,
                256);
        pip(graphics, 112, 13, pad.hasJetFuel());
        pip(graphics, 130, 13, pad.hasOxidizer());
        pip(graphics, 94, 13, pad.power >= BlockEntityLaunchpadLambda.CONSUMPTION);
        if (pad.countdown > 0) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, 43, 70, 210, 44, 18, 18, 256, 256);
        }
        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                34,
                16,
                pad.hasRocketLoaded() ? 228 : 210,
                8,
                18,
                18,
                256,
                256);
        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                52,
                16,
                !pad.getItem(1).isEmpty() && !LaunchpadSoyuzBlockEntity.needsOrbiter(pad.getItem(1))
                        ? 228
                        : 210,
                8,
                18,
                18,
                256,
                256);
        drawCustomInfoStat(
                graphics, mouseX, mouseY, 34, 43, 18, 18, lineArray("desc.gui.lambda.manual"));
        drawCustomInfoStat(
                graphics, mouseX, mouseY, 52, 43, 18, 18, lineArray("desc.gui.lambda.auto"));
        drawFluidBar(graphics, 107, 26, 16, 52, pad.fuelTank);
        drawFluidBar(graphics, 125, 26, 16, 52, pad.oxidizerTank);
        drawFluidGaugeInfo(graphics, mouseX, mouseY, 107, 26, 16, 52, pad.fuelTank);
        drawFluidGaugeInfo(graphics, mouseX, mouseY, 125, 26, 16, 52, pad.oxidizerTank);
        drawElectricityInfo(
                graphics,
                mouseX,
                mouseY,
                89,
                26,
                16,
                52,
                pad.power,
                BlockEntityLaunchpadLambda.MAX_POWER);
        super.extractLabels(graphics, mouseX, mouseY);
        if (pad.erected && pad.countdown > 0) {
            String seconds = Integer.toString(pad.countdown / 20);
            String centiseconds = Integer.toString(pad.countdown % 20 * 5);
            if (seconds.length() == 1) seconds = "0" + seconds;
            if (centiseconds.length() == 1) centiseconds += "0";
            graphics.text(
                    font,
                    Component.literal(seconds + ":" + centiseconds),
                    40,
                    103,
                    0xFFFF0000,
                    false);
        } else {
            String key =
                    !pad.hasRocketLoaded()
                            ? "desc.gui.soyuz.idle"
                            : !pad.erected ? "desc.gui.soyuz.loading" : "desc.gui.soyuz.ready";
            int color =
                    !pad.hasRocketLoaded() ? 0xFFFF0000 : !pad.erected ? 0xFFFF8000 : 0xFF00FF00;
            drawConstrainedLabel(graphics, Component.translatable(key), 53, 107, color);
        }
    }

    private static void pip(GuiGraphicsExtractor graphics, int x, int y, boolean ready) {
        graphics.blit(
                RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, ready ? 210 : 216, 0, 6, 8, 256, 256);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        boolean handled = super.mouseClicked(event, doubleClick);
        if (click(event, 34, 43, "auto", false) || click(event, 52, 43, "auto", true)) return true;
        if (menu.blockEntity().erected && click(event, 43, 70, "launch", true)) return true;
        return handled;
    }

    private boolean click(MouseButtonEvent event, int x, int y, String key, boolean value) {
        if (!checkClick((int) event.x(), (int) event.y(), x, y, 18, 18)) return false;
        playClick();
        PacketWire.sendToServer(
                key.equals("auto")
                        ? LambdaPadAutoLayout.encode(menu.containerId, value)
                        : LambdaPadLaunchLayout.encode(menu.containerId));
        return true;
    }
}
