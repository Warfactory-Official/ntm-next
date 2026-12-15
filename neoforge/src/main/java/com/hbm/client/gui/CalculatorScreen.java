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

import com.hbm.client.qmaw.QMAWClient;
import com.hbm.client.qmaw.QMAWScreen;
import com.hbm.qmaw.QMAWCatalog;
import com.hbm.util.ArithmeticExpression;
import com.mojang.blaze3d.platform.InputConstants;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

public final class CalculatorScreen extends Screen {
    private static final int WIDTH = 220, HEIGHT = 50, BORDER = 2, MAX_HISTORY = 6;
    private static final List<Result> HISTORY = new ArrayList<>();
    private static final List<Identifier> MANUAL_HISTORY = new ArrayList<>();
    private static boolean manualMode;
    private final List<Identifier> results = new ArrayList<>();
    private EditBox input;
    private int selectedHistory = -1;
    private boolean leftDown, middleDown;
    private String latestResult = "?", query = "", language = "";
    private QMAWCatalog catalog = QMAWCatalog.EMPTY;

    public CalculatorScreen() {
        super(Component.translatable("hbm.key.calculator"));
    }

    private int startX() {
        return (width - WIDTH) / 2;
    }

    private int startY() {
        return (height - (HEIGHT + (font.lineHeight + 4) * MAX_HISTORY)) / 2;
    }

    @Override
    protected void init() {
        input = new EditBox(font, startX() + 5, startY() + 14, 210, 13, Component.empty());
        input.setTextColor(0xFFFFFFFF);
        input.setCanLoseFocus(false);
        input.setMaxLength(1_000);
        input.setResponder(_ -> updateResults());
        addRenderableWidget(input);
        setFocused(input);
        updateResults();
    }

    @Override
    public void tick() {
        if (manualMode
                && (catalog != QMAWClient.catalog()
                        || !language.equals(minecraft.getLanguageManager().getSelected())))
            updateResults();
    }

    private List<Identifier> manualEntries() {
        return input.getValue().isEmpty() ? MANUAL_HISTORY : results;
    }

    private int visibleEntries() {
        return Math.min(MAX_HISTORY, manualMode ? manualEntries().size() : HISTORY.size());
    }

