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

import com.hbm.inventory.fluid.NTMFluids;
import com.hbm.items.ModItems;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

public class JetpackPartItem extends Item {

    public final Type type;

    public JetpackPartItem(Properties properties, Type type) {
        super(properties);
        this.type = type;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack jetpack = ArmorSuitEffects.wornModularPack(player);
        if (jetpack.isEmpty() || JetpackModularItem.isPartInstalled(jetpack, type))
            return InteractionResult.PASS;
        JetpackModularItem.Loadout loadout = JetpackModularItem.loadout(jetpack);
        if (type == Type.EXTENSION_TANKS && loadout.tank() == null) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel)) return InteractionResult.SUCCESS;

        Type replaced;
        if (type.isTank()) {
            replaced = loadout.tank();
            JetpackModularItem.setFuel(jetpack, 0);
        } else if (type == Type.STABILIZER || type == Type.WINGS) {
            replaced = loadout.flightModel();
        } else if (type.velocity > 0D) {
            replaced = loadout.thruster();
        } else {
            replaced = null;
        }
        player.getItemInHand(hand).consume(1, player);
        if (replaced != null) {
            eject(player, replaced);
            JetpackModularItem.togglePart(jetpack, replaced, false);
        }
        JetpackModularItem.togglePart(jetpack, type, true);
        ArmorSuitEffects.storeWornPack(player, jetpack);
        return InteractionResult.SUCCESS;
    }

    private static void eject(Player player, Type part) {
        if (player.getAbilities().instabuild) return;
        player.getInventory()
                .placeItemBackInInventory(
                        ModItems.JETPACK_PART.stack(part), Prediction.SERVER_ONLY);
    }

    public enum Type {
        TANK_COALGAS(() -> NTMFluids.COALGAS, 1_000, 0.75F),
        TANK_KEROSENE(() -> NTMFluids.KEROSENE, 2_000, 1F),
        TANK_JETFUEL(() -> NTMFluids.KEROSENE_REFORM, 4000, 1.25F),
        EXTENSION_TANKS(6_000),
        THRUSTERS(0.1),
        THRUSTER_LARGE(0.3),
        STABILIZER,
        WINGS;

        public static final Type[] VALUES = values();

        private final @Nullable Supplier<Fluid> tankType;
        public final int tankSize;
        public final double velocity;

        Type() {
            this(null, 0, 0D);
        }

        Type(int tankSize) {
            this(null, tankSize, 0D);
        }

        Type(double velocity) {
            this(null, 0, velocity);
        }

        Type(@Nullable Supplier<Fluid> tankType, int tankSize, double velocity) {
            this.tankType = tankType;
            this.tankSize = tankSize;
            this.velocity = velocity;
        }

        public boolean isTank() {
            return tankType != null;
        }

        public Fluid tankType() {
            return tankType.get();
        }
    }
}
