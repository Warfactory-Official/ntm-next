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
