package dev.movingcastle.interstice.fluxbrain;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/**
 * F8d: "your vat" (USER decisions.md:892: "Gut Vats record who placed them"). The Gut Vat's block entity stores its placer's
 * UUID ({@link OrganBlockEntity#placedBy()}); this record, on the overworld, holds for each player the dimension and position
 * of the vat they placed last. It is set when a vat is placed and cleared when that vat is removed. A record is only trusted
 * after {@link #vatOf} checks that the block there is still a Gut Vat whose own owner is that player.
 */
public final class GutVats extends SavedData {
    private static final String NAME = "interstice_gut_vats";
    private static final SavedData.Factory<GutVats> FACTORY = new SavedData.Factory<>(GutVats::new, GutVats::load);

    private final Map<UUID, GlobalPos> last = new HashMap<>();

    public static GutVats get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    /** A vat was placed by {@code owner}: it becomes their vat (a vat placed earlier stays standing but is no longer the record). */
    public static void placed(ServerLevel level, BlockPos pos, UUID owner) {
        GutVats g = get(level.getServer());
        g.last.put(owner, GlobalPos.of(level.dimension(), pos.immutable()));
        g.setDirty();
    }

    /** The vat at {@code pos} was removed: if it was its owner's record, the record goes. */
    public static void removed(ServerLevel level, BlockPos pos, @Nullable UUID owner) {
        if (owner == null) {
            return;
        }
        GutVats g = get(level.getServer());
        GlobalPos rec = g.last.get(owner);
        if (rec != null && rec.dimension().equals(level.dimension()) && rec.pos().equals(pos)) {
            g.last.remove(owner);
            g.setDirty();
        }
    }

    /** The record for a player (no check that it still stands). */
    @Nullable
    public static GlobalPos recorded(MinecraftServer server, UUID owner) {
        return get(server).last.get(owner);
    }

    /**
     * The player's own vat: the recorded one if its block is still a Gut Vat whose block entity names this player, else null
     * (a vat placed by someone else, a broken one, or an unloaded dimension is not "your vat"). Loads the vat's chunk.
     */
    @Nullable
    public static GlobalPos vatOf(MinecraftServer server, UUID owner) {
        GlobalPos rec = recorded(server, owner);
        if (rec == null) {
            return null;
        }
        ServerLevel lvl = server.getLevel(rec.dimension());
        if (lvl == null) {
            return null;
        }
        return lvl.getBlockState(rec.pos()).getBlock() instanceof OrganBlock b && b.shape().equals("gut_vat")
                && lvl.getBlockEntity(rec.pos()) instanceof OrganBlockEntity be && owner.equals(be.placedBy()) ? rec : null;
    }

    private static GutVats load(CompoundTag tag, HolderLookup.Provider reg) {
        GutVats g = new GutVats();
        ListTag list = tag.getList("vats", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            ResourceLocation dim = ResourceLocation.tryParse(c.getString("dim"));
            if (dim != null && c.hasUUID("owner")) {
                g.last.put(c.getUUID("owner"), GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim),
                        new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z"))));
            }
        }
        return g;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        ListTag list = new ListTag();
        last.forEach((owner, gp) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("owner", owner);
            c.putString("dim", gp.dimension().location().toString());
            c.putInt("x", gp.pos().getX());
            c.putInt("y", gp.pos().getY());
            c.putInt("z", gp.pos().getZ());
            list.add(c);
        });
        tag.put("vats", list);
        return tag;
    }
}
