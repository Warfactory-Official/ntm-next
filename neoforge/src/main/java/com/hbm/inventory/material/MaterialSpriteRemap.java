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

package com.hbm.inventory.material;

import java.awt.image.BufferedImage;

public final class MaterialSpriteRemap {
    private MaterialSpriteRemap() {}

    public static BufferedImage remap(
            BufferedImage source, int sourceLight, int sourceDark, int light, int dark) {
        BufferedImage out =
                new BufferedImage(
                        source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < source.getHeight(); y++)
            for (int x = 0; x < source.getWidth(); x++) {
                int pixel = source.getRGB(x, y);
                int rgb = 0;
                for (int channel = 16; channel >= 0; channel -= 8) {
                    int component = pixel >> channel & 0xff;
                    int fromLight = sourceLight >> channel & 0xff;
                    int fromDark = sourceDark >> channel & 0xff;
                    int toLight = light >> channel & 0xff;
                    int toDark = dark >> channel & 0xff;
                    double fraction = (double) (component - fromLight) / (fromDark - fromLight);
                    rgb |= ((int) (toLight + fraction * (toDark - toLight)) & 0xff) << channel;
                }
                out.setRGB(x, y, pixel & 0xff000000 | rgb);
            }
        return out;
    }

    public static BufferedImage tint(BufferedImage source, int color) {
        BufferedImage out =
                new BufferedImage(
                        source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < source.getHeight(); y++)
            for (int x = 0; x < source.getWidth(); x++) {
                int pixel = source.getRGB(x, y);
                int rgb = 0;
                for (int channel = 16; channel >= 0; channel -= 8) {
                    int product = (pixel >> channel & 0xff) * (color >> channel & 0xff);
                    rgb |= Math.round(product / 255F) << channel;
                }
                out.setRGB(x, y, pixel & 0xff000000 | rgb);
            }
        return out;
    }
}
