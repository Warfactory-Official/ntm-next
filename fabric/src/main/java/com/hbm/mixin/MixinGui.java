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

import com.hbm.client.qmaw.QMAWClient;
import com.hbm.inventory.container.NtmContainerMenu;
import com.hbm.wiaj.CanneryClient;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class MixinGui {
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void hbm$beginManualHover(CallbackInfo ci) {
        QMAWClient.beginFrame();
        CanneryClient.beginFrame();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void hbm$endManualHover(CallbackInfo ci) {
        QMAWClient.endFrame();
        CanneryClient.endFrame();
    }

    @Inject(
            method = "setScreen",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/minecraft/client/gui/screens/Screen;added()V",
                            shift = At.Shift.AFTER))
    private void hbm$menuShown(CallbackInfo ci) {
        if (((Gui) (Object) this).screen() instanceof MenuAccess<?> access
                && access.getMenu() instanceof NtmContainerMenu menu) menu.shown();
    }
}
