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

package com.hbm.entity.mob;

import com.hbm.api.entity.DamageResistanceProvider;
import com.hbm.client.effect.DetailEffects;
import com.hbm.items.weapon.sedna.factory.ConfettiUtil;
import com.hbm.lib.ModDamageTypes;
import com.hbm.lib.ModifiedDamageSource;
import com.hbm.sound.ModSounds;
import com.hbm.sound.WorldSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class MassEntity extends PathfinderMob implements Enemy, DamageResistanceProvider {

    private static final Protection PROTECTION = new Protection(10_000F, 5F);
    private static final int FRAGMENTS = 250;
    private static final int PATROL_RANGE = 50;
    private static final double SIGHT_RANGE = 150D;

    private @Nullable BlockPos home;
    private int moveTimer;
    private @Nullable Direction moveDir;

    private final Fragment @Nullable [] fragments;

    public MassEntity(EntityType<? extends MassEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        if (level.isClientSide()) {
            fragments = new Fragment[FRAGMENTS];
            for (int i = 0; i < FRAGMENTS; i++) {
                fragments[i] =
                        new Fragment(
                                FragmentType.VALUES[random.nextInt(FragmentType.VALUES.length)],
                                random);
            }
        } else {
            fragments = null;
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes();
    }

    public Fragment[] fragments() {
        return fragments;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected void checkFallDamage(double ya, boolean onGround, BlockState onState, BlockPos pos) {}

    @Override
    public boolean onClimbable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public void push(Entity entity) {
        if (isPassengerOfSameVehicle(entity)) return;
        double dx = entity.getX() - getX();
        double dz = entity.getZ() - getZ();
        double distance = Mth.absMax(dx, dz);
        if (distance < 0.01F) return;
        distance = Math.sqrt(distance);
        double strength = Math.min(1D / distance, 1D) * 0.05F / distance;
        if (!entity.isVehicle() && entity.isPushable())
            entity.push(dx * strength, 0D, dz * strength);
    }

    @Override
    protected void doPush(Entity entity) {
        push(entity);
        if (!(level() instanceof ServerLevel level)
                || !(entity instanceof LivingEntity living)
                || !living.isAlive()) {
            return;
        }
        living.hurtServer(
                level,
                ModifiedDamageSource.of(
                        level.damageSources().source(ModDamageTypes.BLENDER), true, 0D, 1_000F, 2F),
                1_000F);
        if (!living.isAlive()) ConfettiUtil.gib(living);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() instanceof Player) discard();
        return false;
    }

    @Override
    public void die(DamageSource source) {}

    @Override
    public Protection protectionAgainst(
            DamageSource source, float amount, float pierceThreshold, float pierceResistance) {
        return PROTECTION;
    }

    @Override
    public void onDamageTaken(DamageSource source, float amount) {}

    @Override
    public void travel(Vec3 input) {
        move(MoverType.SELF, getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(0.9D));
    }

    @Override
    public boolean hasLineOfSight(Entity target) {
        return target.level() == level()
                && level().clip(
                                        new ClipContext(
                                                getEyePosition(),
                                                target.getEyePosition(),
                                                ClipContext.Block.COLLIDER,
                                                ClipContext.Fluid.NONE,
                                                this))
                                .getType()
                        == HitResult.Type.MISS;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        LivingEntity target = getTarget();
        if (target != null
                && (distanceToSqr(target) > SIGHT_RANGE * SIGHT_RANGE
                        || !target.isAlive()
                        || target.isSpectator())) {
            setTarget(null);
        }
        if (tickCount % 20 != 0 || getTarget() != null) return;
        for (Player player :
                level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(SIGHT_RANGE))) {
            if (getSensing().hasLineOfSight(player)) {
                setTarget(player);
                return;
            }
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();

        if (level() instanceof ServerLevel level) {
            LivingEntity target = getTarget();
            if (target != null) chase(target);
            else patrol(level);

            if ((tickCount + getId()) % 100 == 0) {
                WorldSounds.play(
                        level,
                        null,
                        getX(),
                        getY(),
                        getZ(),
                        ModSounds.MASS_SCREAM.get(),
                        SoundSource.HOSTILE,
                        10F,
                        1F);
            }
            if (random.nextInt(2) == 0) {
                WorldSounds.play(
                        level,
                        null,
                        getX(),
                        getY(),
                        getZ(),
                        ModSounds.ASSEMBLER_STRIKE.get(),
                        SoundSource.BLOCKS,
                        1F,
                        0.5F + random.nextFloat() * 0.25F);
            }
            if (random.nextInt(20) == 0) {
                WorldSounds.play(
                        level,
                        null,
                        getX(),
                        getY(),
                        getZ(),
                        ModSounds.CRATE_BREAK.get(),
                        SoundSource.BLOCKS,
                        1F,
                        0.5F + random.nextFloat() * 0.25F);
            }
        } else {
            for (Fragment fragment : fragments()) fragment.tick();
            if (random.nextInt(40) == 0) {
                DetailEffects.sweat(
                        getId(),
                        Block.BLOCK_STATE_REGISTRY.getId(Blocks.REDSTONE_BLOCK.defaultBlockState()),
                        5);
            }
        }
    }

    private void chase(LivingEntity target) {
        Vec3 toward =
                new Vec3(target.getX() - getX(), target.getY() - getY(), target.getZ() - getZ());
        if (toward.length() > 1D) setDeltaMovement(toward.normalize().scale(0.25D));
    }

    private void patrol(ServerLevel level) {
        if (--moveTimer <= 0) {
            Direction turn = Direction.from3DDataValue(random.nextInt(6));
            if (moveDir == null || turn != moveDir.getOpposite()) {
                moveDir = turn;
                moveTimer = 100 + random.nextInt(200);
            }
            if (random.nextInt(3) == 0
                    && level.getHeight(
                                    Heightmap.Types.MOTION_BLOCKING,
                                    Mth.floor(getX()),
                                    Mth.floor(getZ()))
                            < getY() - 2) {
                moveDir = Direction.DOWN;
            }
        }

        if (home == null) home = BlockPos.containing(getX(), getY(), getZ());

        if (getY() > home.getY() + PATROL_RANGE) moveDir = Direction.DOWN;
        else if (getY() < home.getY() - PATROL_RANGE) moveDir = Direction.UP;
        else if (getX() > home.getX() + PATROL_RANGE) moveDir = Direction.WEST;
        else if (getX() < home.getX() - PATROL_RANGE) moveDir = Direction.EAST;
        else if (getZ() > home.getZ() + PATROL_RANGE) moveDir = Direction.NORTH;
        else if (getZ() < home.getZ() - PATROL_RANGE) moveDir = Direction.SOUTH;

        if (getY() < level.getMinY()) moveDir = Direction.UP;

        setDeltaMovement(
                moveDir.getStepX() * 0.2D, moveDir.getStepY() * 0.2D, moveDir.getStepZ() * 0.2D);

        if ((tickCount + getId()) % 10 != 0) return;
        int x = Mth.floor(getX());
        int y = Mth.floor(getY() + 1.5D);
        int z = Mth.floor(getZ());
        for (BlockPos pos : BlockPos.betweenClosed(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1)) {
            if (pos.getY() > level.getMinY()) level.destroyBlock(pos.immutable(), false, this);
        }
    }

    public static final class Fragment {
        private static final double SPEED = 0.05D;
        private static final double LIMIT = 1.25D;
        private static final double SPIN_KICK = 5D;
        private static final double SPIN_LIMIT = 15D;

        public final FragmentType type;
        private final RandomSource random;
        public double x, y, z, prevX, prevY, prevZ;
        private double targetX, targetY, targetZ;
        public double yaw, pitch, roll, prevYaw, prevPitch, prevRoll;
        private double yawSpeed, pitchSpeed, rollSpeed;

        Fragment(FragmentType type, RandomSource random) {
            this.type = type;
            this.random = random;
            double x = offset();
            double y = offset();
            double z = offset();
            if (random.nextInt(3) != 0) {
                if (random.nextInt(3) == 0) x = 1D;
                else if (random.nextBoolean()) y = 1D;
                else z = 1D;
                if (random.nextBoolean()) {
                    x = -x;
                    y = -y;
                    z = -z;
                }
            }
            this.x = prevX = targetX = x;
            this.y = prevY = targetY = y;
            this.z = prevZ = targetZ = z;
        }

        void tick() {
            prevX = x;
            prevY = y;
            prevZ = z;
            prevYaw = yaw;
            prevPitch = pitch;
            prevRoll = roll;

            if (Math.abs(x - targetX) < SPEED
                    && Math.abs(y - targetY) < SPEED
                    && Math.abs(z - targetZ) < SPEED) {
                if (random.nextInt(3) == 0) targetX = offset();
                else if (random.nextBoolean()) targetY = offset();
                else targetZ = offset();
            } else {
                x = step(x, targetX);
                y = step(y, targetY);
                z = step(z, targetZ);
            }

            if (random.nextInt(20) == 0) yawSpeed += random.nextGaussian() * SPIN_KICK;
            if (random.nextInt(20) == 0) pitchSpeed += random.nextGaussian() * SPIN_KICK;
            if (random.nextInt(20) == 0) rollSpeed += random.nextGaussian() * SPIN_KICK;
            yawSpeed = Mth.clamp(yawSpeed, -SPIN_LIMIT, SPIN_LIMIT);
            pitchSpeed = Mth.clamp(pitchSpeed, -SPIN_LIMIT, SPIN_LIMIT);
            rollSpeed = Mth.clamp(rollSpeed, -SPIN_LIMIT, SPIN_LIMIT);

            yaw += yawSpeed;
            pitch += pitchSpeed;
            roll += rollSpeed;
            double yawWrap = wrap(yaw);
            yaw += yawWrap;
            prevYaw += yawWrap;
            double pitchWrap = wrap(pitch);
            pitch += pitchWrap;
            prevPitch += pitchWrap;
            double rollWrap = wrap(roll);
            roll += rollWrap;
            prevRoll += rollWrap;
        }

        private double offset() {
            return random.nextDouble() * LIMIT * 2 - LIMIT;
        }

        private static double step(double from, double to) {
            if (Math.abs(from - to) < SPEED) return from;
            return from < to ? from + SPEED : from - SPEED;
        }

        private static double wrap(double angle) {
            return angle >= 360D ? -360D : angle < 0D ? 360D : 0D;
        }
    }

    public enum FragmentType {
        GEAR("Gear"),
        BEAM("Beam"),
        PANEL("Panel"),
        BAR("Bar"),
        ANGLE("Angle"),
        PIPE("Pipe"),
        DRILL("Drill");

        public static final FragmentType[] VALUES = values();

        public final String part;

        FragmentType(String part) {
            this.part = part;
        }
    }
}
