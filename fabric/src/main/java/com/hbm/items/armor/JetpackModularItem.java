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

import com.hbm.handler.ArmorModHandler;
import com.hbm.inventory.fluid.FluidStackNTM;
import com.hbm.inventory.fluid.NTMFluidProperties;
import com.hbm.items.ModDataComponents;
import com.hbm.items.armor.JetpackPartItem.Type;
import com.hbm.items.machine.FluidContainerItem;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class JetpackModularItem extends ArmorModItem implements FluidContainerItem {

    public JetpackModularItem(Properties properties) {
        super(properties, ArmorModHandler.PLATE_ONLY, false, true, false, false);
    }

    public static Loadout loadout(ItemInstance stack) {
        return stack.getOrDefault(ModDataComponents.JETPACK_LOADOUT.get(), Loadout.EMPTY);
    }

    private static void setLoadout(ItemStack stack, Loadout loadout) {
        if (loadout.equals(Loadout.EMPTY)) stack.remove(ModDataComponents.JETPACK_LOADOUT.get());
        else stack.set(ModDataComponents.JETPACK_LOADOUT.get(), loadout);
    }

    public static boolean isPartInstalled(ItemInstance stack, Type part) {
        return loadout(stack).has(part);
    }

    public static void togglePart(ItemStack stack, Type part, boolean enable) {
        Loadout next = loadout(stack).with(part, enable);
        setLoadout(stack, next.supports(next.mode) ? next : next.withMode(Mode.TILT_CONTROLS));
    }

    public static Mode cycleMode(ItemStack stack) {
        Loadout loadout = loadout(stack);
        int index = loadout.mode.ordinal();
        Mode next;
        do next = Mode.VALUES[++index % Mode.VALUES.length];
        while (!loadout.supports(next));
        setLoadout(stack, loadout.withMode(next));
        return next;
    }

    public static int getFuel(ItemInstance stack) {
        return (int)
                stack.getOrDefault(ModDataComponents.FLUID_CONTENT.get(), EMPTY_CONTENT).amount();
    }

    public static void setFuel(ItemStack stack, int fuel) {
        FluidStackNTM held =
                stack.getOrDefault(ModDataComponents.FLUID_CONTENT.get(), EMPTY_CONTENT);
        if (fuel <= 0) stack.remove(ModDataComponents.FLUID_CONTENT.get());
        else
            stack.set(
                    ModDataComponents.FLUID_CONTENT.get(),
                    new FluidStackNTM(held.type(), fuel, held.pressure()));
    }

    @Override
    public boolean canStore(Fluid type) {
        return false;
    }

    @Override
    public boolean machineFillable() {
        return true;
    }

    @Override
    public int capacity(ItemStack stack) {
        return loadout(stack).maxFuel();
    }

    @Override
    public FluidStackNTM getContent(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.FLUID_CONTENT.get(), EMPTY_CONTENT);
    }

    @Override
    public void setContent(ItemStack stack, @Nullable FluidStackNTM content) {
        if (content == null || content.type() == Fluids.EMPTY || content.amount() <= 0) {
            stack.remove(ModDataComponents.FLUID_CONTENT.get());
            return;
        }
        stack.set(
                ModDataComponents.FLUID_CONTENT.get(),
                new FluidStackNTM(
                        content.type(),
                        Math.min(content.amount(), capacity(stack)),
                        content.pressure()));
    }

    @Override
    public int fill(ItemStack stack, Fluid type, int amount, int pressure) {
        Type tank = loadout(stack).tank();
        if (tank == null || type != tank.tankType() || amount <= 0) return 0;
        FluidStackNTM held = getContent(stack);
        if (held.type() != Fluids.EMPTY && held.pressure() != pressure) return 0;
        int have = getFuel(stack);
        int accepted = Math.min(amount, capacity(stack) - have);
        if (accepted <= 0) return 0;
        setContent(stack, new FluidStackNTM(type, have + accepted, pressure));
        return accepted;
    }

    @Override
    public int drain(ItemStack stack, Fluid type, int amount, int pressure) {
        return 0;
    }

    @Override
    protected void addSpecificTooltip(ItemStack stack, Consumer<Component> adder) {
        Loadout loadout = loadout(stack);
        Type tank = loadout.tank();
        if (tank == null) return;
        adder.accept(
                Component.translatable(
                                "item.hbm.jetpack.fuel",
                                NTMFluidProperties.getDisplayName(tank.tankType()),
                                getFuel(stack),
                                loadout.maxFuel())
                        .withStyle(ChatFormatting.AQUA));
        adder.accept(Component.empty());
    }

    @Override
    protected boolean hasTooltipSpacer() {
        return false;
    }

    public record Loadout(int parts, Mode mode) {

        public static final Loadout EMPTY = new Loadout(0, Mode.TILT_CONTROLS);

        public static final Codec<Loadout> CODEC =
                RecordCodecBuilder.create(
                        i ->
                                i.group(
                                                Codec.intRange(0, (1 << Type.VALUES.length) - 1)
                                                        .fieldOf("parts")
                                                        .forGetter(Loadout::parts),
                                                Mode.CODEC.fieldOf("mode").forGetter(Loadout::mode))
                                        .apply(i, Loadout::new));

        public static final StreamCodec<ByteBuf, Loadout> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.VAR_INT,
                        Loadout::parts,
                        Mode.STREAM_CODEC,
                        Loadout::mode,
                        Loadout::new);

        public boolean has(Type part) {
            return (parts & 1 << part.ordinal()) != 0;
        }

        Loadout with(Type part, boolean installed) {
            return new Loadout(
                    installed ? parts | 1 << part.ordinal() : parts & ~(1 << part.ordinal()), mode);
        }

        Loadout withMode(Mode mode) {
            return new Loadout(parts, mode);
        }

        public @Nullable Type tank() {
            if (has(Type.TANK_JETFUEL)) return Type.TANK_JETFUEL;
            if (has(Type.TANK_KEROSENE)) return Type.TANK_KEROSENE;
            if (has(Type.TANK_COALGAS)) return Type.TANK_COALGAS;
            return null;
        }

        public @Nullable Type flightModel() {
            if (has(Type.STABILIZER)) return Type.STABILIZER;
            if (has(Type.WINGS)) return Type.WINGS;
            return null;
        }

        public @Nullable Type thruster() {
            if (has(Type.THRUSTER_LARGE)) return Type.THRUSTER_LARGE;
            if (has(Type.THRUSTERS)) return Type.THRUSTERS;
            return null;
        }

        public int maxFuel() {
            Type tank = tank();
            if (tank == null) return 0;
            return tank.tankSize + (has(Type.EXTENSION_TANKS) ? Type.EXTENSION_TANKS.tankSize : 0);
        }

        public double thrust() {
            Type thruster = thruster();
            Type tank = tank();
            return (thruster != null ? thruster.velocity : 0D)
                    * (tank != null ? tank.velocity : 0D);
        }

        public boolean supports(Mode mode) {
            return switch (mode) {
                case STABILIZER_HOVER, STABILIZER -> flightModel() == Type.STABILIZER;
                case POWERED_GLIDER, GLIDE -> flightModel() == Type.WINGS;
                case TILT_CONTROLS, TILT_HOVER -> true;
            };
        }
    }

    public enum Mode {
        TILT_CONTROLS {
            @Override
            public boolean burns(boolean hasFuel, boolean powered, boolean onGround) {
                return hasFuel && powered;
            }

            @Override
            public Vec3 motion(
                    Player player, Vec3 motion, boolean hasFuel, boolean powered, double thrust) {
                if (!hasFuel || !powered) return motion;
                return motion.add(heading(player, -player.getXRot()).scale(thrust));
            }
        },
        TILT_HOVER {
            @Override
            public boolean burns(boolean hasFuel, boolean powered, boolean onGround) {
                return hasFuel && !onGround;
            }

            @Override
            public Vec3 motion(
                    Player player, Vec3 motion, boolean hasFuel, boolean powered, double thrust) {
                if (!hasFuel || player.onGround()) return motion;
                Vec3 tilt = heading(player, Mth.clamp(-player.getXRot(), -10F, 10F));
                return hoverBrake(
                        player,
                        new Vec3(
                                motion.x + tilt.x * thrust,
                                powered ? motion.y + tilt.y * thrust : motion.y,
                                motion.z + tilt.z * thrust));
            }
        },
        STABILIZER_HOVER {
            @Override
            public boolean burns(boolean hasFuel, boolean powered, boolean onGround) {
                return hasFuel && !onGround;
            }

            @Override
            public Vec3 motion(
                    Player player, Vec3 motion, boolean hasFuel, boolean powered, double thrust) {
                if (!hasFuel || player.onGround()) return motion;
                return hoverBrake(player, powered ? motion.add(0D, thrust, 0D) : motion);
            }
        },
        STABILIZER {
            @Override
            public boolean burns(boolean hasFuel, boolean powered, boolean onGround) {
                return hasFuel && powered;
            }

            @Override
            public Vec3 motion(
                    Player player, Vec3 motion, boolean hasFuel, boolean powered, double thrust) {
                if (!hasFuel || !powered) return motion;
                return motion.add(0D, thrust, 0D);
            }
        },
        POWERED_GLIDER {
            @Override
            public boolean burns(boolean hasFuel, boolean powered, boolean onGround) {
                return hasFuel && powered;
            }

            @Override
            public Vec3 motion(
                    Player player, Vec3 motion, boolean hasFuel, boolean powered, double thrust) {
                if (!hasFuel || !powered) return glide(player, motion);
                return glide(
                        player, motion.add(heading(player, -player.getXRot() - 90F).scale(thrust)));
            }
        },
        GLIDE {
            @Override
            public boolean burns(boolean hasFuel, boolean powered, boolean onGround) {
                return false;
            }

            @Override
            public Vec3 motion(
                    Player player, Vec3 motion, boolean hasFuel, boolean powered, double thrust) {
                return glide(player, motion);
            }
        };

        public static final Mode[] VALUES = values();
        static final Codec<Mode> CODEC =
                Codec.intRange(0, VALUES.length - 1).xmap(i -> VALUES[i], Mode::ordinal);
        static final StreamCodec<ByteBuf, Mode> STREAM_CODEC =
                ByteBufCodecs.VAR_INT.map(i -> VALUES[i], Mode::ordinal);

        public abstract boolean burns(boolean hasFuel, boolean powered, boolean onGround);

        public abstract Vec3 motion(
                Player player, Vec3 motion, boolean hasFuel, boolean powered, double thrust);

        private static Vec3 heading(Player player, double tilt) {
            return rotate(0D, 1D, 0D, tilt, -player.getYRot() + 90D);
        }

        private static Vec3 rotate(double x, double y, double z, double zDegrees, double yDegrees) {
            double a = zDegrees / 180D * Math.PI;
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            double rx = x * cos + y * sin;
            double ry = y * cos - x * sin;
            double b = yDegrees / 180D * Math.PI;
            cos = Math.cos(b);
            sin = Math.sin(b);
            return new Vec3(rx * cos + z * sin, ry, z * cos - rx * sin);
        }

        private static Vec3 hoverBrake(Player player, Vec3 motion) {
            if (player.isShiftKeyDown() && motion.y >= -0.3D) return motion;
            double y =
                    motion.y < -1D
                            ? motion.y + 0.2D
                            : motion.y < -0.1D ? motion.y + 0.1D : motion.y < 0D ? 0D : motion.y;
            if (y != 0D) return new Vec3(motion.x, y, motion.z);
            Vec3 heading = rotate(-player.zza, 0D, player.xxa, 0D, -player.getYRot() + 90D);
            return new Vec3(motion.x + heading.x * 0.05D, y, motion.z + heading.z * 0.05D);
        }

        private static Vec3 glide(Player player, Vec3 motion) {
            Vec3 heading = heading(player, -player.getXRot() - 90F);
            double velocity = motion.length();
            double glide = Mth.clamp((velocity - 0.2D) / 2D, 0D, 1D);
            double speedLimit = Math.max(heading.y, 0D);
            return new Vec3(
                    (motion.x * (1D - glide) + heading.x * velocity * glide) / 0.95D,
                    (motion.y * (1D - glide) + heading.y * velocity * glide)
                            / (0.95D + speedLimit * 0.15D),
                    (motion.z * (1D - glide) + heading.z * velocity * glide) / 0.95D);
        }
    }
}
