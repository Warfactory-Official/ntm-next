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

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.factory.XFactoryTurret;
import com.hbm.potion.HbmPotion;
import com.hbm.sound.ModSounds;
import com.hbm.sound.WorldSounds;
import com.hbm.util.MeleeWeapons;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class SwordBeam {

    private SwordBeam() {}

    public static boolean armed(Player player) {
        return MeleeWeapons.carriesAttackDamage(player.getMainHandItem()) && estradiol(player);
    }

    private static boolean estradiol(Player player) {
        return player.hasEffect(HbmPotion.estradiol());
    }

    public static void fire(ServerPlayer player) {
        if (((LivingEntity) player).isSwinging() || player.isBlocking() || !armed(player)) return;
        var beam =
                new BulletBaseMK4Entity(
                        player,
                        XFactoryTurret.bullet_config_swordbeam,
                        10F,
                        0F,
                        -0.1875,
                        -0.0625,
                        0.5);
        Vec3 carried = player.getKnownMovement();
        Vec3 heading = beam.getFlightDirection();
        beam.setFlightDirection(heading.x + carried.x, heading.y, heading.z + carried.z);
        player.level().addFreshEntity(beam);
        WorldSounds.play(
                player.level(),
                null,
                player.getX(),
                player.getY(),
                player.getZ(),
                ModSounds.GUN_TESLA_FIRE.get(),
                SoundSource.PLAYERS,
                0.5F,
                2F);
    }
}
