/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-FileCopyrightText: Contributors to Hbm's Nuclear Tech Mod
 * SPDX-License-Identifier: LGPL-3.0-only
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 * Copyright (C) Contributors to Hbm's Nuclear Tech Mod. All rights reserved.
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

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

public record StackTooltip(List<List<Cell>> rows) implements TooltipComponent {

    public sealed interface Cell permits Text, Stack {}

    public record Text(Component text) implements Cell {}

    public record Stack(ItemStack stack, boolean highlight) implements Cell {}

    private static boolean holdsStack(List<Cell> row) {
        for (Cell cell : row) if (cell instanceof Stack) return true;
        return false;
    }

    public static final class Renderer implements ClientTooltipComponent {
        private final List<List<Cell>> rows;

        public Renderer(StackTooltip tooltip) {
            rows = tooltip.rows;
        }

        @Override
        public int getHeight(Font font) {
            int height = 2;
            for (List<Cell> row : rows) height += holdsStack(row) ? 18 : 10;
            return height;
        }

        @Override
        public int getWidth(Font font) {
            int longest = 0;
            for (List<Cell> row : rows) {
                int width = 0;
                for (Cell cell : row)
                    width += cell instanceof Text(Component text) ? font.width(text) : 18;
                longest = Math.max(longest, width);
            }
            return longest;
        }

        @Override
        public void extractImage(
                Font font, int x, int y, int w, int h, GuiGraphicsExtractor graphics) {
            for (int i = 0; i < rows.size(); i++) {
                List<Cell> row = rows.get(i);
                boolean stacks = holdsStack(row);
                int indent = x;
                for (Cell cell : row) {
                    switch (cell) {
                        case Text(Component text) -> {
                            graphics.text(font, text, indent, stacks ? y + 4 : y, -1, true);
                            indent += font.width(text) + 2;
                        }
                        case Stack(ItemStack stack, boolean highlight) -> {
                            if (highlight) {
                                graphics.fill(indent - 1, y - 1, indent + 17, y + 17, 0xFFFF0000);
                                graphics.fill(indent, y, indent + 16, y + 16, 0xFFB0B0B0);
                            }
                            graphics.item(stack, indent, y);
                            graphics.itemDecorations(font, stack, indent, y);
                            indent += 18;
                        }
                    }
                }
                y += (stacks ? 18 : 10) + (i == 0 ? 2 : 0);
            }
        }
    }
}
