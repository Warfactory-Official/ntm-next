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

package com.hbm.compat.computercraft.rtty;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.turtle.TurtleSide;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class RttyCardPeripheral implements RttyMethods {

    private final RttyAccess rtty;
    private final Object target;
    private final @Nullable TurtleSide side;
    private final @Nullable UUID address;

    public RttyCardPeripheral(RttyHost host, Object target) {
        this(host, target, null, null);
    }

    public RttyCardPeripheral(
            RttyHost host, Object target, @Nullable TurtleSide side, @Nullable UUID address) {
        rtty = new RttyAccess(host);
        this.target = target;
        this.side = side;
        this.address = address;
    }

    @Override
    public RttyAccess rttyAccess() {
        return rtty;
    }

    @LuaFunction
    public final Object[] open(IComputerAccess computer, String channel) throws LuaException {
        return rtty.open(computer, channel);
    }

    @LuaFunction(mainThread = true)
    public final Object[] bindEvent(IComputerAccess computer, String channel) throws LuaException {
        rtty.bindEvent(computer, channel);
        return new Object[] {};
    }

    @LuaFunction(mainThread = true)
    public final Object[] unbindEvent(IComputerAccess computer, String channel)
            throws LuaException {
        rtty.unbindEvent(computer, channel);
        return new Object[] {};
    }

    @Override
    public String getType() {
        return "rtty";
    }

    @Override
    public Object getTarget() {
        return target;
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return other == this
                || address != null
                        && other instanceof RttyCardPeripheral card
                        && target == card.target
                        && side == card.side
                        && address.equals(card.address);
    }
}
