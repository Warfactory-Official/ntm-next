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

import com.hbm.blockentity.network.BlockEntityFlowControlPump;
import com.hbm.inventory.container.ScreenMenu;
import com.hbm.packet.PacketWire;
import com.hbm.packet.layout.FlowControlPumpSettingsLayout;
import com.hbm.uninos.ConnectionPriority;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class ScreenFlowControlPump
        extends MenuScreen<ScreenMenu<BlockEntityFlowControlPump>> {

    private final BlockEntityFlowControlPump pump;
    private EditBox throughput;
    private int pressure;
    private int priority;

    public ScreenFlowControlPump(
            ScreenMenu<BlockEntityFlowControlPump> menu, Inventory inventory, Component title) {
        super(menu, title);
        this.pump = menu.blockEntity();
        pressure = pump.tank[0].getPressure();
        priority = pump.priority.ordinal();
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
                        Component.translatable("gui.pump.throughput"));
        throughput.setMaxLength(5);
        throughput.setValue(Integer.toString(pump.bufferSize));
        addRenderableWidget(throughput);
        addRenderableWidget(
                Button.builder(
                                pressureLabel(),
                                button -> {
                                    pressure = (pressure + 1) % 6;
                                    button.setMessage(pressureLabel());
                                })
                        .bounds(center - 50, 100, 90, 20)
                        .build());
        addRenderableWidget(
                Button.builder(
                                Component.literal(ConnectionPriority.VALUES[priority].name()),
                                button -> {
                                    priority = (priority + 1) % ConnectionPriority.VALUES.length;
                                    button.setMessage(
                                            Component.literal(
                                                    ConnectionPriority.VALUES[priority].name()));
                                })
                        .bounds(center + 50, 100, 90, 20)
                        .build());
    }

    private Component pressureLabel() {
        return Component.translatable("unit.pressure", pressure);
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int center = width / 2;
        graphics.text(
                font,
                Component.translatable("gui.pump.throughput"),
                center - 150,
                80,
                0xFFA0A0A0,
                false);
        graphics.text(
                font,
                Component.translatable("gui.pump.throughputMax"),
                center - 150,
                90,
                0xFFA0A0A0,
                false);
        graphics.text(
                font,
                Component.translatable("gui.pump.pressure"),
                center - 50,
                80,
                0xFFA0A0A0,
                false);
        graphics.text(
                font,
                Component.translatable("gui.pump.priority"),
                center + 50,
                80,
                0xFFA0A0A0,
                false);
    }

    @Override
    public void onClose() {
        boolean valid = false;
        int value = 0;
        try {
            value = Integer.parseInt(throughput.getValue());
            valid = true;
        } catch (NumberFormatException ignored) {
        }
        PacketWire.sendToServer(
                FlowControlPumpSettingsLayout.encode(
                        menu.containerId,
                        valid,
                        value,
                        pressure,
                        ConnectionPriority.VALUES[priority]));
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
