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

import com.hbm.util.ChunkPositionIndex;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;

public final class CapListeners {

    private final Long2ObjectOpenHashMap<ArrayList<BooleanSupplier>> byPos =
            new Long2ObjectOpenHashMap<>();
    private final ChunkPositionIndex byChunk = new ChunkPositionIndex();

    public Registration listen(Iterable<BlockPos> positions, BooleanSupplier listener) {
        var keys = new LongArrayList();
        for (BlockPos pos : positions) {
            long posKey = pos.asLong();
            ArrayList<BooleanSupplier> at = byPos.get(posKey);
            if (at == null) {
                byPos.put(posKey, at = new ArrayList<>(1));
                byChunk.add(posKey);
            }
            at.add(listener);
            keys.add(posKey);
        }
        return new Registration(keys, listener);
    }

    public void changed(long posKey) {
        ArrayList<BooleanSupplier> at = byPos.get(posKey);
        if (at == null) return;
        for (int i = at.size() - 1; i >= 0; i--) at.get(i).getAsBoolean();
    }

    public void chunkChanged(long chunkKey) {
        LongOpenHashSet positions = byChunk.get(chunkKey);
        if (positions == null) return;
        for (LongIterator it = positions.iterator(); it.hasNext(); ) changed(it.nextLong());
    }

    public final class Registration {

        private final LongArrayList positions;
        private final BooleanSupplier listener;

        private Registration(LongArrayList positions, BooleanSupplier listener) {
            this.positions = positions;
            this.listener = listener;
        }

        public void leave() {
            for (int i = 0, size = positions.size(); i < size; i++) {
                long posKey = positions.getLong(i);
                ArrayList<BooleanSupplier> at = byPos.get(posKey);
                at.remove(listener);
                if (at.isEmpty()) {
                    byPos.remove(posKey);
                    byChunk.remove(posKey);
                }
            }
        }
    }
}
