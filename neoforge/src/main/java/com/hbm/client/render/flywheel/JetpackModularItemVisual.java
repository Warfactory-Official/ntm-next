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

package com.hbm.client.render.flywheel;

import com.hbm.client.render.JetpackModularItemRenderer;
import com.hbm.items.armor.JetpackModularItem;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class JetpackModularItemVisual extends HbmItemVisual {
    private final JetpackModularItem.Loadout loadout;
    private final List<TransformedInstance> parts = new ArrayList<>();
    private final FloatArrayList offsets = new FloatArrayList();
    private final Matrix4f world = new Matrix4f();

    public JetpackModularItemVisual(VisualizationContext ctx, JetpackModularItem.Loadout loadout) {
        super(ctx);
        this.loadout = loadout;
        JetpackModularItemRenderer.visit(
                loadout,
                true,
                (group, texture, x) -> {
                    parts.add(
                            transformed(
                                    ItemMaterials.part(
                                            JetpackModularItemRenderer.MESH,
                                            group,
                                            ItemMaterials.cutout(texture, true))));
                    offsets.add(x);
                });
    }

    @Override
    public boolean update(ItemStack stack) {
        return JetpackModularItem.loadout(stack).equals(loadout);
    }

    @Override
    protected void frame(Matrix4fc pose, int light, int overlay, float partialTick) {
        for (int i = 0; i < parts.size(); i++) {
            write(parts.get(i), world.set(pose).translate(offsets.getFloat(i), 0F, 0F), -1, light);
        }
    }
}
