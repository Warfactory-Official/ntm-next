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

package com.hbm.explosion;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.PathType;

public final class NavigationRefresh {

    private NavigationRefresh() {}

    public static void blastEnded(ServerLevel level, BoundingBox bounds) {
        var cache = level.getPathTypeCache();
        long[] positions = cache.positions;
        PathType[] types = cache.pathTypes;
        for (int i = 0; i < positions.length; i++) {
            long pos = positions[i];
            if (types[i] != null
                    && bounds.isInside(
                            BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos))) {
                types[i] = null;
            }
        }
        var replanning = new ObjectArrayList<PathNavigation>();
        for (Mob mob : level.navigatingMobs) {
            PathNavigation navigation = mob.getNavigation();
            var path = navigation.getPath();
            if (path == null || path.isDone() || path.getNodeCount() == 0) continue;
            var end = path.getEndNode();
            double x = (end.x + mob.getX()) / 2.0;
            double y = (end.y + mob.getY()) / 2.0;
            double z = (end.z + mob.getZ()) / 2.0;
            double dx = x - Mth.clamp(x, bounds.minX() + 0.5, bounds.maxX() + 0.5);
            double dy = y - Mth.clamp(y, bounds.minY() + 0.5, bounds.maxY() + 0.5);
            double dz = z - Mth.clamp(z, bounds.minZ() + 0.5, bounds.maxZ() + 0.5);
            double reach = path.getNodeCount() - path.getNextNodeIndex();
            if (dx * dx + dy * dy + dz * dz < reach * reach) replanning.add(navigation);
        }
        for (PathNavigation navigation : replanning) navigation.recomputePath();
    }
}
