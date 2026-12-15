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

package com.hbm.items.armor;

import com.hbm.api.environment.Environment;
import com.hbm.api.environment.EnvironmentProvider;
import com.hbm.extprop.LivingHazards;
import com.hbm.extprop.PlayerState;
import com.hbm.handler.ArmorModHandler;
import com.hbm.handler.ArmorUtil;
import com.hbm.handler.threading.TargetPoint;
import com.hbm.items.ModDataComponents;
import com.hbm.items.ModItems;
import com.hbm.items.tool.GeigerCounterItem;
import com.hbm.lib.ModDamageTypes;
import com.hbm.packet.PacketWire;
import com.hbm.packet.layout.JetpackBjLayout;
import com.hbm.packet.layout.JetpackDnsLayout;
import com.hbm.packet.layout.JetpackRegularLayout;
import com.hbm.packet.layout.JetpackVectorLayout;
import com.hbm.platform.ServerEvents;
import com.hbm.sound.EntitySounds;
import com.hbm.sound.ModSounds;
import com.hbm.util.ContaminationUtil;
import com.hbm.util.RegistryUtil;
import com.hbm.util.TickPhase;
import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

public final class ArmorSuitEffects {
    private static final double HARD_LANDING_RANGE = 3D;
    private static final float HARD_LANDING_THRESHOLD = 10F;

    private ArmorSuitEffects() {}

    public static void init() {
        final Consumer<MinecraftServer> callback = ArmorSuitEffects::tick;
        ServerEvents.TICK_POST.add(callback);
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator()) {
                ((com.hbm.interfaces.injected.SuitGait) (player)).hbm$setGait(false, 0D);
                continue;
            }
            PlayerState props = PlayerState.getOrCreate(player);
            if (props.plinkCooldown > 0) props.plinkCooldown--;
            if (wearsAny(player, ModArmorItem.Suit.ASBESTOS)) player.clearFire();
            ItemStack no9 = player.getItemBySlot(EquipmentSlot.HEAD);
            if (no9.getItem() == ModItems.NO9.get()) {
                lamp(player, no9);
                int blackLung = LivingHazards.blackLung(player);
                if (blackLung > LivingHazards.BLACK_LUNG_LIMIT * .9D)
                    LivingHazards.setBlackLung(
                            player, (int) (LivingHazards.BLACK_LUNG_LIMIT * .9D));
                if (LivingHazards.blackLung(player) >= LivingHazards.BLACK_LUNG_LIMIT * .25D)
                    LivingHazards.setBlackLung(player, LivingHazards.blackLung(player) - 1);
            }

            ArmorFullSetBonus bonus = activeBonus(player);
            if (bonus != null) {
                applyEffects(player, bonus);
                if (bonus.drain() > 0 && !player.isCreative()) drain(player, bonus.drain());
            }
            applyStepHeight(player, bonus == null ? 0 : bonus.stepSize());

            handleGait(player, bonus);

            if (hasFullSet(player, ModArmorItem.Suit.DNS))
                applySprintSpeed(player, DNS_SPEED_ID, 0.25D);
            else removeSprintSpeed(player, DNS_SPEED_ID);
            Jetpack jetpack = jetpackKind(player);
            if (jetpack != null) jetpackServerTick(player, jetpack);
            modularJetpackServerTick(player, props);
            if (wingsKind(player) != null) wingsServerTick(player);
            euphemiumServerTick(player, props.fallCapped);

            bjBrownout(player);

            ArmorDash.tick(player, 0F, 0F);

