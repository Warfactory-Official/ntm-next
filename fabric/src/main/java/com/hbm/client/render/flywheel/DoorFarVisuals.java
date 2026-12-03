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

import com.hbm.blockentity.door.DoorBlockEntity;
import com.hbm.blockentity.door.DoorTypes;
import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.GenericDoorBlock;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.client.render.DoorState;
import com.hbm.util.RegistryUtil;
import dev.engine_room.flywheel.api.model.Mesh;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.visual.FarVisualState;
import dev.engine_room.flywheel.api.visualization.FarVisualModel;
import dev.engine_room.flywheel.api.visualization.FarVisualRegistry;
import dev.engine_room.flywheel.lib.model.SingleMeshModel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

final class DoorFarVisuals {
    private DoorFarVisuals() {}

    static void register() {
        var doors =
                BuiltInRegistries.BLOCK.stream()
                        .filter(GenericDoorBlock.class::isInstance)
                        .toArray(Block[]::new);
        FarVisualRegistry.register(RegistryUtil.id("doors"), DoorFarVisuals::door, doors);
        FarVisualRegistry.register(
                RegistryUtil.id("blast_door"),
                BlastDoorVisual::farModel,
                ModBlocks.BLAST_DOOR.get());
    }

    private static FarVisualModel door(BlockState state) {
        var block = (GenericDoorBlock) state.getBlock();
        var door = new DoorState();
        door.kind = block.kind;
        door.look = block.kind.getRenderDefinition();
        door.skinIndex = GenericDoorBlock.skinIndex(state);
        door.facing = state.getValue(MultiblockCoreBlock.FACING);
        boolean open = state.getValue(GenericDoorBlock.OPEN);
        door.doorState = open ? DoorBlockEntity.OPEN : DoorBlockEntity.CLOSED;
        door.openTicks = open ? block.kind.getOpeningTicks() : 0F;
        var frame = door.emit();
        var base =
                new Matrix4f().translation(.5F, 0F, .5F).rotateY(door.facingYaw() * Mth.DEG_TO_RAD);
        var parts = new ArrayList<FarVisualState.Node>(frame.size());
        for (int i = 0; i < frame.size(); i++) {
            var part = frame.get(i);
            if (part.hidden) continue;
            Mesh mesh;
            if (part.mesh != null) {
                mesh = PackedQuadMesh.of(part.mesh);
            } else {
                var source = part.model;
                var group = source.groups[part.group];
                var planes = part.cpuPlanes();
                if (planes != null) {
                    group = group.clipped(source.smoothing(), planes);
                    if (group == null) continue;
                }
                mesh = PackedQuadMesh.of(group, planes != null || source.smoothing());
            }
            if (mesh.vertexCount() == 0) continue;
            boolean blended =
                    (block.kind == DoorTypes.SILO_HATCH || block.kind == DoorTypes.SILO_HATCH_LARGE)
                            && VisualTextures.translucentTexture(part.texture);
            var material = DoorVisual.farMaterial(part.texture, frame.cull, blended);
            var pose = new Matrix4f(base).mul(part.drawPose());
            parts.add(geometry(new SingleMeshModel(mesh, material), pose));
        }
        return new FarVisualModel(parts);
    }

    static FarVisualState.Node geometry(Model model, Matrix4fc pose) {
        return new FarVisualState.Group(
                pose,
                new Matrix3f(pose).invert().transpose(),
                List.of(new FarVisualState.Geometry(model, FarVisualState.Appearance.lit(0))));
    }
}