    private void moveSelection(boolean up) {
        int count = visibleEntries();
        selectedHistory =
                up
                        ? selectedHistory < 0 ? count - 1 : selectedHistory - 1
                        : selectedHistory >= count - 1 ? -1 : selectedHistory + 1;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        switch (event.key()) {
            case InputConstants.KEY_TAB -> {
                manualMode = !manualMode;
                selectedHistory = -1;
                updateResults();
                return true;
            }
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
                enter();
                return true;
            }
            case InputConstants.KEY_UP, InputConstants.KEY_DOWN -> {
                moveSelection(event.key() == InputConstants.KEY_UP);
                return true;
            }
            case InputConstants.KEY_DELETE -> {
                if (input.getValue().isEmpty()) {
                    deleteHistory();
                    return true;
                }
            }
        }
        boolean handled = super.keyPressed(event);
        if (handled) selectedHistory = -1;
        return handled;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        boolean handled = super.charTyped(event);
        if (handled) selectedHistory = -1;
        return handled;
    }

    private void deleteHistory() {
        if (selectedHistory < 0 || selectedHistory >= visibleEntries()) return;
        if (manualMode) MANUAL_HISTORY.remove(selectedHistory);
        else HISTORY.remove(selectedHistory);
        selectedHistory = Math.min(selectedHistory, visibleEntries() - 1);
    }

    private void enter() {
        if (manualMode) {
            if (selectedHistory < 0 || selectedHistory >= visibleEntries()) return;
            Identifier id = manualEntries().get(selectedHistory);
            MANUAL_HISTORY.remove(id);
            MANUAL_HISTORY.addFirst(id);
            if (MANUAL_HISTORY.size() > MAX_HISTORY) MANUAL_HISTORY.removeLast();
            input.setValue(title(id));
            selectedHistory = -1;
            minecraft
                    .getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
            minecraft.gui.setScreen(new QMAWScreen(catalog, id));
            return;
        }
        if (selectedHistory >= 0 && selectedHistory < HISTORY.size()) {
            input.setValue(HISTORY.get(selectedHistory).expression());
            selectedHistory = -1;
            return;
        }
        String expression = filteredInput();
        try {
            double value = ArithmeticExpression.evaluate(expression);
            HISTORY.addFirst(new Result(expression, value));
            if (HISTORY.size() > MAX_HISTORY) HISTORY.removeLast();
            String decimal = new BigDecimal(value, MathContext.DECIMAL64).toPlainString();
            minecraft.keyboardHandler.setClipboard(decimal);
            input.setValue(decimal);
            input.moveCursorToEnd(false);
            input.setHighlightPos(0);
        } catch (Exception _) {
        }
    }

    private String filteredInput() {
        return input.getValue().replaceAll("[^\\d+\\-*/%^!.()\\sA-Za-z]+", "");
    }

    private String title(Identifier id) {
        return QMAWScreen.localized(catalog.page(id).title(), language);
    }

    private void updateResults() {
        if (manualMode) {
            QMAWCatalog next = QMAWClient.catalog();
            String locale = minecraft.getLanguageManager().getSelected();
            String search = input.getValue().toLowerCase(Locale.ROOT);
            if (catalog == next && language.equals(locale) && query.equals(search)) return;
            catalog = next;
            language = locale;
            query = search;
            MANUAL_HISTORY.removeIf(id -> catalog.page(id) == null);
            results.clear();
            for (var entry : catalog.pages().entrySet()) {
                if (!entry.getValue().noIndex()
                        && title(entry.getKey()).toLowerCase(Locale.ROOT).contains(query)) {
                    results.add(entry.getKey());
                }
            }
            results.sort(
                    Comparator.<Identifier, Boolean>comparing(
                                    id -> !title(id).toLowerCase(Locale.ROOT).startsWith(query))
                            .thenComparing(this::title)
                            .thenComparing(Identifier::toString));
            selectedHistory = -1;
            return;
        }
        String expression = filteredInput();
        if (expression.isEmpty()) {
            latestResult = "?";
            return;
        }
        try {
            latestResult = Double.toString(ArithmeticExpression.evaluate(expression));
        } catch (Exception e) {
            latestResult = e.toString();
        }
    }

    private int entryY(int index) {
        return startY()
                + (manualMode
                        ? 35 + (font.lineHeight + 7) * index
                        : 50 + (font.lineHeight + 1) * index);
    }

    private int mouseEntry(double x, double y) {
        if (x <= startX() + 4 || x >= startX() + WIDTH - 5) return -1;
        for (int i = 0; i < visibleEntries(); i++) {
            int pad = manualMode ? 3 : 1;
            if (y > entryY(i) - pad && y < entryY(i) + font.lineHeight + pad) return i;
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) leftDown = true;
        if (event.button() == InputConstants.MOUSE_BUTTON_MIDDLE) middleDown = true;
        int selected = mouseEntry(event.x(), event.y());
        if (selected >= 0) {
            selectedHistory = selected;
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) enter();
            else if (event.button() == InputConstants.MOUSE_BUTTON_MIDDLE
                    && (!manualMode || input.getValue().isEmpty())) {
                deleteHistory();
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) leftDown = false;
        if (event.button() == InputConstants.MOUSE_BUTTON_MIDDLE) middleDown = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (leftDown || middleDown || vertical == 0) return false;
        moveSelection(vertical > 0);
        return true;
    }

    @Override
    public void extractBackground(
            GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = startX(), y = startY();
        int historyHeight = (font.lineHeight + 4) * MAX_HISTORY;
        graphics.fill(x, y, x + WIDTH, y + HEIGHT + historyHeight, 0xFF2D2D2D);
        graphics.fill(
                x + BORDER,
                y + BORDER,
                x + WIDTH - BORDER,
                y + HEIGHT - BORDER + historyHeight,
                0xFF3D3D3D);
        if (!manualMode) {
            int historyStart = y + 30 + font.lineHeight + 8;
            graphics.fill(x, historyStart - 5, x + WIDTH, historyStart - 3, 0xFF2D2D2D);
        }
        if (selectedHistory >= 0 && selectedHistory < visibleEntries()) {
            int hy = entryY(selectedHistory), pad = manualMode ? 3 : 1;
            graphics.fill(
                    x + 4,
                    hy - pad,
                    x + WIDTH - 5,
                    hy + font.lineHeight + pad - (manualMode ? 0 : 1),
                    0xFF111111);
        }
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int x = startX(), y = startY();
        graphics.text(
                font,
                Component.translatable(
                        manualMode ? "gui.calc.qmawResult" : "gui.calc.calculatorResult"),
                x + 4,
                y + 4,
                0xFFFFFFFF,
                false);
        if (!manualMode) graphics.text(font, "=" + latestResult, x + 5, y + 32, 0xFFFFFFFF, false);
        int hover = mouseEntry(mouseX, mouseY);
        for (int i = 0; i < visibleEntries(); i++) {
            int hy = entryY(i);
            if (manualMode) {
                Identifier id = manualEntries().get(i);
                graphics.text(
                        font, title(id), x + 25, hy, hover == i ? 0xFFFFFF00 : 0xFFFFFFFF, false);
                catalog.page(id)
                        .icon()
                        .ifPresent(icon -> graphics.item(icon.create(), x + 5, hy - 5));
            } else {
                Result result = HISTORY.get(i);
                graphics.text(
                        font,
                        result.expression() + " = " + result.value(),
                        x + 5,
                        hy,
                        0xFFFFFFFF,
                        false);
            }
        }
    }

    private record Result(String expression, double value) {}
}
