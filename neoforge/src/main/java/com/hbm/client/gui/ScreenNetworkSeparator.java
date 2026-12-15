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

import com.hbm.blockentity.network.BlockEntityNetworkSeparator;
import com.hbm.inventory.container.ScreenMenu;
import com.hbm.packet.PacketWire;
import com.hbm.packet.layout.NetworkSeparatorSettingsLayout;
import com.hbm.uninos.ConnectionPriority;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class ScreenNetworkSeparator
        extends MenuScreen<ScreenMenu<BlockEntityNetworkSeparator>> {

    private final BlockEntityNetworkSeparator separator;
    private EditBox throughput;
    private int priority;

    public ScreenNetworkSeparator(
            ScreenMenu<BlockEntityNetworkSeparator> menu, Inventory inventory, Component title) {
        super(menu, title);
        this.separator = menu.blockEntity();
        priority = separator.priority.ordinal();
    }

    @Override
    protected void init() {
        int center = width / 2;
        throughput =
                new EditBox(
                        font,
                        center - 150,
                        100,
                        90,
                        20,
                        Component.translatable("gui.diode.throughput"));
        throughput.setMaxLength(11);
        throughput.setValue(Long.toString(separator.configuredLimit));
        addRenderableWidget(throughput);
        addRenderableWidget(
                Button.builder(
                                Component.literal(ConnectionPriority.VALUES[priority].name()),
                                button -> {
                                    priority = (priority + 1) % ConnectionPriority.VALUES.length;
                                    button.setMessage(
                                            Component.literal(
                                                    ConnectionPriority.VALUES[priority].name()));
                                })
                        .bounds(center + 20, 100, 90, 20)
                        .build());
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int center = width / 2;
        graphics.text(
                font,
                Component.translatable("gui.diode.throughput"),
                center - 150,
                80,
                0xFFA0A0A0,
                false);
        graphics.text(
                font,
                Component.translatable("gui.diode.throughputMax"),
                center - 150,
                90,
                0xFFA0A0A0,
                false);
        graphics.text(
                font,
                Component.translatable("gui.diode.priority"),
                center + 20,
                80,
                0xFFA0A0A0,
                false);
    }

    @Override
    public void onClose() {
        boolean valid = false;
        long value = 0;
        try {
            value = Long.parseLong(throughput.getValue());
            valid = true;
        } catch (NumberFormatException ignored) {
        }
        PacketWire.sendToServer(
                NetworkSeparatorSettingsLayout.encode(
                        menu.containerId, valid, value, ConnectionPriority.VALUES[priority]));
        super.onClose();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!event.isEscape() && getFocused() instanceof EditBox box && box.canConsumeInput()) {
            box.keyPressed(event);
            return true;
        }
        if (minecraft.options.keyInventory.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
