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

package com.hbm.uninos.graph;

public final class EdgeFaces {
    public static final int SELF = 6;
    public final Object[] attachments = new Object[7];
    public int mask;
    public int probedMask;
    public int activeMask;
    public int roleA;
    public int roleB;

    public void drop(int face) {
        if (attachments[face] instanceof GatherFace<?, ?, ?> held) held.disarm();
        attachments[face] = null;
    }

    public void disarm() {
        for (Object attachment : attachments) {
            if (attachment instanceof GatherFace<?, ?, ?> held) held.disarm();
        }
    }
}
