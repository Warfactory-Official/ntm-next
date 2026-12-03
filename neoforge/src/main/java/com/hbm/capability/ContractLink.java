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

package com.hbm.capability;

import com.hbm.blockentity.TransitionWatch;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class ContractLink<T> implements TransitionWatch.Watcher {

    public interface Resolver<T> {
        @Nullable T at(Level level, BlockPos pos);
    }

    private final Resolver<T> resolver;
    private @Nullable T resolved;
    private @Nullable BlockEntity watched;
    private boolean known;
    private boolean connected;

    public ContractLink(Resolver<T> resolver) {
        this.resolver = resolver;
    }

    public boolean refresh(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) return false;
        release();
        if (!level.isLoaded(pos)) return false;
        T found = resolver.at(level, pos);
        if (found != null) {
            BlockPos at = found instanceof BlockEntity be ? be.getBlockPos() : pos;
            if (MultiblockCoreBlock.readableChunk(server, at.getX(), at.getZ()) == null)
                return false;
            if (found instanceof BlockEntity be) {
                watched = be;
                ((com.hbm.interfaces.injected.ServerLevelExtension) (server))
                        .hbm$transitions()
                        .watch(at.asLong(), this);
            }
        }
        resolved = found;
        boolean was = connected;
        connected = found != null;
        known = true;
        return connected != was;
    }

    public @Nullable T get(Level level, BlockPos pos) {
        if (level.isClientSide()) return level.isLoaded(pos) ? resolver.at(level, pos) : null;
        if (known) return resolved;
        if (!connected) return null;
        refresh(level, pos);
        return resolved;
    }

    @Override
    public void gone(BlockEntity be, boolean expired) {
        release();
    }

    public void release() {
        resolved = null;
        known = false;
        BlockEntity be = watched;
        if (be == null) return;
        watched = null;
        ((com.hbm.interfaces.injected.ServerLevelExtension) (((ServerLevel) be.getLevel())))
                .hbm$transitions()
                .unwatch(be.getBlockPos().asLong(), this);
    }

    public void load(ValueInput input, String key) {
        connected = input.getBooleanOr(key, false);
    }

    public void save(ValueOutput output, String key) {
        output.putBoolean(key, connected);
    }
}
