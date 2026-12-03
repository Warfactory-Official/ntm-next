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

package com.hbm.blockentity;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class TransitionWatch {

    public interface Watcher {
        void gone(BlockEntity be, boolean expired);
    }

    public interface ChunkWatcher {
        void suspended(long chunk);

        void resumed(long chunk);
    }

    private final Long2ObjectOpenHashMap<ArrayList<Watcher>> byPos = new Long2ObjectOpenHashMap<>();
    private final ArrayList<ChunkWatcher> chunkWatchers = new ArrayList<>(2);

    public void watch(long pos, Watcher watcher) {
        byPos.computeIfAbsent(pos, _ -> new ArrayList<>(1)).add(watcher);
    }

    public void unwatch(long pos, Watcher watcher) {
        ArrayList<Watcher> watchers = byPos.get(pos);
        for (int i = watchers.size() - 1; i >= 0; i--) {
            if (watchers.get(i) == watcher) {
                watchers.remove(i);
                break;
            }
        }
        if (watchers.isEmpty()) byPos.remove(pos);
    }

    public void watchChunks(ChunkWatcher watcher) {
        chunkWatchers.add(watcher);
    }

    public void suspended(long chunk) {
        for (int i = 0; i < chunkWatchers.size(); i++) chunkWatchers.get(i).suspended(chunk);
    }

    public void resumed(long chunk) {
        for (int i = 0; i < chunkWatchers.size(); i++) chunkWatchers.get(i).resumed(chunk);
    }

    public void gone(BlockEntity be, boolean expired) {
        ArrayList<Watcher> watchers = byPos.get(be.getBlockPos().asLong());
        if (watchers == null) return;
        for (int i = watchers.size() - 1; i >= 0; i--) watchers.get(i).gone(be, expired);
    }
}
