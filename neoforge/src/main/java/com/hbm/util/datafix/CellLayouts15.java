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

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.jspecify.annotations.Nullable;

final class CellLayouts15 {
    private static final String RESOURCE = "hbm/datafix/multiblock_cells_15.nbt";
    private static final Set<String> PRESERVED = Set.of("open", "waterlogged");

    private CellLayouts15() {}

    static boolean has(String coreName) {
        return Tables.DATA.layouts().containsKey(coreName);
    }

    static boolean stale(String cellName) {
        return Tables.DATA.stale().contains(cellName);
    }

    static @Nullable CompoundTag reconstruct(
            CompoundTag core, int dx, int dy, int dz, CompoundTag saved) {
        var cell = cells(core).get(BlockPos.asLong(dx, dy, dz));
        if (cell == null) return null;
        var state = cell.copy();
        var properties = state.getCompoundOrEmpty("Properties");
        var before = saved.getCompoundOrEmpty("Properties");
        for (var key : PRESERVED) {
            if (properties.contains(key) && before.contains(key))
                properties.put(key, before.get(key).copy());
        }
        return state;
    }

    private static Long2ObjectMap<CompoundTag> cells(CompoundTag core) {
        var facings = Tables.DATA.layouts().get(core.getStringOr("Name", ""));
        return facings.getOrDefault(
                core.getCompoundOrEmpty("Properties").getStringOr("facing", ""),
                facings.get("north"));
    }

    private static Data load() {
        var layouts = new HashMap<String, Map<String, Long2ObjectMap<CompoundTag>>>();
        var reshaped = new HashMap<String, String>();
        for (var snapshot : FrozenSnapshots.load(RESOURCE)) {
            String namespace = snapshot.getString("namespace").orElseThrow();
            var entries = snapshot.getCompound("layouts").orElseThrow();
            for (String id : entries.keySet()) {
                if (!id.startsWith(namespace + ":")) {
                    String prior = reshaped.putIfAbsent(id, namespace);
                    if (prior != null)
                        throw new IllegalStateException(
                                prior + " and " + namespace + " both reshape " + id);
                } else if (reshaped.containsKey(id)) {
                    continue;
                }
                layouts.put(id, read(entries.getCompound(id).orElseThrow()));
            }
        }
        var stale = new HashSet<String>();
        layouts.forEach(
                (core, facings) ->
                        facings.forEach(
                                (facing, cells) ->
                                        CellLayouts14.visit(
                                                core,
                                                facing,
                                                offset -> {
                                                    var before =
                                                            CellLayouts14.state(
                                                                    core, facing, offset);
                                                    if (!before.equals(cells.get(offset)))
                                                        stale.add(before.getStringOr("Name", ""));
                                                })));
        return new Data(Map.copyOf(layouts), Set.copyOf(stale));
    }

    private static Map<String, Long2ObjectMap<CompoundTag>> read(CompoundTag tag) {
        var facings = new HashMap<String, Long2ObjectMap<CompoundTag>>();
        var directions = tag.getCompound("facings").orElseThrow();
        for (String direction : directions.keySet()) {
            var cells = new Long2ObjectOpenHashMap<CompoundTag>();
            for (var entry :
                    directions.getList(direction).orElseThrow().compoundStream().toList()) {
                cells.put(
                        entry.getLong("offset").orElseThrow(),
                        entry.getCompound("state").orElseThrow());
            }
            facings.put(direction, cells);
        }
        return Map.copyOf(facings);
    }

    private record Data(
            Map<String, Map<String, Long2ObjectMap<CompoundTag>>> layouts, Set<String> stale) {}

    private static final class Tables {
        private static final Data DATA = load();
    }
}
