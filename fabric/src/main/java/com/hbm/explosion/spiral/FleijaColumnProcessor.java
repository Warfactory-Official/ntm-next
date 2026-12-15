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

package com.hbm.explosion.spiral;

import com.hbm.api.environment.Environment;
import com.hbm.blockentity.StructureAssemblyBlockEntity;
import com.hbm.blocks.ModBlocks;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.util.ChunkUtil;
import com.hbm.util.LineOfSight;
import com.hbm.util.SectionAccess;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

public final class FleijaColumnProcessor implements ExplosionColumnProcessor {

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final Long2ObjectLinkedOpenHashMap<ChunkCells> chunks =
            new Long2ObjectLinkedOpenHashMap<>();
    private final LongArrayList blockEntities = new LongArrayList();
    private @Nullable ChunkCells last;

    static int halfHeight(int radius, int x, int z) {
        int span = radius * radius - x * x - z * z;
        return span <= 0 ? -1 : (int) Math.sqrt(span);
    }

    @Override
    public void column(SpiralExplosion sweep, ServerLevel level, int x, int z) {
        int half = halfHeight(sweep.getRadius(), x, z);
        if (half < 0) return;
        int cx = sweep.getOriginX() + x;
        int cz = sweep.getOriginZ() + z;
        int bottom = Math.max(sweep.getOriginY() - half + 1, level.getMinY() + 1);
        int top = Math.min(sweep.getOriginY() + half, level.getMaxY());
        if (top < bottom) return;
        var chunk = level.getChunk(cx >> 4, cz >> 4);
        var cursor = sweep.getCursor();
        if (chunk.getSectionsCount() <= Long.SIZE) {
            clear(chunk, cursor, cx, cz, bottom, top);
            return;
        }
        var statue = ModBlocks.STATUE_ELB_F.get();
        for (int y = top; y >= bottom; y--) {
            var state = chunk.getBlockState(cursor.set(cx, y, cz));
            if (state != AIR && !state.is(statue)) level.setBlock(cursor, AIR, Block.UPDATE_ALL);
        }
    }

    private void clear(
            LevelChunk chunk,
            BlockPos.MutableBlockPos cursor,
            int cx,
            int cz,
            int bottom,
            int top) {
        ChunkCells record = last;
        if (record == null || record.chunk != chunk) {
            long key = chunk.getPos().pack();
            record = chunks.get(key);
            if (record == null) chunks.put(key, record = new ChunkCells(chunk));
            last = record;
        }
        LevelChunkSection[] sections = chunk.getSections();
        var statue = ModBlocks.STATUE_ELB_F.get();
        int lx = cx & 15;
        int lz = cz & 15;
        for (int y = top; y >= bottom; y--) {
            int index = chunk.getSectionIndex(y);
            LevelChunkSection section = sections[index];
            if (section.hasOnlyAir()) {
                y &= ~15;
                continue;
            }
            BlockState state = section.getBlockState(lx, y & 15, lz);
            if (state == AIR || state.is(statue)) continue;
            long pos = BlockPos.asLong(cx, y, cz);
            if (state.hasBlockEntity()) {
                blockEntities.add(pos);
                continue;
            }
            RadiationSystemNT.onBlockStateReplaced(chunk, cursor.set(cx, y, cz), AIR);
            section.setBlockState(lx, y & 15, lz, AIR, false);
            record.cells.add(pos);
            record.states.add(state);
            record.sections |= 1L << index;
        }
    }

    @Override
    public void flush(SpiralExplosion sweep, ServerLevel level) {
        last = null;
        if (chunks.isEmpty() && blockEntities.isEmpty()) return;
        LineOfSight.writes++;
        var cursor = sweep.getCursor();
        var lights = new LongArrayList();
        for (ChunkCells record : chunks.values()) {
            LevelChunk chunk = record.chunk;
            lights.clear();
            for (int i = 0, n = record.cells.size(); i < n; i++) {
                long pos = record.cells.getLong(i);
                BlockState old = record.states.get(i);
                cursor.set(pos);
                if (ChunkUtil.postCarveBlockUpdate(level, chunk, cursor, old, AIR)) lights.add(pos);
                level.updatePOIOnBlockStateChange(cursor, old, AIR);
                level.getChunkSource().blockChanged(cursor);
                StructureAssemblyBlockEntity.blockChanged(chunk, cursor);
                if (Environment.installed()) Environment.blockChanged(level, cursor, old, AIR);
            }
            chunk.markUnsaved();
            ChunkUtil.updateLight(level, chunk, lights, record.sections);
        }
        for (int i = 0, n = blockEntities.size(); i < n; i++) {
            level.setBlock(cursor.set(blockEntities.getLong(i)), AIR, Block.UPDATE_ALL);
        }
        blockEntities.clear();

        var reader = new SectionAccess.LoadingReader(level);
        var borders = new LongArrayList();
        var bordering = new ArrayList<BlockState>();
        for (ChunkCells record : chunks.values()) {
            for (int i = 0, n = record.cells.size(); i < n; i++) {
                long pos = record.cells.getLong(i);
                int x = BlockPos.getX(pos), y = BlockPos.getY(pos), z = BlockPos.getZ(pos);
                if (!reader.read(x, y - 1, z).isAir()
                        || !reader.read(x, y + 1, z).isAir()
                        || !reader.read(x - 1, y, z).isAir()
                        || !reader.read(x + 1, y, z).isAir()
                        || !reader.read(x, y, z - 1).isAir()
                        || !reader.read(x, y, z + 1).isAir()) {
                    borders.add(pos);
                    bordering.add(record.states.get(i));
                }
            }
        }
        chunks.clear();
        for (int i = 0, n = borders.size(); i < n; i++) {
            BlockState old = bordering.get(i);
            cursor.set(borders.getLong(i));
            level.updateNeighborsAt(cursor, old.getBlock());
            old.updateIndirectNeighbourShapes(level, cursor, Block.UPDATE_CLIENTS);
            AIR.updateNeighbourShapes(level, cursor, Block.UPDATE_CLIENTS);
        }
    }

    private static final class ChunkCells {
        final LevelChunk chunk;
        final LongArrayList cells = new LongArrayList();
        final ArrayList<BlockState> states = new ArrayList<>();
        long sections;

        ChunkCells(LevelChunk chunk) {
            this.chunk = chunk;
        }
    }
}
