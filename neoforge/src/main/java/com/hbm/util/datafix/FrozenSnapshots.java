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

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

final class FrozenSnapshots {
    private FrozenSnapshots() {}

    static List<CompoundTag> load(String resource) {
        var snapshots = new TreeMap<String, CompoundTag>();
        try {
            var module = FrozenSnapshots.class.getModule();
            if (module.isNamed()) {
                for (var owner : module.getLayer().modules()) {
                    try (var in = owner.getResourceAsStream(resource)) {
                        if (in != null) add(snapshots, in, resource);
                    }
                }
            } else {
                var resources = FrozenSnapshots.class.getClassLoader().getResources(resource);
                while (resources.hasMoreElements()) {
                    try (var in = resources.nextElement().openStream()) {
                        add(snapshots, in, resource);
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("reading " + resource, e);
        }
        var base = snapshots.remove("hbm");
        if (base == null) throw new IllegalStateException("missing frozen snapshot " + resource);
        var ordered = new ArrayList<CompoundTag>();
        ordered.add(base);
        ordered.addAll(snapshots.values());
        return ordered;
    }

    private static void add(Map<String, CompoundTag> snapshots, InputStream in, String resource)
            throws IOException {
        var snapshot = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        String namespace = snapshot.getString("namespace").orElseThrow();
        if (snapshots.putIfAbsent(namespace, snapshot) != null)
            throw new IllegalStateException("duplicate " + resource + " for " + namespace);
    }
}
