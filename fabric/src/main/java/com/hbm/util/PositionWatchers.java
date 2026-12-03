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

package com.hbm.util;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

public final class PositionWatchers {

    private static int kinds;

    @SuppressWarnings("unchecked")
    private Long2ObjectOpenHashMap<List<Object>>[] byKind = new Long2ObjectOpenHashMap[0];

    public static synchronized <T> Kind<T> kind() {
        return new Kind<>(kinds++);
    }

    private @Nullable Long2ObjectOpenHashMap<List<Object>> existing(int index) {
        return index < byKind.length ? byKind[index] : null;
    }

    private Long2ObjectOpenHashMap<List<Object>> keys(int index) {
        if (index >= byKind.length) byKind = Arrays.copyOf(byKind, index + 1);
        Long2ObjectOpenHashMap<List<Object>> keys = byKind[index];
        if (keys == null) byKind[index] = keys = new Long2ObjectOpenHashMap<>();
        return keys;
    }

    public static final class Kind<T> {
        private final int index;

        private Kind(int index) {
            this.index = index;
        }

        public void add(ServerLevel level, long key, T watcher) {
            List<Object> watchers =
                    ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                            .hbm$positionWatchers()
                            .keys(index)
                            .computeIfAbsent(key, _ -> new ArrayList<>(1));
            if (!watchers.contains(watcher)) watchers.add(watcher);
        }

        public void remove(ServerLevel level, long key, T watcher) {
            Long2ObjectOpenHashMap<List<Object>> keys =
                    ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                            .hbm$positionWatchers()
                            .existing(index);
            if (keys == null) return;
            List<Object> watchers = keys.get(key);
            if (watchers == null || !watchers.remove(watcher)) return;
            if (watchers.isEmpty()) keys.remove(key);
        }

        @SuppressWarnings("unchecked")
        public List<T> at(ServerLevel level, long key) {
            Long2ObjectOpenHashMap<List<Object>> keys =
                    ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                            .hbm$positionWatchers()
                            .existing(index);
            List<Object> watchers = keys == null ? null : keys.get(key);
            return watchers == null ? List.of() : (List<T>) watchers;
        }
    }
}
