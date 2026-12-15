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

import com.hbm.handler.radio.RadioSystem;
import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IComputerAccess;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class RttyChannelHandle {

    private static final VarHandle LAST_READ;

    static {
        try {
            LAST_READ =
                    MethodHandles.lookup()
                            .findVarHandle(RttyChannelHandle.class, "lastRead", long.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private final RttyAccess access;
    private final IComputerAccess computer;
    private final String channel;
    private long lastRead = -1L;

    RttyChannelHandle(RttyAccess access, IComputerAccess computer, String channel) {
        this.access = access;
        this.computer = computer;
        this.channel = channel;
    }

    @LuaFunction
    public String channel() {
        return channel;
    }

    @LuaFunction
    public Object[] read() throws LuaException {
        return read(access.dimension(computer));
    }

    @LuaFunction(mainThread = true)
    public Object[] readSync() throws LuaException {
        return read(access.currentDimension(computer));
    }

    private Object[] read(ResourceKey<Level> dimension) {
        var current = RadioSystem.read(access.sessionToken(), dimension, channel);
        if (current == null) return new Object[] {null, false};
        var value = current.snapshot();
        long previous = (long) LAST_READ.getAndSet(this, value.stamp());
        return new Object[] {RttyAccess.luaValue(value.signal()), value.stamp() > previous};
    }

    @LuaFunction
    public Object[] write(IArguments args) throws LuaException {
        Object signal = signal(args);
        return write(access.dimension(computer), signal);
    }

    @LuaFunction(mainThread = true)
    public Object[] writeSync(IArguments args) throws LuaException {
        Object signal = signal(args);
        return write(access.currentDimension(computer), signal);
    }

    private Object[] write(ResourceKey<Level> dimension, Object signal) {
        if (signal == null) return new Object[] {null, "unknown error"};
        access.write(dimension, channel, signal);
        return new Object[] {};
    }

    private static Object signal(IArguments args) throws LuaException {
        if (args.count() == 0)
            throw new LuaException("bad arguments #1 (value expected, got no value)");
        return args.get(0);
    }
}
