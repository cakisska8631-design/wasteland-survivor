package kw;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import java.util.List;
import java.util.Optional;

public class Things {
    /** 툴팁에 큰 글씨로 그려지는 이름 */
    public record Big(String title) implements TooltipComponent {}

    static void lines(List<Component> tip, String[] lines) {
        for (String s : lines) tip.add(Component.literal("§7" + s));
    }

    public static class Blade extends SwordItem {
        final String title; final String[] lines;
        Blade(Tier tier, Item.Properties p, String title, String[] lines) { super(tier, p); this.title = title; this.lines = lines; }
        @Override public Optional<TooltipComponent> getTooltipImage(ItemStack s) { return Optional.of(new Big(title)); }
        @Override public void appendHoverText(ItemStack s, Item.TooltipContext c, List<Component> tip, TooltipFlag f) { lines(tip, lines); }
    }

    public static class Egg extends SpawnEggItem {
        final String title; final String[] lines;
        Egg(EntityType<? extends Mob> t, String id, String title, String[] lines) {
            super(t, 0xFFFFFF, 0xFFFFFF, new Item.Properties());
            this.title = title; this.lines = lines;
        }
        @Override public Optional<TooltipComponent> getTooltipImage(ItemStack s) { return Optional.of(new Big(title)); }
        @Override public void appendHoverText(ItemStack s, Item.TooltipContext c, List<Component> tip, TooltipFlag f) { lines(tip, lines); }
    }

    public static class Info extends Item {
        final String id, title; final String[] lines;
        Info(Item.Properties p, String id, String title, String[] lines) { super(p); this.id = id; this.title = title; this.lines = lines; }
        @Override public Optional<TooltipComponent> getTooltipImage(ItemStack s) { return Optional.of(new Big(title)); }
        @Override public void appendHoverText(ItemStack s, Item.TooltipContext c, List<Component> tip, TooltipFlag f) { lines(tip, lines); }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (id.equals("jerky")) return super.use(level, player, hand);
            if (id.equals("contract")) return InteractionResultHolder.pass(stack);
            if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.success(stack);
            CompoundTag d = Mod.data(p);
            boolean used = false;
            if (id.equals("bandage") && d.getInt("race") != 3) {
                int amount = 25 + Mod.level(d, "medic");
                for (int i = 0; i < 7; i++) if (!d.getBoolean("lost" + i)) d.putInt("p" + i, Math.min(100, d.getInt("p" + i) + amount));
                d.putInt("bleed", 0);
                p.heal(4);
                Mod.xp(p, "medic", 8);
                used = true;
            } else if (id.equals("splint") && d.getInt("race") != 3) {
                int worst = -1;
                for (int i = 3; i < 7; i++)
                    if (!d.getBoolean("lost" + i) && d.getInt("p" + i) < 100 && (worst < 0 || d.getInt("p" + i) < d.getInt("p" + worst))) worst = i;
                if (worst >= 0) { d.putInt("p" + worst, Math.min(100, d.getInt("p" + worst) + 50)); Mod.xp(p, "medic", 8); used = true; }
            } else if (id.equals("repair_kit") && d.getInt("race") == 3) {
                for (int i = 0; i < 7; i++) if (!d.getBoolean("lost" + i)) d.putInt("p" + i, Math.min(100, d.getInt("p" + i) + 30));
                p.heal(8);
                used = true;
            } else if (id.equals("coin")) {
                d.putInt("money", d.getInt("money") + stack.getCount());
                stack.setCount(0);
                Mod.msg(p, "지갑: " + d.getInt("money"));
            } else if (id.equals("bounty_ticket")) {
                d.putInt("money", d.getInt("money") + 50);
                Mod.rep(p, 2, 5);
                used = true;
            } else if (id.startsWith("arm_") || id.startsWith("leg_")) {
                int first = id.startsWith("arm_") ? 3 : 5;
                int grade = id.endsWith("old") ? 1 : id.endsWith("steel") ? 2 : 3;
                for (int i = first; i < first + 2 && !used; i++)
                    if (d.getBoolean("lost" + i)) {
                        d.putBoolean("lost" + i, false);
                        d.putInt("pro" + i, grade);
                        d.putInt("p" + i, 100);
                        Mod.msg(p, Mod.PARTS[i] + " 장착 완료");
                        used = true;
                    }
                if (!used) Mod.msg(p, "잃은 부위가 있어야 장착할 수 있다.");
            } else if (id.equals("war_flag")) {
                used = War.capture(p);
            } else if (id.equals("base_plan")) {
                used = War.buildBase(p);
            }
            if (used) {
                if (!p.isCreative()) stack.shrink(1);
                p.getCooldowns().addCooldown(this, 30);
                Mod.fx(p.serverLevel(), p, Mod.S_HEAL, ParticleTypes.HAPPY_VILLAGER, 10);
            }
            Mod.sync(p, "", 0);
            return InteractionResultHolder.success(stack);
        }
    }
}
