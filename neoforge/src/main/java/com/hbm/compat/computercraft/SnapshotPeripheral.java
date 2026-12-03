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

package com.hbm.compat.computercraft;

import dan200.computercraft.api.lua.LuaException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

public abstract class SnapshotPeripheral<BE extends BlockEntity> extends BlockEntityPeripheral<BE> {

    private static final VarHandle SEQ;
    private static final VarHandle LONGS = MethodHandles.arrayElementVarHandle(long[].class);
    private static final VarHandle REFS = MethodHandles.arrayElementVarHandle(Object[].class);
    private static final int SPINS = 64;

    static {
        try {
            SEQ = MethodHandles.lookup().findVarHandle(SnapshotPeripheral.class, "seq", int.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private final long[] longs;
    private final Object[] refs;
    private int seq;
    int refreshIndex;

    protected SnapshotPeripheral(BE machine, String type, int longs, int refs) {
        super(machine, type);
        this.longs = new long[longs];
        this.refs = new Object[refs];
    }

    @FunctionalInterface
    protected interface Readout {
        Object[] read(SnapshotPeripheral<?> snapshot);
    }

    protected abstract void capture(BE machine);

    final void issue() {
        refresh();
        SnapshotRefresh.of(target).add(this);
    }

    @Override
    public final void sever() {
        SnapshotRefresh.of(target).remove(this);
        super.sever();
    }

    @Override
    public final void rearm(BlockEntity be) {
        super.rearm(be);
        SnapshotRefresh.of(be).add(this);
    }

    final void refresh() {
        int s = seq;
        SEQ.setOpaque(this, s + 1);
        VarHandle.storeStoreFence();
        capture(target);
        SEQ.setRelease(this, s + 2);
    }

    protected final void put(int slot, long value) {
        longs[slot] = value;
    }

    protected final void put(int slot, double value) {
        longs[slot] = Double.doubleToRawLongBits(value);
    }

    protected final void put(int slot, boolean value) {
        longs[slot] = value ? 1L : 0L;
    }

    protected final void putRef(int slot, @Nullable Object value) {
        refs[slot] = value;
    }

    public final long longAt(int slot) {
        return (long) LONGS.getOpaque(longs, slot);
    }

    public final int intAt(int slot) {
        return (int) (long) LONGS.getOpaque(longs, slot);
    }

    public final double doubleAt(int slot) {
        return Double.longBitsToDouble((long) LONGS.getOpaque(longs, slot));
    }

    public final boolean booleanAt(int slot) {
        return (long) LONGS.getOpaque(longs, slot) != 0L;
    }

    public final @Nullable Object refAt(int slot) {
        return REFS.getOpaque(refs, slot);
    }

    protected final SnapshotPeripheral<BE> published() throws LuaException {
        target();
        return this;
    }

    protected final Object[] read(Readout readout) throws LuaException {
        target();
        for (int spins = 0; ; spins++) {
            int s = (int) SEQ.getAcquire(this);
            if ((s & 1) == 0) {
                Object[] out = readout.read(this);
                VarHandle.loadLoadFence();
                if ((int) SEQ.getAcquire(this) == s) return out;
            }
            if (spins < SPINS) {
                Thread.onSpinWait();
            } else {
                Thread.yield();
            }
        }
    }
}
