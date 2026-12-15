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

package com.hbm.items.weapon.sedna;

import com.hbm.extprop.PlayerState;
import com.hbm.handler.Identity;
import com.hbm.items.ModDataComponents;
import com.hbm.items.ModItems;
import com.hbm.items.variant.SecretPartType;
import com.hbm.items.weapon.sedna.GunBaseNTItem.WeaponQuality;
import com.hbm.sound.ModSounds;
import com.hbm.sound.WorldSounds;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class CorruptedWeapons {

    public static final int GLOBS_FOR_GRANT = 10;

    private CorruptedWeapons() {}

    public static boolean isDormant(ItemStack stack) {
        return stack.getItem() instanceof GunBaseNTItem gun
                && gun.quality == WeaponQuality.CORRUPTED
                && !stack.has(ModDataComponents.GLOB_BOUND.get());
    }

    public static ItemStack grantedGun() {
        int id = Identity.VALUE % 3;
        Item gun =
                id == 0
                        ? ModItems.GUN_HENRY_COUNTER.get()
                        : id == 2
                                ? ModItems.GUN_MINIGUN_HELL.get()
                                : ModItems.GUN_MISSILE_LAUNCHER_LASER.get();
        ItemStack stack = new ItemStack(gun);
        stack.set(ModDataComponents.GLOB_BOUND.get(), Unit.INSTANCE);
        return stack;
    }

    public static void grant(ServerPlayer player) {
        player.getInventory().placeItemBackInInventory(grantedGun(), Prediction.SERVER_ONLY);
    }

    public static boolean absorbGlob(ItemEntity item, Player player) {
        ItemStack stack = item.getItem();
        if (!stack.is(ModItems.ITEM_SECRET.get(SecretPartType.GLOB))) return false;
        ServerLevel level = (ServerLevel) item.level();
        PlayerState data = PlayerState.getOrCreate(player);
        int before = data.globsCollected;
        data.globsCollected += stack.getCount();
        if (before < GLOBS_FOR_GRANT && data.globsCollected >= GLOBS_FOR_GRANT)
            grant((ServerPlayer) player);
        item.discard();
        WorldSounds.play(
                level,
                null,
                item.getX(),
                item.getY(),
                item.getZ(),
                ModSounds.PIN_UNLOCK.get(),
                SoundSource.PLAYERS,
                1F,
                1F);
        return true;
    }

    public static void detonate(ServerLevel level, List<Entity> entities) {
        for (Entity entity : entities) {
            if (entity instanceof ItemEntity item
                    && item.getItem().getItem() instanceof GunBaseNTItem gun
                    && gun.quality == WeaponQuality.LEGENDARY) {
                item.discard();
                level.addFreshEntity(
                        new ItemEntity(
                                level,
                                item.getX(),
                                item.getY(),
                                item.getZ(),
                                ModItems.ITEM_SECRET.stack(SecretPartType.GLOB),
                                0,
                                0,
                                0));
            }
        }
    }
}
