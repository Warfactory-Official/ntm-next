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

package com.hbm.client.render;

import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.util.GameTime;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class MachinePlacementOutline {
    private MachinePlacementOutline() {}

    public static @Nullable State extract(
            Level level, BlockHitResult hit, @Nullable Player player) {
        if (player == null
                || hit.getType() != HitResult.Type.BLOCK
                || !(player.getMainHandItem().getItem() instanceof BlockItem item)
                || !(item.getBlock() instanceof MultiblockCoreBlock block)) return null;

        var context =
                item.updatePlacementContext(
                        new BlockPlaceContext(
                                player, InteractionHand.MAIN_HAND, player.getMainHandItem(), hit));
        if (context == null) return null;

        var target =
                block.playerPlacement(context.getClickedPos(), context.getClickedFace(), player);
        Direction direction = target.facing();
        var state = block.getStateForPlacement(context);
        boolean placeable =
                context.canPlace()
                        && state != null
                        && item.canPlace(context, state)
                        && block.placementClear(level, target, player, context.getItemInHand());
        return new State(
                target.core(),
                block.placementOutline(direction),
                block.placementExtraOutlines(direction),
                block.placement().previewColors(),
                block.placementPortOutlines(direction),
                placeable);
    }

    public static void submit(
            State state,
            BlockOutlineRenderState outline,
            SubmitNodeCollector collector,
            PoseStack poses,
            LevelRenderState levelState) {
        int pulse =
                (int)
                        (255
                                * (Math.sin((GameTime.now() % (1000D * Math.PI)) / 250D) * 0.25D
                                        + 0.75D));
        int color = state.placeable ? 0xFF000000 | pulse << 8 : 0xFF000000 | pulse << 16;
        Vec3 camera = levelState.cameraRenderState.pos;
        poses.pushPose();
        poses.translate(
                state.core.getX() - camera.x,
                state.core.getY() - camera.y,
                state.core.getZ() - camera.z);
        collector.submitShapeOutline(
                poses,
                state.shape,
                RenderTypes.linesTranslucent(),
                color,
                2F,
                outline.isTranslucent());
        for (int i = 0; i < state.extras.length; i++) {
            int extraColor =
                    state.extraColors.length == 0 || state.extraColors[i] == -1
                            ? 0xFF000000 | pulse
                            : 0xFF000000 | state.extraColors[i];
            collector.submitShapeOutline(
                    poses,
                    state.extras[i],
                    RenderTypes.linesTranslucent(),
                    extraColor,
                    2F,
                    outline.isTranslucent());
        }
        for (VoxelShape port : state.ports)
            collector.submitShapeOutline(
                    poses,
                    port,
                    RenderTypes.linesTranslucent(),
                    0xff000000 | pulse << 16 | pulse << 8,
                    2F,
                    outline.isTranslucent());
        poses.popPose();
    }

    public record State(
            BlockPos core,
            VoxelShape shape,
            VoxelShape[] extras,
            int[] extraColors,
            VoxelShape[] ports,
            boolean placeable) {}
}
