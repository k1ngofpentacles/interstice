package dev.movingcastle.interstice.ports.concilium.fae;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/** Items owed to players who were offline (C4c): written here, drained into the player's grant at login. Overworld storage. */
public final class FaeGrants extends SavedData {
    public static final String NAME = "interstice_fae_grants";
    private static final Codec<Map<UUID, List<ItemStack>>> CODEC =
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, ItemStack.CODEC.listOf());

    private final Map<UUID, List<ItemStack>> owed = new HashMap<>();

    public static FaeGrants of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(FaeGrants::new, FaeGrants::load, null), NAME);
    }

    private static FaeGrants load(CompoundTag tag, HolderLookup.Provider registries) {
        FaeGrants g = new FaeGrants();
        if (tag.contains("owed")) {
            CODEC.parse(RegistryOps.create(NbtOps.INSTANCE, registries), tag.get("owed"))
                    .result().ifPresent(m -> m.forEach((k, v) -> g.owed.put(k, new ArrayList<>(v))));
        }
        return g;
    }

    public void add(UUID owner, ItemStack stack) {
        owed.computeIfAbsent(owner, k -> new ArrayList<>()).add(stack.copy());
        setDirty();
    }

    /** Removes and returns what is owed to the player. */
    public List<ItemStack> take(UUID owner) {
        List<ItemStack> list = owed.remove(owner);
        if (list == null) {
            return List.of();
        }
        setDirty();
        return list;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        Tag t = CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries), owed).result().orElse(new CompoundTag());
        tag.put("owed", t);
        return tag;
    }
}
