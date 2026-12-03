// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.horizons;

import dev.movingcastle.interstice.ports.horizons.tenancy.SigningRecipe;
import dev.movingcastle.interstice.ports.horizons.tenancy.Tenancy;
import dev.movingcastle.thaumichorizons.api.vat.PlayerRitual;
import dev.movingcastle.thaumichorizons.vat.RitualRecipe;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * The Signing (H9-1b) as a vat player ritual: the pedestals hold the items of the Signing for the player's next rank. If a
 * requirement is lacking the ritual does not start and the player is told each one (the logic of Horizons' old
 * {@code VatBlockEntity.startSigning}). Never any instability; on completion the rank is sealed.
 */
public final class SigningRitual implements PlayerRitual {
    @Override
    public Start tryStart(ServerLevel level, ServerPlayer player, List<ItemStack> pedestalItems) {
        int want = Tenancy.nextRank(player);
        for (RecipeHolder<SigningRecipe> h : level.getRecipeManager().getAllRecipesFor(HorizonsRegistry.SIGNING_TYPE.get())) {
            SigningRecipe found = h.value();
            if (found.rank() != want || !found.matchesItems(pedestalItems)) {
                continue;
            }
            List<String> missing = Tenancy.missing(player, found);
            if (!missing.isEmpty()) {
                Tenancy.announceMissing(player, missing);
                return Start.refused();
            }
            return Start.run(h);
        }
        return Start.none();
    }

    @Override
    public boolean owns(RitualRecipe recipe) {
        return recipe instanceof SigningRecipe;
    }

    @Override
    public void finish(ServerLevel level, ServerPlayer player, RitualRecipe recipe) {
        Tenancy.seal(player, ((SigningRecipe) recipe).rank());
    }
}
