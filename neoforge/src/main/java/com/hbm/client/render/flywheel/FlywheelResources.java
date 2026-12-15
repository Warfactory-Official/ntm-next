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

package com.hbm.client.render.flywheel;

import com.hbm.client.particle.ParticleResources;
import com.hbm.client.render.flywheel.armature.ArmatureType;
import com.hbm.handler.radiation.RadVisVisual;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;

public final class FlywheelResources {
    private static final ArrayList<Runnable> INITIALIZERS = new ArrayList<>();
    private static boolean initialized;

    private FlywheelResources() {}

    public static void onInitialize(Runnable initializer) {
        assert !initialized;
        INITIALIZERS.add(initializer);
    }

    public static void reload() {
        assert Minecraft.getInstance().isSameThread();
        VisualTextures.reload();
        FallingBlockNTVisual.clearCache();
        FluidTankVisual.reloadTextures();
        WorldItem.clear();
        WorldSprite.clear();
        if (!initialized) {
            initialize();
            for (Runnable initializer : INITIALIZERS) initializer.run();
            INITIALIZERS.clear();
            initialized = true;
        } else {
            DoorVisual.reloadTextures();
        }
    }

    private static void initialize() {
        ArmatureType.initTypes();
        BeamInstance.initTypes();
        ChainInstance.initTypes();
        DoorInstance.initTypes();
        GlyphidInstance.initTypes();
        ScrollInstance.initTypes();
        BeamVisual.registerWarmupVariants();
        WorldText.registerWarmupVariants();
        ItemMaterials.registerWarmupVariants();
        ParticleResources.initialize();
        AmmoPressVisual.initModels();
        AnnihilatorVisual.initModels();
        ArcFurnaceVisual.initModels();
        AshpitVisual.initModels();
        AssemblyFactoryVisual.initModels();
        AssemblyMachineVisual.initModels();
        AutosawVisual.initModels();
        BarrelVisual.initModels();
        BatteryREDDVisual.initModels();
        BatterySocketVisual.initModels();
        BeamBombVisual.initModels();
        BigAssTankVisual.initModels();
        BlackHoleVisual.initModels();
        BlastDoorVisual.initModels();
        BobbleVisual.initModels();
        BombletZetaVisual.initModels();
        BreederVisual.initModels();
        CargoElevatorVisual.initModels();
        ChargerVisual.initModels();
        ChemicalFactoryVisual.initModels();
        ChemicalPlantVisual.initModels();
        ChemicalVisual.initModels();
        ChopperMineVisual.initModels();
        ChungusVisual.initModels();
        CloudTomVisual.initModels();
        CombustionEngineVisual.initModels();
        CompactLauncherVisual.initModels();
        CompressorVisual.initModels();
        CondenserPoweredVisual.initModels();
        ConveyorPressVisual.initModels();
        CoreComponentVisual.initModels();
        CoreVisual.initModels();
        CrashedBombVisual.initModels();
        CrucibleVisual.initModels();
        CrystallizerVisual.initModels();
        CyberCrabVisual.initModels();
        CyclotronVisual.initModels();
        DemonLampVisual.initModels();
        DieselVisual.initModels();
        DoorVisual.initModels();
        ElectricPressVisual.initModels();
        ElectrolyserVisual.initModels();
        EmitterVisual.initModels();
        EmpBlastVisual.initModels();
        ExcavatorVisual.initModels();
        ExposureChamberVisual.initModels();
        FalloutRainVisual.initModels();
        FanVisual.initModels();
        FELVisual.initModels();
        FileCabinetVisual.initModels();
        FireboxVisual.initModels();
        FloodlightVisual.initModels();
        FluidTankVisual.initModels();
        FOEQVisual.initModels();
        ForceFieldVisual.initModels();
        FoundryChannelVisual.initModels();
        FoundryOutletVisual.initModels();
        FoundryTankVisual.initModels();
        FoundryVisual.initModels();
        FurnaceCombinationVisual.initModels();
        FurnaceIronVisual.initModels();
        FurnaceSteelVisual.initModels();
        FusionKlystronCreativeVisual.initModels();
        FusionKlystronVisual.initModels();
        FusionMHDTVisual.initModels();
        FusionPlasmaForgeVisual.initModels();
        FusionTorusVisual.initModels();
        GenericGrenadeVisual.initModels();
        GlyphidNuclearVisual.initModels();
        GlyphidVisual.initModels();
        HazardDiamondVisual.initModels();
        HeatBoilerVisual.initModels();
        HeaterOvenVisual.initModels();
        HephaestusVisual.initModels();
        IndustrialTurbineVisual.initModels();
        IntakeVisual.initModels();
        LanternBehemothVisual.initModels();
        LanternVisual.initModels();
        LargeTurbineVisual.initModels();
        LaserColumnVisual.initModels();
        LaserMinerVisual.initModels();
        LaunchPadLargeVisual.initModels();
        LaunchPadRustedVisual.initModels();
        LaunchPadVisual.initModels();
        LaunchTableVisual.initModels();
        LegacyBulletVisual.initModels();
        LiquefactorVisual.initModels();
        LootVisual.initModels();
        LPW2Visual.initModels();
        MassStorageVisual.initModels();
        MassVisual.initModels();
        MeteorVisual.initModels();
        MicrowaveVisual.initModels();
        MissileAssemblyVisual.initModels();
        MixerVisual.initModels();
        MultiCloudVisual.initModels();
        NukeCloudVisual.initModels();
        NukeFstbmbVisual.initModels();
        OrbitalLaserVisual.initModels();
        OrbusVisual.initModels();
        OrdnanceVisuals.initModels();
        OreSlopperVisual.initModels();
        PABeamlineVisual.initModels();
        PigeonVisual.initModels();
        PileVentVisual.initModels();
        PipeAnchorVisual.initModels();
        PistonInserterVisual.initModels();
        PlushieVisual.initModels();
        PourVisual.initModels();
        PrecAssVisual.initModels();
        PressVisual.initModels();
        PreviewCube.initModels();
        PumpjackVisual.initModels();
        PumpVisual.initModels();
        PUREXVisual.initModels();
        PylonWiresVisual.initModels();
        PyroOvenVisual.initModels();
        RadarLargeVisual.initModels();
        RadarScreenVisual.initModels();
        RadarVisual.initModels();
        RadGenVisual.initModels();
        RadVisVisual.initModels();
        RailVisual.initModels();
        RBMKAutoloaderVisual.initModels();
        RBMKConsoleVisual.initModels();
        RBMKControlRodVisual.initModels();
        RBMKCraneConsoleVisual.initModels();
        RBMKDisplayVisual.initModels();
        RBMKFuelRodVisual.initModels();
        RBMKGaugeVisual.initModels();
        RBMKGraphVisual.initModels();
        RBMKIndicatorVisual.initModels();
        RBMKKeyPadVisual.initModels();
        RBMKLeverVisual.initModels();
        RBMKNumitronVisual.initModels();
        RBMKPanelModels.initModels();
        RefuelerVisual.initModels();
        RotaryFurnaceVisual.initModels();
        RubberBoatVisual.initModels();
        SawmillVisual.initModels();
        ShrapnelVisual.initModels();
        SlagVisual.initModels();
        SmallReactorVisual.initModels();
        SnowglobeVisual.initModels();
        LaunchpadSoyuzVisual.initModels();
        LaunchpadLambdaVisual.initModels();
        FlowControlPumpVisual.initModels();
        SolarBoilerVisual.initModels();
        SolarMirrorVisual.initModels();
        SolidifierVisual.initModels();
        SoyuzLauncherVisual.initModels();
        SpearVisual.initModels();
        SteamEngineVisual.initModels();
        StirlingVisual.initModels();
        StrandCasterVisual.initModels();
        TeslaVisual.initModels();
        ThresherVisual.initModels();
        TorexVisual.initModels();
        TurbofanVisual.initModels();
        TurretArtyVisual.initModels();
        TurretChekhovVisual.initModels();
        TurretFriendlyVisual.initModels();
        TurretFritzVisual.initModels();
        TurretHIMARSVisual.initModels();
        TurretHowardDamagedVisual.initModels();
        TurretHowardVisual.initModels();
        TurretJeremyVisual.initModels();
        TurretMaxwellVisual.initModels();
        TurretRichardVisual.initModels();
        TurretSentryVisual.initModels();
        TurretTauonVisual.initModels();
        VehicleVisuals.initModels();
    }
}
