package dev.movingcastle.interstice.ports.concilium.fae;

import dev.movingcastle.interstice.ports.concilium.registry.CDataComponents;
import dev.movingcastle.interstice.ports.concilium.registry.CItems;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** The Tally Knot (C4c): one per player, tied by a fae that lived out its day. Use is part 3 (the call). */
public class TallyKnot extends Item {
    /** The knot's data component: owner, serial and the two clocks. Read only on use and for the model; nothing ticks. */
    public record Knot(UUID owner, String ownerName, int serial, long restUntil, long frayedUntil) {
        public static final Codec<Knot> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("owner").forGetter(Knot::owner),
                Codec.STRING.optionalFieldOf("owner_name", "").forGetter(Knot::ownerName),
                Codec.INT.optionalFieldOf("serial", 0).forGetter(Knot::serial),
                Codec.LONG.optionalFieldOf("rest_until", 0L).forGetter(Knot::restUntil),
                Codec.LONG.optionalFieldOf("frayed_until", 0L).forGetter(Knot::frayedUntil)
        ).apply(i, Knot::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Knot> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Knot::owner,
                ByteBufCodecs.STRING_UTF8, Knot::ownerName,
                ByteBufCodecs.VAR_INT, Knot::serial,
                ByteBufCodecs.VAR_LONG, Knot::restUntil,
                ByteBufCodecs.VAR_LONG, Knot::frayedUntil,
                Knot::new);
    }

    public TallyKnot(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Knot knot = stack.get(CDataComponents.KNOT.get());
        if (knot == null || !knot.owner().equals(player.getUUID())) {
            return InteractionResultHolder.pass(stack);   // another player's knot is inert in your hands
        }
        long now = level.getGameTime();
        if (!(player instanceof ServerPlayer sp)) {
            // the client cannot know the serial or the record: success (the arm swings) only for an owned, ready knot
            return now >= knot.restUntil() && now >= knot.frayedUntil() ? InteractionResultHolder.success(stack) : InteractionResultHolder.pass(stack);
        }
        if (!isOwnersLive(stack, sp)) {
            return InteractionResultHolder.pass(stack);   // a dead knot calls nothing
        }
        now = FaeCompanion.now(sp.server);
        FaeBond bond = FaeBond.of(sp);
        if (knot.frayedUntil() < bond.knotFrayedUntil()) {
            // a knot that was in a chest shows frayed once used
            knot = new Knot(knot.owner(), knot.ownerName(), knot.serial(), knot.restUntil(), bond.knotFrayedUntil());
            stack.set(CDataComponents.KNOT.get(), knot);
        }
        if (now < knot.restUntil() || now < knot.frayedUntil()) {
            return InteractionResultHolder.pass(stack);   // resting or frayed: it only hangs
        }
        KnotCall.call(sp, stack, hand, now);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Knot knot = stack.get(CDataComponents.KNOT.get());
        if (knot == null) {
            return;
        }
        lines.add(Component.translatable("interstice.tooltip.knot_owner", knot.ownerName()).withStyle(ChatFormatting.GRAY));
        if (context.level() != null) {
            long now = context.level().getGameTime();
            if (now < knot.restUntil()) {
                lines.add(Component.translatable("interstice.tooltip.knot_resting").withStyle(ChatFormatting.GRAY));
            }
            if (now < knot.frayedUntil()) {
                lines.add(Component.translatable("interstice.tooltip.knot_frayed").withStyle(ChatFormatting.GRAY));
            }
        }
    }

    /** A fresh, ready knot for the owner. */
    public static ItemStack make(ServerPlayer owner, int serial) {
        ItemStack s = new ItemStack(CItems.TALLY_KNOT.get());
        s.set(CDataComponents.KNOT.get(), new Knot(owner.getUUID(), owner.getGameProfile().getName(), serial, 0L, 0L));
        return s;
    }

    /** The keepsake a dead companion leaves: the owner component, serial 0. */
    public static ItemStack cutThread(ServerPlayer owner) {
        ItemStack s = new ItemStack(CItems.CUT_THREAD.get());
        s.set(CDataComponents.KNOT.get(), new Knot(owner.getUUID(), owner.getGameProfile().getName(), 0, 0L, 0L));
        return s;
    }

    /** The stack is a Tally Knot of this player and carries the player's current serial. */
    public static boolean isOwnersLive(ItemStack stack, ServerPlayer player) {
        if (!stack.is(CItems.TALLY_KNOT.get())) {
            return false;
        }
        Knot k = stack.get(CDataComponents.KNOT.get());
        return k != null && k.owner().equals(player.getUUID()) && k.serial() == FaeBond.of(player).knotSerial();
    }

    /** A knot or cut thread whose owner is this player (live or not). */
    public static boolean isOwners(ItemStack stack, UUID player) {
        if (!stack.is(CItems.TALLY_KNOT.get()) && !stack.is(CItems.CUT_THREAD.get())) {
            return false;
        }
        Knot k = stack.get(CDataComponents.KNOT.get());
        return k != null && k.owner().equals(player);
    }
}
