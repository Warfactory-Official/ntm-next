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

package com.hbm.handler.neutron;

import com.hbm.capability.Binding;
import com.hbm.capability.ForeignBridges;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class QueuedRays implements Binding {

    private static final NeutronRay DROPPED = _ -> {};

    private final ServerLevel level;
    private long walk = -1;
    private int from;
    private int to;

    public QueuedRays(BlockEntity source) {
        level = (ServerLevel) source.getLevel();
        ForeignBridges.of(source).bind(this);
    }

    public void add(NeutronRay ray) {
        List<NeutronRay> queue =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$neutronRays();
        long current = NeutronHandler.walks();
        if (walk != current) {
            walk = current;
            from = queue.size();
        }
        queue.add(ray);
        to = queue.size();
    }

    @Override
    public void sever() {
        if (walk != NeutronHandler.walks()) return;
        List<NeutronRay> queue =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$neutronRays();
        for (int i = from; i < to; i++) queue.set(i, DROPPED);
        walk = -1;
    }

    @Override
    public void rearm(BlockEntity be) {}
}
