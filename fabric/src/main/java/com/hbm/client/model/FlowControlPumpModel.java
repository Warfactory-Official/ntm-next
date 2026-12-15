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

package com.hbm.client.model;

import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.util.Facing;
import com.hbm.util.RegistryUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

public record FlowControlPumpModel() implements BlockModel<HFRWavefrontObject> {

    public static final Identifier OBJ = RegistryUtil.id("models/network/flow_control_pump.obj");
    public static final String ROTOR = "Rotor";

    @Override
    public HFRWavefrontObject prepare() {
        HFRWavefrontObject model = Meshes.load(OBJ);
        model.partIds("Pump", "RailTop", "RailBottom", ROTOR);
        return model;
    }

    @Override
    public BlockStateModel.UnbakedRoot root(
            HFRWavefrontObject prepared, Block block, BlockState state) {
        return new Root(
                BlockModel.base(block), prepared, state.getValue(MultiblockCoreBlock.FACING));
    }

    public record Root(Identifier carrier, HFRWavefrontObject obj, Direction facing)
            implements BlockStateModel.UnbakedRoot {

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            resolver.markDependency(carrier);
        }

        @Override
        public BlockStateModel bake(BlockState state, ModelBaker baker) {
            ResolvedModel base = baker.getModel(carrier);
            TextureSlots slots = base.getTopTextureSlots();
            Material.Baked material =
                    BlockModel.slot(baker, base, slots, ObjUnbakedGeometry.SINGLE_SLOT);
            Material.Baked particle = base.resolveParticleMaterial(slots, baker);
            Matrix4f pose =
                    new Matrix4f()
                            .translation(0.5F, 0F, 0.5F)
                            .rotateY(Facing.yaw(facing, 90) * Mth.DEG_TO_RAD);
            BlockStateModel[] variants = new BlockStateModel[4];
            for (int mask = 0; mask < variants.length; mask++) {
                List<String> parts = new ArrayList<>(3);
                parts.add("Pump");
                if ((mask & 1) != 0) parts.add("RailTop");
                if ((mask & 2) != 0) parts.add("RailBottom");
                ObjUnbakedGeometry.Group group =
                        ObjUnbakedGeometry.Group.rawSmooth(
                                obj, parts.toArray(String[]::new), material, pose);
                QuadCollection quads =
                        ObjUnbakedGeometry.bakeGroups(
                                List.of(group), 0F, ObjUnbakedGeometry.RAW_OFFSET_Y, 0F);
                variants[mask] = new SingleVariant(new SimpleModelWrapper(quads, false, particle));
            }
            return new Baked(variants);
        }

        @Override
        public Object visualEqualityGroup(BlockState state) {
            return this;
        }
    }

    private static final class Baked implements BlockStateModel {

        private final BlockStateModel[] variants;

        private Baked(BlockStateModel[] variants) {
            this.variants = variants;
        }

        private static int mask(BlockAndTintGetter level, BlockPos pos) {
            return (level.getBlockState(pos.above()).isAir() ? 0 : 1)
                    | (level.getBlockState(pos.below()).isAir() ? 0 : 2);
        }

        @Override
        public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
            variants[2].collectParts(random, output);
        }

        @Override
        public void emitQuads(
                QuadEmitter emitter,
                BlockAndTintGetter level,
                BlockPos pos,
                BlockState state,
                RandomSource random,
                Predicate<@Nullable Direction> cullTest) {
            variants[mask(level, pos)].emitQuads(emitter, level, pos, state, random, cullTest);
        }

        @Override
        public Object createGeometryKey(
                BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
            return variants[mask(level, pos)].createGeometryKey(level, pos, state, random);
        }

        @Override
        public Material.Baked particleMaterial() {
            return variants[2].particleMaterial();
        }

        @Override
        public int materialFlags() {
            return variants[2].materialFlags();
        }
    }
}
