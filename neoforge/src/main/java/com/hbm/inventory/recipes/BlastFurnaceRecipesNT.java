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

package com.hbm.inventory.recipes;

import com.hbm.inventory.recipes.ingredient.CountIngredient;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.inventory.recipes.loader.RecipeIndex;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import org.jspecify.annotations.Nullable;

public class BlastFurnaceRecipesNT
        extends GenericRecipes<BlastFurnaceRecipe, RecipeIndex<Item, CountIngredient>> {

    public static final BlastFurnaceRecipesNT INSTANCE = new BlastFurnaceRecipesNT();

    @Override
    protected RecipeIndex<Item, CountIngredient> indexRows(List<BlastFurnaceRecipe> rows) {
        var inputs = rows.stream().flatMap(recipe -> Arrays.stream(recipe.inputItem)).toList();
        return RecipeIndex.of(
                inputs,
                (ingredient, add) ->
                        ingredient.ingredient().items().forEach(item -> add.accept(item.value())));
    }

    public boolean acceptsIngredient(ItemStack stack) {
        var inputs = index().candidates(stack.getItem());
        for (int i = 0; i < inputs.size(); i++) {
            if (inputs.get(i).matchesItem(stack)) return true;
        }
        return false;
    }

    @Override
    protected String registryName() {
        return "blast_furnace";
    }

    @Override
    protected RecipeSerializer<BlastFurnaceRecipe> serializer() {
        return BlastFurnaceRecipe.SERIALIZER;
    }

    public @Nullable BlastFurnaceRecipe getRecipe(ItemStack s0, ItemStack s1) {
        for (BlastFurnaceRecipe recipe : recipes()) {
            CountIngredient[] in = recipe.inputItem;
            if (in.length == 1) {
                if (!s0.isEmpty() && s1.isEmpty() && in[0].matchesItem(s0)) return recipe;
                if (s0.isEmpty() && !s1.isEmpty() && in[0].matchesItem(s1)) return recipe;
            } else if (in.length == 2 && !s0.isEmpty() && !s1.isEmpty()) {
                if (in[0].matchesItem(s0) && in[1].matchesItem(s1)) return recipe;
                if (in[1].matchesItem(s0) && in[0].matchesItem(s1)) return recipe;
            }
        }
        return null;
    }
}
