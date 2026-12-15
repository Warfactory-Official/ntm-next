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

import com.hbm.inventory.container.HeldItemMenu;
import com.hbm.inventory.fluid.NTMFluidProperties;
import com.hbm.inventory.fluid.NTMFluidProperty;
import com.hbm.inventory.fluid.NTMFluids;
import com.hbm.inventory.fluid.trait.FluidTraitSimple.FT_NoID;
import com.hbm.inventory.fluid.trait.FluidTraitTooltip;
import com.hbm.items.ModDataComponents;
import com.hbm.items.machine.FluidIdentifierData;
import com.hbm.items.machine.FluidIdentifierItem;
import com.hbm.packet.PacketWire;
import com.hbm.packet.layout.FluidIdentifierBookmarksLayout;
import com.hbm.packet.layout.FluidIdentifierLayout;
import com.hbm.util.RegistryUtil;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.CommonColors;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

public class FluidIdentifierScreen extends MenuScreen<HeldItemMenu> {

    private static final Identifier TEXTURE = RegistryUtil.id("textures/gui/machine/gui_fluid.png");
    private static final int COLUMNS = 9;

    private final int xSize = 176;
    private final int ySize = 72;
    private final Player player;
    private final Fluid[] searchArray = new Fluid[FluidIdentifierData.MAX_BOOKMARKS];
    private final LinkedHashSet<Fluid> bookmarks = new LinkedHashSet<>();
    private int guiLeft;
    private int guiTop;
    private EditBox search;
    private Fluid primary = Fluids.EMPTY;
    private Fluid secondary = Fluids.EMPTY;

    public FluidIdentifierScreen(HeldItemMenu menu, Inventory inventory, Component title) {
        super(menu, title);
        this.player = inventory.player;

        ItemStack held = heldIdentifier(player);
        if (!held.isEmpty()) {
            FluidIdentifierData data =
                    held.getOrDefault(
                            ModDataComponents.FLUID_IDENTIFIER.get(), FluidIdentifierData.EMPTY);
            primary = data.primary();
            secondary = data.secondary();
            bookmarks.addAll(data.bookmarks());
        }
    }

    private static ItemStack heldIdentifier(Player player) {
        if (player.getMainHandItem().getItem() instanceof FluidIdentifierItem)
            return player.getMainHandItem();
        return ItemStack.EMPTY;
    }

