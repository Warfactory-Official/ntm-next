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

package com.hbm.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.ArrayList;

public final class GunDamageData {

    private static final DataGroups.Group DAMAGE =
            DataGroups.group(new ArrayList<>(), "gun_damage");

    public static final DataGroups.Param<Float> GUN_DOUBLE_BARREL_DAMAGE =
            damage("gun_double_barrel_damage", 30F);
    public static final DataGroups.Param<Float> GUN_SACRED_DRAGON_DAMAGE =
            damage("gun_sacred_dragon_damage", 45F);
    public static final DataGroups.Param<Float> GUN_HERETIC_DAMAGE =
            damage("gun_heretic_damage", 100F);
    public static final DataGroups.Param<Float> GUN_MARES_LEG_DAMAGE =
            damage("gun_mares_leg_damage", 16F);
    public static final DataGroups.Param<Float> GUN_MARES_LEG_AKIMBO_LEFT_DAMAGE =
            damage("gun_mares_leg_akimbo_left_damage", 16F);
    public static final DataGroups.Param<Float> GUN_MARES_LEG_AKIMBO_RIGHT_DAMAGE =
            damage("gun_mares_leg_akimbo_right_damage", 16F);
    public static final DataGroups.Param<Float> GUN_BROKEN_DAMAGE =
            damage("gun_broken_damage", 48F);
    public static final DataGroups.Param<Float> GUN_LIBERATOR_DAMAGE =
            damage("gun_liberator_damage", 16F);
    public static final DataGroups.Param<Float> GUN_SPAS_DAMAGE = damage("gun_spas_damage", 32F);
    public static final DataGroups.Param<Float> GUN_AUTOSHOTGUN_DAMAGE =
            damage("gun_autoshotgun_damage", 48F);
    public static final DataGroups.Param<Float> GUN_SHREDDER_DAMAGE =
            damage("gun_shredder_damage", 50F);
    public static final DataGroups.Param<Float> GUN_SEXY_DAMAGE = damage("gun_sexy_damage", 64F);
    public static final DataGroups.Param<Float> GUN_AM180_DAMAGE = damage("gun_am180_damage", 2F);
    public static final DataGroups.Param<Float> GUN_STARF_DAMAGE =
            damage("gun_starf_damage", 12.5F);
    public static final DataGroups.Param<Float> GUN_STARF_AKIMBO_LEFT_DAMAGE =
            damage("gun_starf_akimbo_left_damage", 12.5F);
    public static final DataGroups.Param<Float> GUN_STARF_AKIMBO_RIGHT_DAMAGE =
            damage("gun_starf_akimbo_right_damage", 12.5F);
    public static final DataGroups.Param<Float> GUN_LIGHT_REVOLVER_DAMAGE =
            damage("gun_light_revolver_damage", 7.5F);
    public static final DataGroups.Param<Float> GUN_ATLAS_DAMAGE =
            damage("gun_atlas_damage", 12.5F);
    public static final DataGroups.Param<Float> GUN_DANI_CELESTIAL_DAMAGE =
            damage("gun_dani_celestial_damage", 15F);
    public static final DataGroups.Param<Float> GUN_DANI_LUNAR_DAMAGE =
            damage("gun_dani_lunar_damage", 15F);
    public static final DataGroups.Param<Float> GUN_ABERRATOR_DAMAGE =
            damage("gun_aberrator_damage", 100F);
    public static final DataGroups.Param<Float> GUN_EOTT_LEFT_DAMAGE =
            damage("gun_eott_left_damage", 100F);
    public static final DataGroups.Param<Float> GUN_EOTT_RIGHT_DAMAGE =
            damage("gun_eott_right_damage", 100F);
    public static final DataGroups.Param<Float> GUN_FLARE_DAMAGE = damage("gun_flare_damage", 15F);
    public static final DataGroups.Param<Float> GUN_CONGO_LAKE_DAMAGE =
            damage("gun_congo_lake_damage", 20F);
    public static final DataGroups.Param<Float> GUN_MK108_DAMAGE = damage("gun_mk108_damage", 25F);
    public static final DataGroups.Param<Float> GUN_HENRY_DAMAGE = damage("gun_henry_damage", 10F);
    public static final DataGroups.Param<Float> GUN_LINCOLN_DAMAGE =
            damage("gun_lincoln_damage", 20F);
    public static final DataGroups.Param<Float> GUN_COUNTER_DAMAGE =
            damage("gun_counter_damage", 50F);
    public static final DataGroups.Param<Float> GUN_HEAVY_REVOLVER_DAMAGE =
            damage("gun_heavy_revolver_damage", 15F);
    public static final DataGroups.Param<Float> GUN_LILMAC_DAMAGE =
            damage("gun_lilmac_damage", 30F);
    public static final DataGroups.Param<Float> GUN_PROTEGE_DAMAGE =
            damage("gun_protege_damage", 30F);
    public static final DataGroups.Param<Float> GUN_HANGMAN_DAMAGE =
            damage("gun_hangman_damage", 25F);
    public static final DataGroups.Param<Float> GUN_HANGMAN_SMACK_DAMAGE =
            damage("gun_hangman_smack_damage", 10F);
    public static final DataGroups.Param<Float> GUN_ANTI_MATERIEL_DAMAGE =
            damage("gun_anti_materiel_damage", 30F);
    public static final DataGroups.Param<Float> GUN_SUBTLETY_DAMAGE =
            damage("gun_subtlety_damage", 50F);
    public static final DataGroups.Param<Float> GUN_PENANCE_DAMAGE =
            damage("gun_penance_damage", 45F);
    public static final DataGroups.Param<Float> GUN_M2_DAMAGE = damage("gun_m2_damage", 7.5F);
    public static final DataGroups.Param<Float> GUN_ASSAULT_RIFLE_DAMAGE =
            damage("gun_assault_rifle_damage", 5F);
    public static final DataGroups.Param<Float> GUN_ZEBRA_DAMAGE = damage("gun_zebra_damage", 7.5F);
    public static final DataGroups.Param<Float> GUN_STG77_DAMAGE = damage("gun_stg77_damage", 10F);
    public static final DataGroups.Param<Float> GUN_BOLTER_DAMAGE =
            damage("gun_bolter_damage", 15F);
    public static final DataGroups.Param<Float> GUN_CARBINE_DAMAGE =
            damage("gun_carbine_damage", 15F);
    public static final DataGroups.Param<Float> GUN_CARBINE_BAYONET_DAMAGE =
            damage("gun_carbine_bayonet_damage", 15F);
    public static final DataGroups.Param<Float> GUN_MINIGUN_DAMAGE =
            damage("gun_minigun_damage", 6F);
    public static final DataGroups.Param<Float> GUN_LACUNAE_DAMAGE =
            damage("gun_lacunae_damage", 12F);
    public static final DataGroups.Param<Float> GUN_MINIGUN_DUAL_LEFT_DAMAGE =
            damage("gun_minigun_dual_left_damage", 6F);
    public static final DataGroups.Param<Float> GUN_MINIGUN_DUAL_RIGHT_DAMAGE =
            damage("gun_minigun_dual_right_damage", 6F);
    public static final DataGroups.Param<Float> GUN_MINIGUN_HELL_DAMAGE =
            damage("gun_minigun_hell_damage", 25F);
    public static final DataGroups.Param<Float> GUN_SOUTH_STAR_DAMAGE =
            damage("gun_south_star_damage", 30F);
    public static final DataGroups.Param<Float> GUN_SOUTH_STAR_BAYONET_DAMAGE =
            damage("gun_south_star_bayonet_damage", 15F);
    public static final DataGroups.Param<Float> GUN_GREASEGUN_DAMAGE =
            damage("gun_greasegun_damage", 3F);
    public static final DataGroups.Param<Float> GUN_LONG_PISTOL_DAMAGE =
            damage("gun_long_pistol_damage", 25F);
    public static final DataGroups.Param<Float> GUN_UZI_DAMAGE = damage("gun_uzi_damage", 3F);
    public static final DataGroups.Param<Float> GUN_UZI_AKIMBO_LEFT_DAMAGE =
            damage("gun_uzi_akimbo_left_damage", 3F);
    public static final DataGroups.Param<Float> GUN_UZI_AKIMBO_RIGHT_DAMAGE =
            damage("gun_uzi_akimbo_right_damage", 3F);
    public static final DataGroups.Param<Float> GUN_TAU_CANNON_DAMAGE =
            damage("gun_tau_cannon_damage", 25F);
    public static final DataGroups.Param<Float> GUN_TAU_CANNON_CHARGE_DAMAGE =
            damage("gun_tau_cannon_charge_damage", 5F);
    public static final DataGroups.Param<Float> GUN_COILGUN_DAMAGE =
            damage("gun_coilgun_damage", 35F);
    public static final DataGroups.Param<Float> GUN_NI4NI_DAMAGE = damage("gun_ni4ni_damage", 35F);
    public static final DataGroups.Param<Float> GUN_PEPPERBOX_DAMAGE =
            damage("gun_pepperbox_damage", 5F);
    public static final DataGroups.Param<Float> GUN_FATMAN_DAMAGE =
            damage("gun_fatman_damage", 100F);
    public static final DataGroups.Param<Float> GUN_DRILL_DAMAGE = damage("gun_drill_damage", 10F);
    public static final DataGroups.Param<Float> GUN_TESLA_CANNON_DAMAGE =
            damage("gun_tesla_cannon_damage", 35F);
    public static final DataGroups.Param<Float> GUN_LASER_PISTOL_DAMAGE =
            damage("gun_laser_pistol_damage", 25F);
    public static final DataGroups.Param<Float> GUN_PEW_PEW_DAMAGE =
            damage("gun_pew_pew_damage", 30F);
    public static final DataGroups.Param<Float> GUN_MORNING_GLORY_DAMAGE =
            damage("gun_morning_glory_damage", 30F);
    public static final DataGroups.Param<Float> GUN_LASER_RIFLE_DAMAGE =
            damage("gun_laser_rifle_damage", 50F);
    public static final DataGroups.Param<Float> GUN_FLAMER_DAMAGE = damage("gun_flamer_damage", 1F);
    public static final DataGroups.Param<Float> GUN_TOPAZ_DAMAGE = damage("gun_topaz_damage", 1.5F);
    public static final DataGroups.Param<Float> GUN_DAYBREAKER_DAMAGE =
            damage("gun_daybreaker_damage", 25F);
    public static final DataGroups.Param<Float> MELEE_RPA_SWINGS_DAMAGE =
            damage("melee_rpa_swings_damage", 15F);
    public static final DataGroups.Param<Float> MELEE_RPA_SLAP_DAMAGE =
            damage("melee_rpa_slap_damage", 35F);
    public static final DataGroups.Param<Float> MELEE_RPA_LARGE_MULT =
            damage("melee_rpa_large_mult", 2.5F);
    public static final DataGroups.Param<Float> MELEE_NCRPA_SWINGS_DAMAGE =
            damage("melee_ncrpa_swings_damage", 15F);
    public static final DataGroups.Param<Float> MELEE_NCRPA_SWEEP_DAMAGE =
            damage("melee_ncrpa_sweep_damage", 35F);
    public static final DataGroups.Param<Float> MELEE_NCRPA_LARGE_MULT =
            damage("melee_ncrpa_large_mult", 2.5F);
    public static final DataGroups.Param<Float> RANGED_NCRPA_DAMAGE =
            damage("ranged_ncrpa_damage", 25F);
    public static final DataGroups.Param<Float> GUN_PANZERSCHRECK_DAMAGE =
            damage("gun_panzerschreck_damage", 25F);
    public static final DataGroups.Param<Float> GUN_STINGER_DAMAGE =
            damage("gun_stinger_damage", 35F);
    public static final DataGroups.Param<Float> GUN_QUADRO_DAMAGE =
            damage("gun_quadro_damage", 40F);
    public static final DataGroups.Param<Float> GUN_FLIEGERFAUST_DAMAGE =
            damage("gun_fliegerfaust_damage", 15F);
    public static final DataGroups.Param<Float> GUN_MISSILE_LAUNCHER_DAMAGE =
            damage("gun_missile_launcher_damage", 50F);
    public static final DataGroups.Param<Float> GUN_LASER_DAMAGE = damage("gun_laser_damage", 75F);
    public static final DataGroups.Param<Float> GUN_EXTINGUISHER_DAMAGE =
            damage("gun_extinguisher_damage", 0F);
    public static final DataGroups.Param<Float> GUN_CHARGE_THROWER_DAMAGE =
            damage("gun_charge_thrower_damage", 10F);
    public static final DataGroups.Param<Float> TURRET_CHEKHOV_DAMAGE =
            damage("turret_chekhov_damage", 10F);
    public static final DataGroups.Param<Float> TURRET_FRIENDLY_DAMAGE =
            damage("turret_friendly_damage", 5F);
    public static final DataGroups.Param<Float> TURRET_FRITZ_DAMAGE =
            damage("turret_fritz_damage", 1F);
    public static final DataGroups.Param<Float> TURRET_HOWARD_DAMAGE =
            damage("turret_howard_damage", 2F);
    public static final DataGroups.Param<Float> TURRET_METHUSALEM_DAMAGE =
            damage("turret_methusalem_damage", 2F);
    public static final DataGroups.Param<Float> TURRET_JEREMY_DAMAGE =
            damage("turret_jeremy_damage", 50F);
    public static final DataGroups.Param<Float> TURRET_MAXWELL_DAMAGE =
            damage("turret_maxwell_damage", 0.25F);
    public static final DataGroups.Param<Float> TURRET_RICHARD_DAMAGE =
            damage("turret_richard_damage", 30F);
    public static final DataGroups.Param<Float> TURRET_BROWN_DAMAGE =
            damage("turret_brown_damage", 5F);
    public static final DataGroups.Param<Float> TURRET_EDWIN_DAMAGE =
            damage("turret_edwin_damage", 5F);
    public static final DataGroups.Param<Float> TURRET_TAUON_DAMAGE =
            damage("turret_tauon_damage", 30F);

    private GunDamageData() {}

    static DataGroups.Group group() {
        return DAMAGE;
    }

    private static DataGroups.Param<Float> damage(String key, float value) {
        return DAMAGE.add(
                key,
                value,
                Codec.FLOAT.validate(
                        authored ->
                                Float.isFinite(authored) && authored >= 0F
                                        ? DataResult.success(authored)
                                        : DataResult.error(
                                                () ->
                                                        "Expected finite nonnegative damage: "
                                                                + authored)));
    }
}
