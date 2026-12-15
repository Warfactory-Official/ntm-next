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

import com.hbm.advancement.HbmCriteria;
import com.hbm.api.entity.PlayerRespawns;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.hazard.HazardSystem;
import com.hbm.interfaces.injected.BulkPasteOwner;
import com.hbm.interfaces.injected.HazardCarrier;
import com.hbm.interfaces.injected.SuitGait;
import com.hbm.interfaces.injected.SyncRecipient;
import com.hbm.inventory.InventoryChanges;
import com.hbm.items.armor.ArmorSuitEffects;
import com.hbm.packet.ChunkTrackerIndex;
import com.hbm.packet.OutboundBatch;
import com.hbm.packet.action.ServerActions;
import com.hbm.world.bulk.BulkPasteSessions;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class MixinServerPlayer
        implements SuitGait, BulkPasteOwner, HazardCarrier, SyncRecipient {

    @Unique private boolean hbm$gaitOnGround;
    @Unique private double hbm$gaitFallDistance;
    @Unique private @Nullable Long2ObjectOpenHashMap<BulkPasteSessions.Session> hbm$bulkPastes;
    @Unique private HazardSystem.@Nullable PlayerHazardData hbm$hazardData;
    @Unique private ChunkTrackerIndex.@Nullable Sent hbm$syncSent;
    @Unique private @Nullable OutboundBatch hbm$syncBatch;
    @Unique private ServerActions.@Nullable SentDiagnostics hbm$rbmkDiagnostics;

    @Override
    public boolean hbm$gaitOnGround() {
        return hbm$gaitOnGround;
    }

    @Override
    public double hbm$gaitFallDistance() {
        return hbm$gaitFallDistance;
    }

    @Override
    public void hbm$setGait(boolean onGround, double fallDistance) {
        hbm$gaitOnGround = onGround;
        hbm$gaitFallDistance = fallDistance;
    }

    @Override
    public @Nullable Long2ObjectOpenHashMap<BulkPasteSessions.Session> hbm$bulkPastes() {
        return hbm$bulkPastes;
    }

    @Override
    public void hbm$setBulkPastes(
            @Nullable Long2ObjectOpenHashMap<BulkPasteSessions.Session> sessions) {
        hbm$bulkPastes = sessions;
    }

    @Override
    public HazardSystem.@Nullable PlayerHazardData hbm$hazardData() {
        return hbm$hazardData;
    }

    @Override
    public void hbm$setHazardData(HazardSystem.PlayerHazardData data) {
        hbm$hazardData = data;
    }

    @Override
    public ChunkTrackerIndex.@Nullable Sent hbm$syncSent() {
        return hbm$syncSent;
    }

    @Override
    public void hbm$setSyncSent(ChunkTrackerIndex.@Nullable Sent sent) {
        hbm$syncSent = sent;
    }

    @Override
    public @Nullable OutboundBatch hbm$syncBatch() {
        return hbm$syncBatch;
    }

    @Override
    public void hbm$setSyncBatch(@Nullable OutboundBatch batch) {
        hbm$syncBatch = batch;
    }

    @Override
    public ServerActions.@Nullable SentDiagnostics hbm$rbmkDiagnostics() {
        return hbm$rbmkDiagnostics;
    }

    @Override
    public void hbm$setRbmkDiagnostics(ServerActions.SentDiagnostics sent) {
        hbm$rbmkDiagnostics = sent;
    }

    @Inject(method = "restoreFrom", at = @At("HEAD"))
    private void hbm$replacePlayer(ServerPlayer oldPlayer, boolean restoreAll, CallbackInfo ci) {
        HazardSystem.replaced(oldPlayer, (ServerPlayer) (Object) this);
        ChunkTrackerIndex.forget(oldPlayer, oldPlayer.level());
    }

    @Inject(method = "setKnownMovement", at = @At("TAIL"))
    private void hbm$trackArmorFlightMovement(Vec3 movement, CallbackInfo ci) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (player.isPassenger() || ((Entity) player).syncVelocity || player.needsSync) return;
        if (ArmorSuitEffects.jetpackKind(player) != null
                || ArmorSuitEffects.wingsKind(player) != null
                || !ArmorSuitEffects.wornModularPack(player).isEmpty())
            player.setDeltaMovement(movement);
    }

    @Inject(method = "initMenu", at = @At("TAIL"))
    private void hbm$watchMenuForHazards(AbstractContainerMenu container, CallbackInfo ci) {
        container.hbm$fuseOwner((ServerPlayer) (Object) this);
        InventoryChanges.bindMenu(container, (ServerPlayer) (Object) this);
        container.addSlotListener(new InventoryChanges.MenuWatcher((ServerPlayer) (Object) this));
    }

    @WrapOperation(
            method = "doCloseContainer",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/inventory/AbstractContainerMenu;removed(Lnet/minecraft/world/entity/player/Player;)V"))
    private void hbm$retireDeclaredMenu(
            AbstractContainerMenu menu, Player player, Operation<Void> original) {
        try {
            original.call(menu, player);
        } finally {
            InventoryChanges.unbindMenu(menu);
        }
    }

    @Inject(method = "openHorseInventory", at = @At("HEAD"))
    private void hbm$bindHorseInventory(AbstractHorse horse, Container inventory, CallbackInfo ci) {
        if (inventory instanceof SimpleContainer simple) simple.hbm$fuseOwner(horse);
    }

    @Inject(method = "onItemPickup", at = @At("HEAD"))
    private void hbm$itemPickedUp(ItemEntity entity, CallbackInfo ci) {
        HbmCriteria.itemPickedUp((ServerPlayer) (Object) this, entity.getItem());
    }

    @WrapOperation(
            method = "checkFallDamage",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/server/level/ServerLevel;sendParticles"
                                            + "(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"))
    private int hbm$fallBurstFollowsTheMachine(
            ServerLevel level,
            ParticleOptions particle,
            double x,
            double y,
            double z,
            int count,
            double xDist,
            double yDist,
            double zDist,
            double speed,
            Operation<Integer> original,
            @Local(argsOnly = true, name = "pos") BlockPos pos,
            @Local(argsOnly = true, name = "onState") BlockState onState) {
        ParticleOptions owned = MultiblockSurface.particleOptions(level, pos, onState, particle);
        return owned == null
                ? 0
                : original.call(level, owned, x, y, z, count, xDist, yDist, zDist, speed);
    }

    @Inject(method = "findRespawnPositionAndUseSpawnBlock", at = @At("HEAD"), cancellable = true)
    private void hbm$respawnRules(
            boolean consumeSpawnBlock,
            TeleportTransition.PostTeleportTransition then,
            CallbackInfoReturnable<TeleportTransition> cir) {
        TeleportTransition transition = PlayerRespawns.respawn((ServerPlayer) (Object) this, then);
        if (transition != null) cir.setReturnValue(transition);
    }
}