            if (hasEnvsuitSwim(player)) {
                applySprintSpeed(player, ENVSUIT_SPEED_ID, 0.1D);
                envsuitServerTick(player);
            } else {
                removeSprintSpeed(player, ENVSUIT_SPEED_ID);
            }
        }
    }

    private static void applyEffects(ServerPlayer player, ArmorFullSetBonus bonus) {
        for (ArmorFullSetBonus.EffectBonus effect : bonus.effects()) {
            player.addEffect(
                    new MobEffectInstance(
                            effect.effect(),
                            SharedConstants.TICKS_PER_SECOND + 1,
                            effect.amplifier(),
                            true,
                            false));
        }
    }

    private static void handleGait(ServerPlayer player, @Nullable ArmorFullSetBonus bonus) {
        boolean onGround = player.onGround();

        if (bonus != null) {
            if (!((com.hbm.interfaces.injected.SuitGait) (player)).hbm$gaitOnGround() && onGround) {
                SoundEvent fall = bonus.fall();
                if (fall != null
                        && ((com.hbm.interfaces.injected.SuitGait) (player)).hbm$gaitFallDistance()
                                > 0.5D) {
                    EntitySounds.play(
                            player,
                            player.getX(),
                            player.getY(),
                            player.getZ(),
                            fall,
                            SoundSource.PLAYERS,
                            0.5F,
                            1.0F);
                }
                if (bonus.hardLanding()
                        && ((com.hbm.interfaces.injected.SuitGait) (player)).hbm$gaitFallDistance()
                                > HARD_LANDING_THRESHOLD) hardLanding(player);
            }

            if (bonus.geigerSound()) geigerClick(player);
        }

        ((com.hbm.interfaces.injected.SuitGait) (player))
                .hbm$setGait(onGround, player.fallDistance);
    }

    public static void stepTick(Player player) {
        if ((player.level().isClientSide() && !player.isLocalPlayer()) || !player.onGround())
            return;
        ArmorFullSetBonus bonus = activeBonus(player);
        SoundEvent step = bonus == null ? null : bonus.step();
        if (step == null) return;

        float seen = ((com.hbm.interfaces.injected.SuitStepTimer) (player)).hbm$suitStepSeen();
        if (seen == 0F) seen = player.nextStep;
        BlockPos below = BlockPos.containing(player.getX(), player.getY() - 0.2D, player.getZ());
        if (!player.level().getBlockState(below).isAir() && seen <= player.moveDist) {
            player.playSound(step, 0.25F, 1.0F);
        }
        ((com.hbm.interfaces.injected.SuitStepTimer) (player)).hbm$setSuitStepSeen(player.nextStep);
    }

    public static void jumped(Player player) {
        ArmorFullSetBonus bonus = activeBonus(player);
        SoundEvent jump = bonus == null ? null : bonus.jump();
        if (jump != null) player.playSound(jump, 0.5F, 1.0F);
    }

    private static void geigerClick(ServerPlayer player) {
        if (!TickPhase.every(player, 5)) return;
        if (player.getInventory()
                .contains(
                        s -> s.is(ModItems.GEIGER_COUNTER.get()) || s.is(ModItems.DOSIMETER.get())))
            return;

        double rads = ContaminationUtil.getNoNeutronPlayerRads(player);
        int idx = GeigerCounterItem.pickGeiger(rads, player.level().getRandom());
        if (idx > 0) {
            EntitySounds.play(
                    player,
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    ModSounds.GEIGER[idx - 1].get(),
                    SoundSource.PLAYERS,
                    1.0F,
                    1.0F);
        }
    }

    private static void hardLanding(ServerPlayer player) {
        ServerLevel level = player.level();
        DamageSource source = level.damageSources().source(ModDamageTypes.SHOCKWAVE, player);

        for (Entity e :
                level.getEntities(
                        player,
                        player.getBoundingBox().inflate(HARD_LANDING_RANGE, 0D, HARD_LANDING_RANGE),
                        e -> !e.isSpectator() && !(e instanceof ItemEntity))) {
            double dx = player.getX() - e.getX();
            double dz = player.getZ() - e.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist >= HARD_LANDING_RANGE) continue;

            double intensity = HARD_LANDING_RANGE - dist;
            e.setDeltaMovement(
                    e.getDeltaMovement()
                            .add(dx * intensity * -2D, 0.1D * intensity, dz * intensity * -2D));
            e.hurtServer(level, source, (float) (intensity * 10D));
        }
    }

    @Nullable
    private static ArmorFullSetBonus activeBonus(Player player) {
        if (!(player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ModArmorItem plate))
            return null;
        return hasFullSet(player, plate.suit()) ? ArmorFullSetBonus.get(plate.suit()) : null;
    }

    private static void lamp(ServerPlayer player, ItemStack helmet) {
        boolean on = PlayerState.getOrCreate(player).enableHUD;
        if (on == helmet.getOrDefault(ModDataComponents.NO9_LAMP.get(), false)) return;
        EntitySounds.play(
                player,
                player.getX(),
                player.getY(),
                player.getZ(),
                on ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.FIRE_EXTINGUISH,
                SoundSource.PLAYERS,
                on ? 1F : .5F,
                on ? 1.5F : 2F);
        helmet.set(ModDataComponents.NO9_LAMP.get(), on);
    }

    public static boolean hasFullSet(LivingEntity entity, ModArmorItem.Suit suit) {
        return hasFullSet(entity, suit, true);
    }

    public static boolean hasFullSet(
            LivingEntity entity, ModArmorItem.Suit suit, boolean requireCharge) {
        if (!(entity.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ModArmorItem plate)
                || plate.suit() != suit) return false;
        ArmorFullSetBonus bonus = ArmorFullSetBonus.get(suit);
        boolean noHelmet = bonus != null && bonus.noHelmet();
        for (EquipmentSlot slot : ArmorUtil.ARMOR_SLOTS) {
            if (noHelmet && slot == EquipmentSlot.HEAD) continue;
            ItemStack stack = entity.getItemBySlot(slot);
            if (!(stack.getItem() instanceof ModArmorItem item)
                    || !item.suit().sharesMaterial(suit)) return false;
            if (requireCharge && !item.isEnabled(stack)) return false;
        }
        return true;
    }

    public static boolean spendsRound(@Nullable Container inventory) {
        if (!(inventory instanceof Inventory owned)) return true;
        Player owner = owned.player;
        if (!hasFullSet(owner, ModArmorItem.Suit.TRENCHMASTER, false)
                && ArmorModHandler.modItem(
                                owner.getItemBySlot(EquipmentSlot.HEAD),
                                ArmorModHandler.HELMET_ONLY)
                        != ModItems.CARD_AOS.get()) return true;
        return owner.getRandom().nextInt(3) < 2;
    }

    public static boolean wearsAny(LivingEntity entity, ModArmorItem.Suit suit) {
        for (EquipmentSlot slot : ArmorUtil.ARMOR_SLOTS) {
            if (entity.getItemBySlot(slot).getItem() instanceof ModArmorItem item
                    && item.suit() == suit) return true;
        }
        return false;
    }

    private static void drain(ServerPlayer player, long amount) {
        boolean fuelTick = TickPhase.every(player, 10);
        for (EquipmentSlot slot : ArmorUtil.ARMOR_SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.getItem() instanceof FueledModArmorItem fueled) {
                if (fuelTick) fueled.setFill(stack, fueled.getFill(stack) - (int) amount);
            } else if (stack.getItem() instanceof ModArmorItem armor) {
                armor.setCharge(stack, armor.getCharge(stack) - amount);
            }
        }
    }

    private static final Identifier DNS_SPEED_ID = RegistryUtil.id("dns_speed");
    private static final Identifier ENVSUIT_SPEED_ID = RegistryUtil.id("envsuit_speed");
    private static final Identifier STEP_HEIGHT_ID = RegistryUtil.id("suit_step_height");

    private static void applySprintSpeed(ServerPlayer player, Identifier id, double amount) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        boolean present = speed.getModifier(id) != null;
        if (player.isSprinting()) {
            if (!present)
                speed.addTransientModifier(new AttributeModifier(id, amount, Operation.ADD_VALUE));
        } else if (present) {
            speed.removeModifier(id);
        }
    }

    private static void removeSprintSpeed(ServerPlayer player, Identifier id) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(id) != null) speed.removeModifier(id);
    }

    private static void applyStepHeight(ServerPlayer player, int stepSize) {
        AttributeInstance step = player.getAttribute(Attributes.STEP_HEIGHT);
        if (step == null) return;
        AttributeModifier present = step.getModifier(STEP_HEIGHT_ID);
        if (stepSize <= 0) {
            if (present != null) step.removeModifier(STEP_HEIGHT_ID);
            return;
        }
        double amount = stepSize - step.getBaseValue();
        if (present != null && present.amount() == amount) return;
        if (present != null) step.removeModifier(STEP_HEIGHT_ID);
        step.addTransientModifier(
                new AttributeModifier(STEP_HEIGHT_ID, amount, Operation.ADD_VALUE));
    }

    public static @Nullable Jetpack jetpackKind(Player player) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.is(ModItems.DNS_PLATE.get()) && hasFullSet(player, ModArmorItem.Suit.DNS))
            return Jetpack.DNS;
        if (chest.is(ModItems.BJ_PLATE_JETPACK.get()) && hasFullSet(player, ModArmorItem.Suit.BJ))
            return Jetpack.BJ;
        ItemStack pack = wornPack(player);
        return pack.getItem() instanceof JetpackItem jetpack && jetpack.getFuel(pack) > 0
                ? jetpack.kind
                : null;
    }

    public static ItemStack wornPack(Player player) {
        return wornPlateMod(player, JetpackItem.class);
    }

    public static ItemStack wornModularPack(Player player) {
        return wornPlateMod(player, JetpackModularItem.class);
    }

    public static WingsItem.@Nullable Kind wingsKind(Player player) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.getItem() instanceof WingsItem wings) return wings.kind;
        return ArmorModHandler.modItem(chest, ArmorModHandler.PLATE_ONLY) instanceof WingsItem wings
                ? wings.kind
                : null;
    }

    private static ItemStack wornPlateMod(Player player, Class<? extends ArmorModItem> type) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (type.isInstance(chest.getItem())) return chest;
        return type.isInstance(ArmorModHandler.modItem(chest, ArmorModHandler.PLATE_ONLY))
                ? ArmorModHandler.pryMod(chest, ArmorModHandler.PLATE_ONLY)
                : ItemStack.EMPTY;
    }

    public static void storeWornPack(Player player, ItemStack pack) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest != pack) ArmorModHandler.applyMod(chest, pack);
    }

    public enum Jetpack {
        DNS(0.6D, 0.2D, 0D, 0D, 0, 0, 0F),
        BJ(0.4D, 0.1D, 0D, 0D, 0, 0, 0F),
        FLY(0.4D, 0.1D, 0D, 0D, 5, 5, 1.5F),
        VECTOR(0.4D, 0.1D, 0.1D, 2D, 3, 3, 1.5F),
        BOOST(0.6D, 0.1D, 0.25D, 5D, 1, 1, 1.0F),
        BRAKE(0.4D, 0.1D, 0D, 0D, 5, 10, 1.5F);

        public final double ceiling;
        public final double thrust;
        public final double lookThrust;
        public final double speedCap;
        public final int burnRate;
        public final int hoverBurnRate;
        public final float pitch;

        Jetpack(
                double ceiling,
                double thrust,
                double lookThrust,
                double speedCap,
                int burnRate,
                int hoverBurnRate,
                float pitch) {
            this.ceiling = ceiling;
            this.thrust = thrust;
            this.lookThrust = lookThrust;
            this.speedCap = speedCap;
            this.burnRate = burnRate;
            this.hoverBurnRate = hoverBurnRate;
            this.pitch = pitch;
        }

        public boolean isMod() {
            return burnRate > 0;
        }

        public float lift(float gravity) {
            return switch (this) {
                case FLY, BRAKE -> Math.max(gravity / EnvironmentProvider.STANDARD_GRAVITY, 1);
                case VECTOR, BOOST -> Math.min(gravity / EnvironmentProvider.STANDARD_GRAVITY, 1);
                case DNS, BJ -> 1F;
            };
        }
    }

    public static boolean hasEnvsuitSwim(Player player) {
        return player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.ENVSUIT_PLATE.get())
                && hasFullSet(player, ModArmorItem.Suit.ENVSUIT);
    }

    public static boolean heldAloft(ServerPlayer player) {
        Jetpack kind = jetpackKind(player);
        if (kind == Jetpack.DNS || kind == Jetpack.BJ || kind == Jetpack.BRAKE) return true;
        if (kind != null && thrusting(player, kind)) return true;
        if (!wornModularPack(player).isEmpty()
                && modularJetpackFlies(player, PlayerState.getOrCreate(player))) return true;
        return wingsKind(player) != null && !player.onGround();
    }

    private static boolean thrusting(ServerPlayer player, Jetpack kind) {
        return PlayerState.getOrCreate(player).jetpackActive()
                && !(kind == Jetpack.BRAKE && player.isShiftKeyDown());
    }

    private static boolean gliding(
            ServerPlayer player, Jetpack kind, PlayerState props, boolean thrusting) {
        return (kind == Jetpack.DNS || kind == Jetpack.BRAKE)
                && !thrusting
                && (!player.isShiftKeyDown() || kind == Jetpack.BRAKE && props.jetpackActive())
                && !player.onGround()
                && props.enableBackpack
                && (!player.isFallFlying() || props.jetpackActive())
                && (kind != Jetpack.BRAKE || Environment.gravity(player) > 0F);
    }

    private static void jetpackServerTick(ServerPlayer player, Jetpack kind) {
        PlayerState props = PlayerState.getOrCreate(player);
        boolean thrusting = thrusting(player, kind);
        boolean gliding = gliding(player, kind, props, thrusting);

        if (thrusting || gliding) {
            var plume =
                    switch (kind) {
                        case DNS -> JetpackDnsLayout.encode(player.getId());
                        case BJ -> JetpackBjLayout.encode(player.getId());
                        case FLY, BRAKE -> JetpackRegularLayout.encode(player.getId());
                        case VECTOR, BOOST -> JetpackVectorLayout.encode(player.getId());
                    };
            PacketWire.sendToAllAround(
                    plume,
                    new TargetPoint(
                            player.level(), player.getX(), player.getY(), player.getZ(), 100D));
        }

        if (!thrusting && !gliding) return;

        if (kind.lookThrust == 0D
                || player.getLookAngle().y > 0D
                        && player.getDeltaMovement().length() < kind.speedCap)
            player.fallDistance = 0;
        if (kind.isMod()) {
            ItemStack pack = wornPack(player);
            if (pack.getItem() instanceof JetpackItem jetpack) {
                jetpack.burn(
                        pack, player.tickCount, thrusting ? kind.burnRate : kind.hoverBurnRate);
                storeWornPack(player, pack);
            }
            EntitySounds.play(
                    player,
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    ModSounds.FLAMETHROWER_SHOOT.get(),
                    SoundSource.PLAYERS,
                    0.25F,
                    kind.pitch);
            return;
        }
        EntitySounds.play(
                player,
                player.getX(),
                player.getY(),
                player.getZ(),
                ModSounds.JETPACK_THRUST.get(),
                SoundSource.PLAYERS,
                0.125F,
                1.5F);
    }

    public static boolean modularJetpackFlies(Player player, PlayerState props) {
        return !player.isPassenger()
                && props.enableBackpack
                && (!player.isFallFlying() || props.jetpackActive());
    }

    private static void modularJetpackServerTick(ServerPlayer player, PlayerState props) {
        ItemStack pack = wornModularPack(player);
        if (pack.isEmpty() || !modularJetpackFlies(player, props)) return;
        int fuel = JetpackModularItem.getFuel(pack);
        if (fuel > 0
                && JetpackModularItem.loadout(pack)
                        .mode()
                        .burns(true, props.jetpackActive(), player.onGround())) {
            JetpackModularItem.setFuel(pack, fuel - 1);
            storeWornPack(player, pack);
        }
        if (player.getDeltaMovement().y > -0.2D) player.fallDistance = 0;
    }

    private static void wingsServerTick(ServerPlayer player) {
        if (!player.onGround()
                && (!player.isFallFlying()
                        || wingsKind(player) == WingsItem.Kind.MURK
                                && PlayerState.getOrCreate(player).jetpackActive())) {
            player.fallDistance = 0;
        }
    }

    private static void euphemiumServerTick(ServerPlayer player, boolean capped) {
        if (capped && !player.isFallFlying() && hasFullSet(player, ModArmorItem.Suit.EUPHEMIUM))
            player.fallDistance = 0;
    }

    private static void bjBrownout(ServerPlayer player) {
        if (!hasFullSet(player, ModArmorItem.Suit.BJ, false)) return;
        if (hasFullSet(player, ModArmorItem.Suit.BJ)) return;

        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        player.getInventory().placeItemBackInInventory(helmet, Prediction.SERVER_ONLY);

        player.hurtServer(
                player.level(), player.level().damageSources().source(ModDamageTypes.LUNAR), 1000F);
    }

    private static void envsuitServerTick(ServerPlayer player) {
        if (player.isInWater()) {
            player.setAirSupply(300);
            player.addEffect(
                    new MobEffectInstance(
                            MobEffects.NIGHT_VISION,
                            15 * SharedConstants.TICKS_PER_SECOND,
                            0,
                            true,
                            false));
        } else {
            player.removeEffect(MobEffects.NIGHT_VISION);
        }
    }
}
