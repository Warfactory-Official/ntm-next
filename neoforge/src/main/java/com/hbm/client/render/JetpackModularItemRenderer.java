/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-FileCopyrightText: HbmMods (The Bobcat)
 * SPDX-License-Identifier: LGPL-3.0-only
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 * Copyright (C) HbmMods (The Bobcat). All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License version 3 only,
 * as published by the Free Software Foundation.
 * This code is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public
 * License for more details.
 * 
 * You should have received a copy of the GNU Lesser General Public License
 * along with this code. If not, see <https://www.gnu.org/licenses/>.
 *
 * Under GPLv3 §7(c) and §7(e), these additional terms apply to LGPL-covered
 * material authored by movblock:
 *
 * - the license grants no rights to the name "NTM NEXT";
 * - a modified version must not be named NTM NEXT or presented as the
 *   official release, and must be marked as different from it.
 *
 * Accurately identifying a work as derived from NTM NEXT does not violate
 * these additional terms, provided it is clearly distinguished from the
 * official release and does not imply endorsement. Ports are encouraged to
 * acknowledge NTM NEXT as their upstream project and provide a link to it.
 */

package com.hbm.client.render;

import com.hbm.client.render.flywheel.ItemVisuals;
import com.hbm.client.render.flywheel.JetpackModularItemVisual;
import com.hbm.items.armor.JetpackModularItem.Loadout;
import com.hbm.items.armor.JetpackModularItem;
import com.hbm.items.armor.JetpackPartItem.Type;
import com.hbm.main.ResourceManager;
import com.hbm.render.loader.HFRWavefrontObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.engine_room.flywheel.api.visual.ItemStackVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import java.util.function.Consumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class JetpackModularItemRenderer
        implements SpecialModelRenderer<Loadout>, ItemVisuals.Factory<Loadout> {

    public static final HFRWavefrontObject MESH = ResourceManager.jetpack_universal;
    private static final int BASE = MESH.partId("Base");
    private static final int THRUSTERS = MESH.partId("Thrusters");
    private static final int THRUSTER_LARGE = MESH.partId("ThrusterLarge");
    private static final int TANK = MESH.partId("Tank");
    private static final int EXTENSION_TANKS = MESH.partId("ExtensionTanks");
    private static final int STABILIZER = MESH.partId("Stabilizer");
    private static final int WING_LEFT = MESH.partId("WingLeft");
    private static final int WING_RIGHT = MESH.partId("WingRight");
    private static final float WING_SPREAD = 12F;

    private final float[] bounds = bounds();

    @FunctionalInterface
    public interface PartSink {
        void accept(int group, Identifier texture, float x);
    }

    public static void visit(Loadout loadout, boolean inSlot, PartSink sink) {
        sink.accept(BASE, ResourceManager.jetpack_base, 0F);
        Type thruster = loadout.thruster();
        if (thruster == Type.THRUSTERS)
            sink.accept(THRUSTERS, ResourceManager.jetpack_thruster, 0F);
        if (thruster == Type.THRUSTER_LARGE)
            sink.accept(THRUSTER_LARGE, ResourceManager.jetpack_thruster_large, 0F);
        if (loadout.tank() != null) {
            sink.accept(TANK, ResourceManager.jetpack_tank, 0F);
            if (loadout.has(Type.EXTENSION_TANKS))
                sink.accept(EXTENSION_TANKS, ResourceManager.jetpack_tank, 0F);
        }
        Type flightModel = loadout.flightModel();
        if (flightModel == Type.STABILIZER)
            sink.accept(STABILIZER, ResourceManager.jetpack_stabilizer, 0F);
        if (flightModel == Type.WINGS) {
            float spread = inSlot ? WING_SPREAD : 0F;
            sink.accept(WING_LEFT, ResourceManager.jetpack_wings, -spread);
            sink.accept(WING_RIGHT, ResourceManager.jetpack_wings, spread);
        }
    }

    private static float[] bounds() {
        float[] box = MESH.getExtents().clone();
        for (int side = -1; side <= 1; side += 2) {
            float[] wing = MESH.boundsOfParts(side < 0 ? WING_LEFT : WING_RIGHT);
            box[0] = Math.min(box[0], wing[0] + side * WING_SPREAD);
            box[3] = Math.max(box[3], wing[3] + side * WING_SPREAD);
        }
        return box;
    }

    @Override
    public @Nullable Loadout extractArgument(ItemStack stack) {
        return null;
    }

    @Override
    public void submit(
            @Nullable Loadout loadout,
            PoseStack pose,
            SubmitNodeCollector collector,
            int light,
            int overlay,
            boolean hasFoil,
            int outlineColor) {
        if (loadout == null) return;
        visit(
                loadout,
                true,
                (group, texture, x) -> {
                    pose.pushPose();
                    pose.translate(x, 0F, 0F);
                    collector.submitCustomGeometry(
                            pose,
                            RenderTypes.entityCutoutCull(texture),
                            (p, buffer) -> MESH.renderPart(p, buffer, light, -1, group));
                    pose.popPose();
                });
    }

    @Override
    public ItemStackVisual createVisual(
            VisualizationContext ctx,
            @Nullable Loadout argument,
            ItemStack stack,
            ItemDisplayContext context,
            @Nullable ItemOwner owner) {
        return new JetpackModularItemVisual(ctx, argument);
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        for (int x = 0; x < 2; x++)
            for (int y = 0; y < 2; y++)
                for (int z = 0; z < 2; z++) {
                    output.accept(
                            new Vector3f(bounds[x * 3], bounds[y * 3 + 1], bounds[z * 3 + 2]));
                }
    }

    public record Unbaked(Identifier base) implements ItemModel.Unbaked {

        public static final MapCodec<Unbaked> MAP_CODEC =
                RecordCodecBuilder.mapCodec(
                        i ->
                                i.group(Identifier.CODEC.fieldOf("base").forGetter(Unbaked::base))
                                        .apply(i, Unbaked::new));

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            resolver.markDependency(base);
        }

        @Override
        public ItemModel bake(ItemModel.BakingContext context, Matrix4fc transformation) {
            return new DynamicSpecialWrapper<>(
                    new JetpackModularItemRenderer(),
                    (stack, display, owner) -> JetpackModularItem.loadout(stack),
                    false,
                    DynamicSpecialWrapper.properties(context, base),
                    transformation);
        }

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }
    }
}
