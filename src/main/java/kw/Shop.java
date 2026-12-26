package kw;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public class Shop {
    public record Good(String id, int price) {}

    public static Good[] stock(int role) {
        Npc.Role r = Npc.Role.values()[role];
        Good[] weapons = {new Good("rusty_blade", 20), new Good("long_katana", 90), new Good("slab_sword", 220),
                new Good("cult_blade", 130), new Good("sand_saber", 110), new Good("guild_spike", 100)};
        Good[] limbs = {new Good("arm_old", 60), new Good("arm_steel", 160), new Good("arm_fine", 350),
                new Good("leg_old", 60), new Good("leg_steel", 160), new Good("leg_fine", 350)};
        Good[] food = {new Good("jerky", 5), new Good("bandage", 8), new Good("splint", 12), new Good("repair_kit", 25),
                new Good("contract", 120), new Good("war_flag", 80), new Good("base_plan", 200)};
        if (r == Npc.Role.WEAPON_MERCHANT) return weapons;
        if (r == Npc.Role.LIMB_MERCHANT) return limbs;
        if (r == Npc.Role.FOOD_MERCHANT) return food;
        return java.util.stream.Stream.of(weapons[1], weapons[2], limbs[1], limbs[4], food[0], food[1], food[4], food[6]).toArray(Good[]::new);
    }

    public static int price(CompoundTag d, int base) { return d.getInt("race") == 0 ? base * 85 / 100 : base; }

    /** n = 상인 종류 * 100 + 상품 번호 */
    static void trade(ServerPlayer p, boolean buy, int n) {
        int role = n / 100, index = n % 100;
        if (role < 0 || role >= Npc.Role.values().length || !Npc.Role.values()[role].merchant()) return;
        if (p.serverLevel().getEntitiesOfClass(Npc.class, p.getBoundingBox().inflate(8), m -> m.role.ordinal() == role).isEmpty()) return;
        Good[] goods = stock(role);
        if (index < 0 || index >= goods.length) return;
        CompoundTag d = Mod.data(p);
        Good g = goods[index];
        var item = Mod.item(g.id());
        if (buy) {
            int cost = price(d, g.price());
            if (d.getInt("money") < cost) { Mod.msg(p, "동전이 부족하다."); return; }
            d.putInt("money", d.getInt("money") - cost);
            ItemStack s = new ItemStack(item);
            if (!p.getInventory().add(s)) p.drop(s, false);
            Mod.rep(p, 2, 1);
        } else {
            if (p.getInventory().countItem(item) == 0) { Mod.msg(p, "팔 물건이 없다."); return; }
            p.getInventory().clearOrCountMatchingItems(s -> s.is(item), 1, p.inventoryMenu.getCraftSlots());
            d.putInt("money", d.getInt("money") + g.price() / 2);
        }
        Mod.fx(p.serverLevel(), p, Mod.S_HEAL, ParticleTypes.HAPPY_VILLAGER, 4);
        Mod.sync(p, "shop", role);
    }
}
