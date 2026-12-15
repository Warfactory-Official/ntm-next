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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

public final class GUIElements {

    private GUIElements() {}

    public static void defer(GuiGraphicsExtractor graphics, Consumer<GuiGraphicsExtractor> draw) {
        Matrix3x2f pose = new Matrix3x2f(graphics.pose());
        ((com.hbm.client.gui.DeferredGuiDraws) (graphics))
                .hbm$defer(
                        deferred -> {
                            deferred.pose().pushMatrix();
                            deferred.pose().set(pose);
                            draw.accept(deferred);
                            deferred.pose().popMatrix();
                        });
    }

    public static void headedTooltip(
            GuiGraphicsExtractor graphics, Font font, List<Component> lines, int x, int y) {
        graphics.setTooltipForNextFrame(font, lines, Optional.empty(), x, y, null, true);
    }

    public static void stackTooltip(
            GuiGraphicsExtractor graphics,
            Font font,
            List<List<StackTooltip.Cell>> rows,
            int x,
            int y) {
        graphics.setTooltipForNextFrame(font, List.of(), Optional.of(new StackTooltip(rows)), x, y);
    }

    public static void cyclingStackTooltip(
            GuiGraphicsExtractor graphics,
            Font font,
            @Nullable Component header,
            List<ItemStack> stacks,
            int x,
            int y) {
        if (stacks.isEmpty()) return;
        int count = stacks.size();
        int highlight =
                count > 1
                        ? (int) (Minecraft.getInstance().gui.hud.getGuiTicks() / 20L % count)
                        : -1;
        int rows = count < 10 ? 1 : count < 24 ? 2 : 3;

        List<List<StackTooltip.Cell>> lines = new ArrayList<>(rows + 2);
        if (header != null) lines.add(List.of(new StackTooltip.Text(header)));
        for (int row = 0; row < rows; row++) {
            int start = rowStart(row, rows, count), end = rowStart(row + 1, rows, count);
            List<StackTooltip.Cell> cells = new ArrayList<>(end - start);
            for (int i = start; i < end; i++)
                cells.add(new StackTooltip.Stack(stacks.get(i), i == highlight));
            lines.add(cells);
        }
        lines.add(
                List.of(new StackTooltip.Text(stacks.get(Math.max(highlight, 0)).getHoverName())));
        stackTooltip(graphics, font, lines, x, y);
    }

    private static int rowStart(int row, int rows, int count) {
        return rows == 3 ? (row * count + 2) / 3 : row * count / rows;
    }
}
