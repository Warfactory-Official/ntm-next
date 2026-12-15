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

package com.hbm.uninos.graph;

import com.hbm.blockentity.TransitionWatch;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.platform.BlockLookupCache;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

public abstract class GatherFace<H, V, E> implements TransitionWatch.Watcher {

    public final long posKey;
    public final BlockPos npos;
    public final @Nullable Direction side;
    public final BlockLookupCache<H> provider;
    public final BlockLookupCache<H> receiver;
    public @Nullable H memoProvider;
    public @Nullable H memoReceiver;
    private @Nullable BlockEntity anchor;
    private @Nullable BlockLookupCache<V> foreign;
    private @Nullable E endpoint;

    protected GatherFace(
            long posKey,
            @Nullable Direction side,
            BlockLookupCache<H> provider,
            BlockLookupCache<H> receiver) {
        this.posKey = posKey;
        this.side = side;
        this.npos = BlockPos.of(posKey);
        this.provider = provider;
        this.receiver = receiver;
    }

    protected abstract BlockLookupCache<V> foreignCache(
            ServerLevel level, BlockPos pos, @Nullable Direction side);

    protected abstract E newEndpoint(V store);

    protected abstract void rebind(E endpoint, V store);

    public final @Nullable E foreign(ServerLevel level) {
        if (foreign == null) foreign = foreignCache(level, npos, side);
        V store = foreign.find();
        if (store == null) return null;
        if (endpoint == null) endpoint = newEndpoint(store);
        else rebind(endpoint, store);
        return endpoint;
    }

    public boolean memoLive() {
        return anchor != null;
    }

    protected final void anchor(ServerLevel level, BlockEntity owner) {
        anchor = owner;
        ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                .hbm$transitions()
                .watch(owner.getBlockPos().asLong(), this);
    }

    public void disarm() {
        BlockEntity be = anchor;
        if (be == null) return;
        anchor = null;
        memoProvider = null;
        memoReceiver = null;
        ((com.hbm.interfaces.injected.ServerLevelExtension) (((ServerLevel) be.getLevel())))
                .hbm$transitions()
                .unwatch(be.getBlockPos().asLong(), this);
    }

    @Override
    public void gone(BlockEntity be, boolean expired) {
        disarm();
    }

    public void memoise(ServerLevel level, @Nullable BlockEntity owner) {
        disarm();
        if (owner == null) return;
        H p = provider.find();
        H r = receiver.find();
        BlockEntity pa = p == null ? null : p instanceof BlockEntity be ? be : owner;
        BlockEntity ra = r == null ? null : r instanceof BlockEntity be ? be : owner;
        BlockEntity be = pa != null ? pa : ra;
        if (be == null || (pa != null && ra != null && pa != ra)) return;
        BlockPos at = be.getBlockPos();
        if (MultiblockCoreBlock.readableChunk(level, at.getX(), at.getZ()) == null) return;
        anchor = be;
        memoProvider = p;
        memoReceiver = r;
        ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                .hbm$transitions()
                .watch(at.asLong(), this);
    }
}
