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

package com.hbm.mixin;

import com.hbm.api.fluidmk2.FluidPassthrough;
import com.hbm.blockentity.GraphResident;
import com.hbm.capability.ForeignBridges;
import com.hbm.handler.UnstableFuses;
import com.hbm.interfaces.injected.BulkParticipant;
import com.hbm.interfaces.injected.ForeignBridgeHost;
import com.hbm.interfaces.injected.TransitionHost;
import com.hbm.inventory.BlockItemContents;
import com.hbm.inventory.InventoryChanges;
import com.hbm.items.ModDataComponents;
import com.hbm.world.bulk.BulkRegistry;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
public abstract class MixinBlockEntity implements ForeignBridgeHost, BulkParticipant {
    @Unique private int hbm$bulkKind;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void hbm$bindBulk(CallbackInfo ignored) {
        hbm$bulkKind = BulkRegistry.bind(getClass());
    }

    @Override
    public int hbm$bulkKind() {
        return hbm$bulkKind;
    }

    @Unique public Object hbm$inventorySources;
    @Unique private @Nullable ForeignBridges hbm$bridges;

    @Override
    public ForeignBridges hbm$bridges() {
        ForeignBridges bridges = hbm$bridges;
        if (bridges == null) hbm$bridges = bridges = new ForeignBridges();
        return bridges;
    }

    @Override
    public void hbm$sever() {
        ForeignBridges bridges = hbm$bridges;
        if (bridges != null) bridges.sever();
    }

    @Override
    public void hbm$rearm() {
        ForeignBridges bridges = hbm$bridges;
        if (bridges != null) bridges.rearm((BlockEntity) (Object) this);
    }

    @Inject(method = "collectImplicitComponents", at = @At("TAIL"))
    private void hbm$collectPackedInventory(DataComponentMap.Builder components, CallbackInfo ci) {
        BlockItemContents contents = BlockItemContents.capture((BlockEntity) (Object) this);
        if (contents != null) components.set(ModDataComponents.BLOCK_INVENTORY.get(), contents);
    }

    @Inject(method = "removeComponentsFromTag", at = @At("TAIL"))
    private void hbm$stripPackedInventory(ValueOutput output, CallbackInfo ci) {
        BlockItemContents.strip((BlockEntity) (Object) this, output);
    }

    @Inject(method = "applyImplicitComponents", at = @At("TAIL"))
    private void hbm$restorePackedInventory(DataComponentGetter components, CallbackInfo ci) {
        BlockItemContents.apply((BlockEntity) (Object) this, components);
    }

    @WrapMethod(method = {"loadWithComponents", "loadCustomOnly"})
    private void hbm$restoreFluidPassthrough(ValueInput input, Operation<Void> original) {
        BlockEntity self = (BlockEntity) (Object) this;
        FluidPassthrough.Snapshot previous = FluidPassthrough.beforeChange(self);
        original.call(input);
        FluidPassthrough.afterChange(self, previous);
    }

    @WrapMethod(method = "applyComponents")
    private void hbm$applyFluidPassthroughComponents(
            DataComponentMap prototype, DataComponentPatch patch, Operation<Void> original) {
        BlockEntity self = (BlockEntity) (Object) this;
        FluidPassthrough.Snapshot previous = FluidPassthrough.beforeChange(self);
        original.call(prototype, patch);
        FluidPassthrough.afterChange(self, previous);
    }

    @Inject(method = "preRemoveSideEffects", at = @At("HEAD"))
    private void hbm$detachFluidPassthrough(BlockPos pos, BlockState state, CallbackInfo ci) {
        FluidPassthrough.detach((BlockEntity) (Object) this, state, null);
    }

    @Inject(method = "setRemoved", at = @At("TAIL"))
    private void hbm$retire(CallbackInfo ci) {
        hbm$sever();
        BlockEntity self = (BlockEntity) (Object) this;
        FluidPassthrough.withdraw(self);
        if (!(self.getLevel() instanceof ServerLevel level)) {
            if (self.getLevel() instanceof TransitionHost client)
                client.hbm$transitions().gone(self, true);
            return;
        }
        ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                .hbm$transitions()
                .gone(self, true);
        self.getBlockState().getBlock().hbm$blockEntityRemoved(level, self);
        if (self instanceof GraphResident)
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$endpoints()
                    .withdrawSelf(self.getBlockPos());
    }

    @Inject(
            method =
                    "setChanged(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
            at = @At("TAIL"))
    private static void hbm$storageChanged(
            Level world, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level)) return;
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return;
        BlockEntity self = chunk.getBlockEntities().get(pos);
        if (self == null) return;
        if (UnstableFuses.isStorageOwner(self)) InventoryChanges.blockChanged(self);
    }
}
