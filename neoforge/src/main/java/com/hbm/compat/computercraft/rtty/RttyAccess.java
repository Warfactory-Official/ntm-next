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

package com.hbm.compat.computercraft.rtty;

import com.hbm.handler.radio.RadioSignal;
import com.hbm.handler.radio.RadioSystem;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.peripheral.AttachedComputerSet;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.NotAttachedException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

public final class RttyAccess {

    private static final VarHandle DIMENSION;

    static {
        try {
            DIMENSION =
                    MethodHandles.lookup()
                            .findVarHandle(RttyAccess.class, "dimension", ResourceKey.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private final RttyHost host;
    private final Object session = RadioSystem.session();
    private final AttachedComputerSet computers = new AttachedComputerSet();
    private final Map<String, Long> timestamps = new HashMap<>();
    private List<String> publishedBindings = List.of();
    private ResourceKey<Level> dimension;

    public RttyAccess(RttyHost host) {
        this.host = host;
        publishDimension();
    }

    public void attach(IComputerAccess computer) {
        computers.add(computer);
    }

    public void detach(IComputerAccess computer) {
        computers.remove(computer);
    }

    public void invalidate() {
        DIMENSION.setRelease(this, null);
    }

    public void publishDimension() {
        ServerLevel level = host.level();
        if (level != null && RadioSystem.sessionValid(session)) RadioSystem.attach(level);
        DIMENSION.setRelease(
                this,
                level == null || !RadioSystem.sessionValid(session) ? null : level.dimension());
    }

    public void tick() {
        ServerLevel level = host.level();
        if (level == null || !RadioSystem.sessionValid(session)) {
            invalidate();
            return;
        }
        RadioSystem.attach(level);
        DIMENSION.setRelease(this, level.dimension());
        List<String> bindings = host.bindings();
        if (publishedBindings != bindings) {
            timestamps.keySet().retainAll(bindings);
            for (String channel : bindings) timestamps.putIfAbsent(channel, -1L);
            publishedBindings = bindings;
        }
        if (timestamps.isEmpty()) return;
        for (Map.Entry<String, Long> event : timestamps.entrySet()) {
            var channel = RadioSystem.read(level, event.getKey());
            if (channel == null) continue;
            var value = channel.snapshot();
            if (value.stamp() <= event.getValue()) continue;
            event.setValue(value.stamp());
            computers.queueEvent(event.getKey(), luaValue(value.signal()));
        }
    }

    public Object[] open(IComputerAccess computer, String channel) throws LuaException {
        parseChannel(channel);
        dimension(computer);
        return new Object[] {new RttyChannelHandle(this, computer, channel)};
    }

    public void bindEvent(IComputerAccess computer, String channel) throws LuaException {
        parseChannel(channel);
        currentDimension(computer);
        List<String> bindings = host.bindings();
        if (!bindings.contains(channel)) {
            List<String> next = new ArrayList<>(bindings);
            next.add(channel);
            host.bindings(List.copyOf(next));
        }
        timestamps.put(channel, -1L);
    }

    public void unbindEvent(IComputerAccess computer, String channel) throws LuaException {
        parseChannel(channel);
        currentDimension(computer);
        List<String> bindings = host.bindings();
        if (bindings.contains(channel)) {
            List<String> next = new ArrayList<>(bindings);
            next.remove(channel);
            host.bindings(List.copyOf(next));
        }
        timestamps.remove(channel);
    }

    @SuppressWarnings("unchecked")
    ResourceKey<Level> dimension(IComputerAccess computer) throws LuaException {
        try {
            computer.getAttachmentName();
        } catch (NotAttachedException e) {
            throw new LuaException("no such component");
        }
        ResourceKey<Level> key = (ResourceKey<Level>) DIMENSION.getAcquire(this);
        if (key == null || !RadioSystem.sessionValid(session))
            throw new LuaException("no such component");
        return key;
    }

    ResourceKey<Level> currentDimension(IComputerAccess computer) throws LuaException {
        dimension(computer);
        ServerLevel level = host.level();
        if (level == null) throw new LuaException("no such component");
        return level.dimension();
    }

    void write(ResourceKey<Level> dimension, String channel, Object signal) {
        RadioSystem.send(session, dimension, channel, signal);
    }

    private static void parseChannel(String channel) throws LuaException {
        if (channel.isEmpty())
            throw new LuaException("bad argument #1 (channel name expected, got no value)");
    }

    Object sessionToken() {
        return session;
    }

    static Object luaValue(RadioSignal signal) {
        return switch (signal) {
            case RadioSignal.Text value -> value.text();
            case RadioSignal.Char value -> value.value();
            case RadioSignal.Int32 value -> value.value();
            case RadioSignal.Int64 value -> value.value();
            case RadioSignal.Decimal value -> value.value();
            case RadioSignal.Value value -> value.value();
        };
    }
}
