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

package com.hbm.util.datafix;

import com.hbm.blocks.multiblock.MultiblockCoreIndex;
import com.hbm.interfaces.injected.ChunkExtension;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFix;
import com.mojang.datafixers.TypeRewriteRule;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.serialization.Dynamic;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;

final class MultiblockCellRefreshFix extends DataFix {

    MultiblockCellRefreshFix(Schema outputSchema) {
        super(outputSchema, false);
    }

    @Override
    protected TypeRewriteRule makeRule() {
        return fixTypeEverywhereTyped(
                "MultiblockCellRefreshFix",
                getInputSchema().getType(HbmDataFixers.CHUNK),
                chunk -> chunk.update(DSL.remainderFinder(), MultiblockCellRefreshFix::fix));
    }

    private static <T> Dynamic<T> fix(Dynamic<T> input) {
        var tag = (CompoundTag) input.convert(NbtOps.INSTANCE).getValue();
        var fixed = refresh(tag);
        if (fixed == tag && !tag.contains(CellDataFixContext.OWNERS)) return input;
        if (fixed == tag) fixed = CellChunk14.shallow(tag);
        fixed.remove(CellDataFixContext.OWNERS);
        return new Dynamic<>(NbtOps.INSTANCE, fixed).convert(input.getOps());
    }

    private static CompoundTag refresh(CompoundTag tag) {
        long[] rows = tag.getLongArray(ChunkExtension.CORE_INDEX_NBT_KEY).orElse(null);
        if (rows == null) return tag;
        var cells = new CellChunk14(tag);
        var owners = new Long2ObjectOpenHashMap<CompoundTag>();
        for (var entry : tag.getListOrEmpty(CellDataFixContext.OWNERS)) {
            var owner = (CompoundTag) entry;
            owners.put(owner.getLong("pos").orElseThrow(), owner.getCompoundOrEmpty("state"));
        }
        var retained = new LongArrayList(rows.length);
        int chunkX = tag.getIntOr("xPos", 0), chunkZ = tag.getIntOr("zPos", 0);
        int minY = tag.getIntOr("yPos", 0) * 16;
        for (long row : rows) {
            int key = (int) (row >>> 39) & 0xfffff;
            int x = (chunkX << 4) + (key >>> 16), z = (chunkZ << 4) + ((key >>> 12) & 15);
            int y = minY + (key & 4095);
            var actual = cells.state(x, y, z);
            if (((int) (row >>> 59) & 3) != MultiblockCoreIndex.FOLDED
                    || !CellLayouts15.stale(actual.getStringOr("Name", ""))) {
                retained.add(row);
                continue;
            }
            var core = CellDataFixContext.core(row, x, y, z);
            var state =
                    core.getX() >> 4 == chunkX && core.getZ() >> 4 == chunkZ
                            ? cells.state(core.getX(), core.getY(), core.getZ())
                            : owners.get(core.asLong());
            if (state == null || !CellLayouts15.has(state.getStringOr("Name", ""))) {
                retained.add(row);
                continue;
            }
            var replacement =
                    CellLayouts15.reconstruct(
                            state, x - core.getX(), y - core.getY(), z - core.getZ(), actual);
            cells.set(x, y, z, replacement == null ? CellChunk14.air() : replacement);
            if (replacement != null) retained.add(row);
        }
        var fixed = cells.write();
        if (retained.size() == rows.length) return fixed;
        if (fixed == tag) fixed = CellChunk14.shallow(tag);
        fixed.putLongArray(ChunkExtension.CORE_INDEX_NBT_KEY, retained.toLongArray());
        return fixed;
    }
}
