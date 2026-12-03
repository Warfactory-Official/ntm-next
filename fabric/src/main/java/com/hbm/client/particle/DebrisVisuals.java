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

package com.hbm.client.particle;

import com.hbm.particle.DebrisParticle;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import dev.engine_room.flywheel.lib.visualization.VisualizationHelper;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;

public final class DebrisVisuals {

    private DebrisVisuals() {}

    public static boolean tryInstance(Level level, DebrisParticle particle) {
        if (!VisualizationManager.supportsVisualization(level)) return false;
        DebrisEffect effect = new DebrisEffect(level, particle);
        VisualizationHelper.queueAdd(effect);
        ((com.hbm.interfaces.injected.ClientLevelExtension) (((ClientLevel) level)))
                .hbm$debrisEffects()
                .add(effect);
        return true;
    }

    public static void tick() {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null) return;
        List<DebrisEffect> active =
                ((com.hbm.interfaces.injected.ClientLevelExtension) (current)).hbm$debrisEffects();
        if (active.isEmpty()) return;
        Iterator<DebrisEffect> it = active.iterator();
        while (it.hasNext()) {
            DebrisEffect e = it.next();
            if (e.expired()) {
                VisualizationHelper.queueRemove(e);
                it.remove();
            }
        }
    }

    public static void clear() {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null) return;
        List<DebrisEffect> active =
                ((com.hbm.interfaces.injected.ClientLevelExtension) (current)).hbm$debrisEffects();
        for (DebrisEffect effect : active) {
            effect.particle.remove();
            VisualizationHelper.queueRemove(effect);
        }
        active.clear();
    }
}