    private static void playClick() {
        Minecraft.getInstance()
                .getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    protected void init() {
        guiLeft = (width - xSize) / 2;
        guiTop = (height - ySize) / 2;

        search = new EditBox(font, guiLeft + 46, guiTop + 11, 86, 12, Component.empty());
        search.setTextColor(CommonColors.WHITE);
        search.setBordered(false);
        search.setMaxLength(32);
        search.setResponder(term -> updateSearch());
        addRenderableWidget(search);
        updateSearch();
    }

    @Override
    protected void setInitialFocus() {
        setInitialFocus(search);
    }

    private void showBookmarks() {
        Arrays.fill(searchArray, null);
        int next = 0;
        for (Fluid fluid : bookmarks) searchArray[next++] = fluid;
    }

    private void updateSearch() {
        Arrays.fill(searchArray, null);
        String value = search.getValue();
        if (!bookmarks.isEmpty() && value.trim().isEmpty()) {
            showBookmarks();
            return;
        }

        int next = 0;
        String subs = value.toLowerCase(Locale.ROOT);

        for (Fluid fluid : NTMFluids.displayOrder()) {
            if (NTMFluidProperties.hasTrait(fluid, FT_NoID.class)) continue;
            if (matches(fluid, subs)) {
                searchArray[next++] = fluid;
                if (next >= searchArray.length) return;
            }
        }
        for (Fluid fluid : BuiltInRegistries.FLUID) {
            if (NTMFluids.legacyName(fluid) != null
                    || !fluid.isSource(fluid.defaultFluidState())
                    || "hbm".equals(BuiltInRegistries.FLUID.getKey(fluid).getNamespace())) continue;
            if (matches(fluid, subs)) {
                searchArray[next++] = fluid;
                if (next >= searchArray.length) return;
            }
        }
    }

    private static boolean matches(Fluid fluid, String subs) {
        return NTMFluidProperties.clientName(fluid).toLowerCase(Locale.ROOT).contains(subs);
    }

    private int swatchX(int index) {
        return guiLeft + 7 + index % COLUMNS * 18;
    }

    private int swatchY(int index) {
        return guiTop + 29 + index / COLUMNS * 18;
    }

    @Override
    public void extractBackground(
            GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                guiLeft,
                guiTop,
                0.0F,
                0.0F,
                xSize,
                ySize,
                256,
                256);
        if (search.isFocused()) {
            graphics.blit(
                    RenderPipelines.GUI_TEXTURED,
                    TEXTURE,
                    guiLeft + 43,
                    guiTop + 7,
                    166.0F,
                    72.0F,
                    90,
                    18,
                    256,
                    256);
        }

        for (int k = 0; k < searchArray.length; k++) {
            Fluid type = searchArray[k];
            if (type == null) return;
            int x = swatchX(k), y = swatchY(k);
            NTMFluidProperty prop = NTMFluidProperties.get(type);
            int color = prop != null ? prop.colorARGB() : CommonColors.WHITE;
            graphics.blit(
                    RenderPipelines.GUI_TEXTURED,
                    TEXTURE,
                    x + 5,
                    y + 2,
                    (float) (12 + k % COLUMNS * 18),
                    74.0F,
                    8,
                    14,
                    256,
                    256,
                    color);
            if (type == primary && type == secondary) {
                graphics.blit(
                        RenderPipelines.GUI_TEXTURED,
                        TEXTURE,
                        x,
                        y,
                        176.0F,
                        36.0F,
                        18,
                        18,
                        256,
                        256);
            } else if (type == primary) {
                graphics.blit(
                        RenderPipelines.GUI_TEXTURED,
                        TEXTURE,
                        x,
                        y,
                        176.0F,
                        0.0F,
                        18,
                        18,
                        256,
                        256);
            } else if (type == secondary) {
                graphics.blit(
                        RenderPipelines.GUI_TEXTURED,
                        TEXTURE,
                        x,
                        y,
                        176.0F,
                        18.0F,
                        18,
                        18,
                        256,
                        256);
            }
        }
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        for (int k = 0; k < searchArray.length; k++) {
            Fluid type = searchArray[k];
            if (type == null) return;
            if (isOverSwatch(mouseX, mouseY, k)) {
                List<Component> tooltip = new ArrayList<>();
                tooltip.add(NTMFluidProperties.getDisplayName(type));
                FluidTraitTooltip.describe(type, tooltip::add);
                graphics.setComponentTooltipForNextFrame(font, tooltip, mouseX, mouseY);
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        int x = (int) event.x(), y = (int) event.y();
        for (int k = 0; k < searchArray.length; k++) {
            Fluid type = searchArray[k];
            if (type == null) return false;

            if (isOverSwatch(x, y, k)) {
                if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                    playClick();
                    this.primary = type;
                    PacketWire.sendToServer(
                            FluidIdentifierLayout.encode(
                                    menu.containerId, true, BuiltInRegistries.FLUID.getKey(type)));
                    return true;
                } else if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
                    playClick();
                    this.secondary = type;
                    PacketWire.sendToServer(
                            FluidIdentifierLayout.encode(
                                    menu.containerId, false, BuiltInRegistries.FLUID.getKey(type)));
                    return true;
                } else if (event.button() == InputConstants.MOUSE_BUTTON_MIDDLE) {
                    playClick();
                    if (!bookmarks.remove(type)) {
                        bookmarks.add(type);
                        if (bookmarks.size() > FluidIdentifierData.MAX_BOOKMARKS)
                            bookmarks.removeFirst();
                    }
                    if (search.getValue().trim().isEmpty()) showBookmarks();
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void onClose() {
        PacketWire.sendToServer(FluidIdentifierBookmarksLayout.encode(menu.containerId, bookmarks));
        super.onClose();
    }

    @Override
    public void tick() {
        if (heldIdentifier(player).isEmpty()) onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private boolean isOverSwatch(int mouseX, int mouseY, int index) {
        int x = swatchX(index), y = swatchY(index);
        return mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18;
    }
}
