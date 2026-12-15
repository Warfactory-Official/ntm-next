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

package com.hbm.blockentity.network;

import com.hbm.blocks.ModBlockEntities;
import com.hbm.handler.radio.RadioChannel;
import com.hbm.handler.radio.RadioSystem;
import com.hbm.util.ArithmeticExpression;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class RadioTorchRelayBlockEntity extends RadioTorchBlockEntity {

    private static final int CONCAT_UNIT = 4;
    private static final int EXPRESSION_UNIT = 5;
    private static final int RESULT_UNIT = 6;
    private static final int RESULT_CHARS = 32767;
    private static final int SAVED_BYTES = 65535;
    private static final String[] NONE = new String[0];

    public boolean concat;
    public String expression;

    {
        hbm$syncSet$RadioTorchRelayBlockEntity$expression("");
    }

    public String result;

    {
        hbm$syncSet$RadioTorchRelayBlockEntity$result("");
    }

    private String[] variables = NONE;
    private String[] values = NONE;
    private boolean forceUpdate;

    public RadioTorchRelayBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RTTY_RELAY.get(), pos, state);
    }

    @Override
    public void tickServer() {
        if (!expression.isEmpty() && !channel.isEmpty()) {
            boolean update = false;
            long gameTime = level.getGameTime();
            for (int i = 0; i < variables.length; i++) {
                RadioChannel frame = RadioSystem.read(level, variables[i]);
                if (frame == null) continue;
                var snapshot = frame.snapshot();
                String text = saved(snapshot.text());
                if (polling || forceUpdate || !text.equals(values[i])) {
                    if (polling && snapshot.stamp() < gameTime - 1) text = "0";
                    if (!text.equals(values[i])) {
                        values[i] = text;
                        setChanged();
                    }
                    update = true;
                }
            }

            if (update) {
                String next = concat ? saved(substituted(RESULT_CHARS)) : calculated();
                if (!next.equals(result)) {
                    hbm$syncSet$RadioTorchRelayBlockEntity$result(next);
                    setChanged();
                }
                RadioSystem.send(level, channel, next);
                forceUpdate = false;
            }
        }
        networkPackNT(15);
    }

    private String calculated() {
        String text = substituted(RESULT_CHARS + 1);
        if (text.length() > RESULT_CHARS) return "0";
        try {
            return Double.toString(ArithmeticExpression.evaluate(text));
        } catch (RuntimeException _) {
            return "0";
        }
    }

    private String substituted(int limit) {
        int open = expression.indexOf('$');
        if (open < 0) return expression;
        var joined = new StringBuilder(expression.length());
        int from = 0;
        while (open >= 0 && joined.length() < limit) {
            append(joined, expression, from, open, limit);
            int close = expression.indexOf('$', open + 1);
            if (close < 0) return joined.toString();
            String value = values[variable(open + 1, close)];
            String text = value.isEmpty() ? "0" : value;
            append(joined, text, 0, text.length(), limit);
            from = close + 1;
            open = expression.indexOf('$', from);
        }
        append(joined, expression, from, expression.length(), limit);
        return joined.toString();
    }

    private static String saved(String text) {
        if (text.length() <= SAVED_BYTES / 3) return text;
        int bytes = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            bytes += c != 0 && c < 0x80 ? 1 : c < 0x800 ? 2 : 3;
            if (bytes > SAVED_BYTES) return text.substring(0, i);
        }
        return text;
    }

    private static void append(StringBuilder joined, String text, int start, int end, int limit) {
        joined.append(text, start, Math.min(end, start + limit - joined.length()));
    }

    private int variable(int start, int end) {
        int length = end - start;
        for (int i = 0; ; i++) {
            if (variables[i].length() == length && expression.startsWith(variables[i], start))
                return i;
        }
    }

    private static String[] variableNames(String expression) {
        var names = new ArrayList<String>();
        int open = expression.indexOf('$');
        while (open >= 0) {
            int close = expression.indexOf('$', open + 1);
            if (close < 0) break;
            String name = expression.substring(open + 1, close);
            if (!names.contains(name)) names.add(name);
            open = expression.indexOf('$', close + 1);
        }
        return names.toArray(NONE);
    }

    public void configure(String channel, String expression) {
        if (!this.expression.equals(expression)) {
            this.hbm$syncSet$RadioTorchRelayBlockEntity$expression(expression);
            variables = variableNames(expression);
            values = new String[variables.length];
            Arrays.fill(values, "");
            forceUpdate = true;
            setChanged();
        }
        if (!this.channel.equals(channel)) {
            this.hbm$syncSet$RadioTorchBlockEntity$channel(channel);
            forceUpdate = true;
            setChanged();
        }
    }

    public void setConcat(boolean concat) {
        if (this.concat == concat) return;
        this.hbm$syncSet$RadioTorchRelayBlockEntity$concat(concat);
        forceUpdate = true;
        setChanged();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.rttyRelay");
    }

    @Override
    protected void loadRadio(ValueInput input) {
        hbm$syncSet$RadioTorchBlockEntity$polling(input.getBooleanOr("p", false));
        hbm$syncSet$RadioTorchRelayBlockEntity$concat(input.getBooleanOr("m", false));
        hbm$syncSet$RadioTorchBlockEntity$channel(input.getStringOr("c", ""));
        hbm$syncSet$RadioTorchRelayBlockEntity$expression(input.getStringOr("e", ""));
        hbm$syncSet$RadioTorchRelayBlockEntity$result(input.getStringOr("l", ""));
        variables = variableNames(expression);
        values = new String[variables.length];
        var received = input.childOrEmpty("v");
        for (int i = 0; i < variables.length; i++)
            values[i] = received.getStringOr(variables[i], "");
    }

    @Override
    protected void saveRadio(ValueOutput output) {
        output.putBoolean("p", polling);
        output.putBoolean("m", concat);
        output.putString("c", channel);
        output.putString("e", expression);
        output.putString("l", result);
        var received = output.child("v");
        for (int i = 0; i < variables.length; i++) received.putString(variables[i], values[i]);
    }

    @Override
    public long syncUnitMask() {
        return 3L | 1L << CONCAT_UNIT | 1L << EXPRESSION_UNIT | 1L << RESULT_UNIT;
    }

    @Override
    public void writeSyncUnit(int unit, ByteBuf output) {
        switch (unit) {
            case CONCAT_UNIT -> output.writeBoolean(concat);
            case EXPRESSION_UNIT -> writeString(output, expression);
            case RESULT_UNIT -> writeString(output, result);
            default -> super.writeSyncUnit(unit, output);
        }
    }

    @Override
    public void readSyncUnit(int unit, ByteBuf input) {
        switch (unit) {
            case CONCAT_UNIT -> hbm$syncSet$RadioTorchRelayBlockEntity$concat(input.readBoolean());
            case EXPRESSION_UNIT ->
                    hbm$syncSet$RadioTorchRelayBlockEntity$expression(readString(input));
            case RESULT_UNIT -> hbm$syncSet$RadioTorchRelayBlockEntity$result(readString(input));
            default -> super.readSyncUnit(unit, input);
        }
    }

    public final void hbm$syncSet$RadioTorchRelayBlockEntity$concat(boolean next) {
        if (this.concat != next) {
            this.concat = next;
            if ((1L << CONCAT_UNIT) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << CONCAT_UNIT);
        }
    }

    public final void hbm$syncSet$RadioTorchRelayBlockEntity$expression(String next) {
        if (this.expression != next) {
            boolean changed = !java.util.Objects.equals(this.expression, next);
            this.expression = next;
            if (changed)
                if ((1L << EXPRESSION_UNIT) == 0L) syncChanged(3);
                else syncUnitsChanged(3, 1L << EXPRESSION_UNIT);
        }
    }

    public final void hbm$syncSet$RadioTorchRelayBlockEntity$result(String next) {
        if (this.result != next) {
            boolean changed = !java.util.Objects.equals(this.result, next);
            this.result = next;
            if (changed)
                if ((1L << RESULT_UNIT) == 0L) syncChanged(3);
                else syncUnitsChanged(3, 1L << RESULT_UNIT);
        }
    }

    static {
        com.hbm.packet.SyncBindings.field(
                RadioTorchRelayBlockEntity.class, "expression", 3, 1L << EXPRESSION_UNIT);
        com.hbm.packet.SyncBindings.field(
                RadioTorchRelayBlockEntity.class, "result", 3, 1L << RESULT_UNIT);
    }
}
