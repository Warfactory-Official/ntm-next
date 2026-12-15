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

package com.hbm.blockentity.turret;

import com.hbm.blocks.ModBlockEntities;
import com.hbm.data.GunDamageData;
import com.hbm.handler.CasingEjector;
import com.hbm.inventory.container.TurretBaseMenu;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory9mm;
import com.hbm.sound.EntitySounds;
import com.hbm.sound.ModSounds;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class TurretSentryBlockEntity extends TurretBaseNTBlockEntity {

    private static final CasingEjector EJECTOR =
            new CasingEjector().setMotion(0.2, 0.2, 0).setAngleRange(0.01F, 0.01F);

    private static @Nullable List<BulletConfig> configs;

    public double barrelLeftPos;
    public double lastBarrelLeftPos;
    public double barrelRightPos;
    public double lastBarrelRightPos;

    protected boolean didJustShootLeft;
    protected boolean retractingLeft;
    protected boolean didJustShootRight;
    protected boolean retractingRight;

    protected boolean shotSide;

    public TurretSentryBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.TURRET_SENTRY.get(), pos, state);
    }

    protected TurretSentryBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public float getBaseDamage() {
        return GunDamageData.TURRET_BROWN_DAMAGE.get();
    }

    @Override
    protected boolean hasConnectorPlugs() {
        return false;
    }

    @Override
    protected @Nullable List<BulletConfig> getAmmoList() {
        if (configs == null) {
            configs =
                    List.of(
                            XFactory9mm.p9_sp,
                            XFactory9mm.p9_fmj,
                            XFactory9mm.p9_jhp,
                            XFactory9mm.p9_ap);
        }
        return configs;
    }

    @Override
    public Component getName() {
        return Component.translatable("container.turretSentry");
    }

    @Override
    public double getTurretDepression() {
        return 20D;
    }

    @Override
    public double getTurretElevation() {
        return 20D;
    }

    @Override
    public double getDetectorRange() {
        return 24D;
    }

    @Override
    public double getDetectorGrace() {
        return 2D;
    }

    @Override
    public long getMaxPower() {
        return 1_000;
    }

    @Override
    public long getConsumption() {
        return 5;
    }

    @Override
    public double getBarrelLength() {
        return 1.25D;
    }

    @Override
    public double getAcceptableInaccuracy() {
        return 15;
    }

    @Override
    public boolean hasThermalVision() {
        return false;
    }

    @Override
    public Vec3 getHorizontalOffset() {
        return new Vec3(0.5, 0, 0.5);
    }

    @Override
    public void tickClient() {
        lastBarrelLeftPos = barrelLeftPos;
        lastBarrelRightPos = barrelRightPos;

        float retractSpeed = 0.5F;
        float pushSpeed = 0.25F;

        if (retractingLeft) {
            barrelLeftPos += retractSpeed;
            if (barrelLeftPos >= 1) retractingLeft = false;
        } else {
            barrelLeftPos -= pushSpeed;
            if (barrelLeftPos < 0) barrelLeftPos = 0;
        }

        if (retractingRight) {
            barrelRightPos += retractSpeed;
            if (barrelRightPos >= 1) retractingRight = false;
        } else {
            barrelRightPos -= pushSpeed;
            if (barrelRightPos < 0) barrelRightPos = 0;
        }

        super.tickClient();
    }

    @Override
    public void updateFiringTick() {
        if (!beat(10)) return;
        BulletConfig round = getFirstConfigLoaded();
        if (round == null) return;
        fire(round, ModSounds.TURRET_SENTRY_FIRE.get(), 2.0F);

        Vec3 side = new Vec3(0.125 * (shotSide ? 1 : -1), 0, 0).yRot((float) -rotationYaw);
        muzzleFlash(barrelTip().add(side.x, 0, side.z), 1F, 1);

        if (shotSide) hbm$syncSet$TurretSentryBlockEntity$didJustShootLeft(true);
        else hbm$syncSet$TurretSentryBlockEntity$didJustShootRight(true);
        shotSide = !shotSide;
    }

    @Override
    protected Vec3 getCasingSpawnPos() {
        return getTurretPos().add(alongBarrel(0, 0.25, -0.125));
    }

    @Override
    protected @Nullable CasingEjector getEjector() {
        return EJECTOR;
    }

    @Override
    public boolean usesCasings() {
        return true;
    }

    @Override
    protected void seekNewTarget() {
        Entity lastTarget = target;
        super.seekNewTarget();

        if (lastTarget != target && target != null) {
            EntitySounds.play(
                    target,
                    target.getX(),
                    target.getY(),
                    target.getZ(),
                    ModSounds.TURRET_SENTRY_LOCKON.get(),
                    SoundSource.BLOCKS,
                    2.0F,
                    1.5F);
        }
    }

    @Override
    public AbstractContainerMenu createMenu(
            int containerId, Inventory playerInventory, Player player) {
        return new TurretBaseMenu(containerId, playerInventory, this);
    }

    @Override
    protected void afterSync() {
        super.afterSync();
        hbm$syncSet$TurretSentryBlockEntity$didJustShootLeft(false);
        hbm$syncSet$TurretSentryBlockEntity$didJustShootRight(false);
    }

    @Override
    public void afterSyncUnits(long units) {
        if ((units & (1L << 11)) != 0) retractingLeft = didJustShootLeft;
        if ((units & (1L << 12)) != 0) retractingRight = didJustShootRight;
    }

    @Override
    public void afterInitialSyncUnits() {
        retractingLeft = false;
        retractingRight = false;
    }

    @Override
    public long syncUnitMask() {
        return super.syncUnitMask() | 0x1800L;
    }

    @Override
    public void writeSyncUnit(int unit, ByteBuf output) {
        switch (unit) {
            case 11 -> output.writeBoolean(this.didJustShootLeft);
            case 12 -> output.writeBoolean(this.didJustShootRight);
            default -> super.writeSyncUnit(unit, output);
        }
    }

    @Override
    public void readSyncUnit(int unit, ByteBuf input) {
        switch (unit) {
            case 11 ->
                    this.hbm$syncSet$TurretSentryBlockEntity$didJustShootLeft(input.readBoolean());
            case 12 ->
                    this.hbm$syncSet$TurretSentryBlockEntity$didJustShootRight(input.readBoolean());
            default -> super.readSyncUnit(unit, input);
        }
    }

    public final void hbm$syncSet$TurretSentryBlockEntity$didJustShootLeft(boolean next) {
        if (this.didJustShootLeft != next) {
            this.didJustShootLeft = next;
            if ((1L << 11) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 11);
        }
    }

    public final void hbm$syncSet$TurretSentryBlockEntity$didJustShootRight(boolean next) {
        if (this.didJustShootRight != next) {
            this.didJustShootRight = next;
            if ((1L << 12) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 12);
        }
    }
}
