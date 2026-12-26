package kw;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;
import java.util.*;

public class Mod implements ModInitializer {
    public static final String ID = "kw";
    public static ResourceLocation rl(String p) { return ResourceLocation.fromNamespaceAndPath(ID, p); }

    public static final String[] RACES = {"평원인", "뿔족", "벌레족", "강철인"};
    public static final String[] FACTIONS = {"철의 교단", "모래 왕국", "상인 연맹", "황야 도적단", "나의 거점"};
    public static final String[] PARTS = {"머리", "가슴", "배", "왼팔", "오른팔", "왼다리", "오른다리"};
    public static final String[] STATS = {"str", "tough", "agi", "sword", "medic"};
    public static final String[] STAT_NAMES = {"근력", "맷집", "민첩", "검술", "치료"};

    public static final AttachmentType<CompoundTag> DATA = AttachmentRegistry.<CompoundTag>builder()
            .persistent(CompoundTag.CODEC).copyOnDeath().initializer(CompoundTag::new).buildAndRegister(rl("data"));

    // ---------- 네트워크 ----------
    public record Act(String a, int n) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(rl("act"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC =
                StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Act::a, ByteBufCodecs.VAR_INT, Act::n, Act::new);
        public Type<Act> type() { return TYPE; }
    }
    public record Sync(CompoundTag data) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(rl("sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC =
                StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG, Sync::data, Sync::new);
        public Type<Sync> type() { return TYPE; }
    }

    // ---------- 아이템 ----------
    public static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    public static SoundEvent S_SLASH, S_HEAL, S_HORN;

    static <T extends Item> T reg(String id, T item) {
        Registry.register(BuiltInRegistries.ITEM, rl(id), item);
        ITEMS.put(id, item);
        return item;
    }
    static Item info(String id, String name, String... lines) { return reg(id, new Things.Info(new Item.Properties(), id, name, lines)); }
    static void sword(String id, Tier tier, int dmg, float speed, String name, String... lines) {
        reg(id, new Things.Blade(tier, new Item.Properties().attributes(SwordItem.createAttributes(tier, dmg, speed)), name, lines));
    }
    public static Item item(String id) { return ITEMS.get(id); }

    static void items() {
        sword("rusty_blade", Tiers.STONE, 3, -2.2f, "녹슨 칼", "값싸고 빠른 칼", "기본 무기");
        sword("long_katana", Tiers.IRON, 4, -2.4f, "장도", "균형 잡힌 긴 칼", "V: 필살 베기 (기력 50)");
        sword("slab_sword", Tiers.DIAMOND, 7, -3.2f, "거대 철판검", "근력 10 미만이면 몸이 느려짐", "V: 필살 베기 범위 증가");
        sword("cult_blade", Tiers.IRON, 5, -2.6f, "교단 성검", "철의 교단의 무기", "도적과 짐승에게 추가 피해");
        sword("sand_saber", Tiers.IRON, 4, -2.0f, "모래 곡도", "모래 왕국의 빠른 곡도");
        sword("guild_spike", Tiers.IRON, 4, -2.3f, "연맹 쇠침검", "상인 연맹 호위의 무기");
        info("bandage", "붕대", "우클릭: 출혈을 멈추고 부상을 25 회복", "치료 능력치가 오를수록 강해짐");
        info("splint", "부목", "우클릭: 가장 심하게 다친 팔다리를 50 회복");
        info("repair_kit", "수리 키트", "강철인 전용 치료 도구", "우클릭: 모든 부위 30, 체력 8 회복");
        reg("jerky", new Things.Info(new Item.Properties().food(new FoodProperties.Builder().nutrition(7).saturationModifier(0.8f).build()), "jerky", "말린 고기", "오래 가는 황야 식량"));
        info("coin", "황야 동전", "상점에서 쓰는 화폐", "우클릭: 지갑에 전부 넣기");
        info("bounty_ticket", "현상금 증서", "우클릭: 동전 50개로 교환", "연맹 평판 +5");
        info("contract", "동료 계약서", "떠돌이 용병에게 우클릭해 고용", "G: 따라오기, 대기, 공격 전환");
        info("war_flag", "점령 깃발", "마을 안에서 우클릭", "적 병사를 모두 쓰러뜨리면 점령");
        info("base_plan", "거점 설계도", "평평한 땅에 우클릭", "내 거점 건설 (경비병 2명 포함)");
        String[] g = {"old", "steel", "fine"}, gn = {"낡은", "강철", "고급"};
        for (int i = 0; i < 3; i++) {
            info("arm_" + g[i], gn[i] + " 의수", "잃은 팔에 우클릭으로 장착", "등급 " + (i + 1) + ": 높을수록 공격력 증가");
            info("leg_" + g[i], gn[i] + " 의족", "잃은 다리에 우클릭으로 장착", "등급 " + (i + 1) + ": 높을수록 빠름");
        }
    }

    // ---------- 몹 ----------
    public static final Map<Npc.Role, EntityType<Npc>> NPCS = new EnumMap<>(Npc.Role.class);
    public static EntityType<Beast> BEAST;

    static void entities() {
        for (Npc.Role r : Npc.Role.values()) {
            EntityType<Npc> t = EntityType.Builder.<Npc>of((type, level) -> new Npc(type, level, r), MobCategory.CREATURE)
                    .sized(0.6f, 1.95f).build(r.id);
            Registry.register(BuiltInRegistries.ENTITY_TYPE, rl(r.id), t);
            FabricDefaultAttributeRegistry.register(t, Mob.createMobAttributes()
                    .add(Attributes.MAX_HEALTH, r.hp).add(Attributes.ATTACK_DAMAGE, r.dmg)
                    .add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.FOLLOW_RANGE, 28));
            NPCS.put(r, t);
            reg(r.id + "_egg", new Things.Egg(t, r.id + "_egg", r.title, r.lines));
        }
        BEAST = EntityType.Builder.<Beast>of(Beast::new, MobCategory.MONSTER).sized(0.9f, 0.9f).build("bone_beast");
        Registry.register(BuiltInRegistries.ENTITY_TYPE, rl("bone_beast"), BEAST);
        FabricDefaultAttributeRegistry.register(BEAST, Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 18).add(Attributes.ATTACK_DAMAGE, 4).add(Attributes.MOVEMENT_SPEED, 0.34));
        reg("bone_beast_egg", new Things.Egg(BEAST, "bone_beast_egg", "뼈갈이 짐승",
                new String[]{"패턴: 무리로 쫓아와 도약해서 물기", "부가: 물리면 출혈"}));
    }

    static void tab(String id, String name, String icon, boolean eggs) {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, rl(id), FabricItemGroup.builder()
                .title(Component.literal(name)).icon(() -> new ItemStack(item(icon)))
                .displayItems((p, out) -> ITEMS.forEach((k, v) -> { if (k.endsWith("_egg") == eggs) out.accept(v); })).build());
    }

    static SoundEvent sound(String id) {
        return Registry.register(BuiltInRegistries.SOUND_EVENT, rl(id), SoundEvent.createVariableRangeEvent(rl(id)));
    }

    // ---------- 플레이어 데이터 ----------
    public static CompoundTag data(Player p) {
        CompoundTag d = p.getAttachedOrCreate(DATA);
        if (!d.contains("init")) {
            d.putBoolean("init", true);
            d.putInt("race", -1);
            for (int i = 0; i < 7; i++) d.putInt("p" + i, 100);
            d.putInt("r3", -100);
            d.putInt("stamina", 100);
        }
        return d;
    }
    public static int level(CompoundTag d, String stat) { return (int) Math.min(50, Math.sqrt(d.getInt("x_" + stat) / 20.0)); }
    public static void xp(Player p, String stat, int amount) {
        CompoundTag d = data(p);
        int before = level(d, stat);
        d.putInt("x_" + stat, d.getInt("x_" + stat) + (d.getInt("race") == 0 ? amount * 3 / 2 + 1 : amount));
        int now = level(d, stat);
        if (now > before) msg(p, "§e" + STAT_NAMES[Arrays.asList(STATS).indexOf(stat)] + " " + now + " 달성!");
    }
    public static void rep(Player p, int faction, int delta) {
        if (faction < 0 || faction > 3) return;
        CompoundTag d = data(p);
        d.putInt("r" + faction, Math.max(-100, Math.min(100, d.getInt("r" + faction) + delta)));
    }
    public static void msg(Player p, String s) { p.displayClientMessage(Component.literal(s), true); }

    public static void sync(ServerPlayer p, String open, int arg) {
        CompoundTag c = data(p).copy();
        c.putString("open", open);
        c.putInt("arg", arg);
        CompoundTag w = War.data(p.server.overworld());
        c.put("villages", w.getList("villages", 10).copy());
        ServerPlayNetworking.send(p, new Sync(c));
    }

    public static void fx(ServerLevel l, Entity e, SoundEvent s, net.minecraft.core.particles.ParticleOptions particle, int count) {
        l.playSound(null, e.getX(), e.getY(), e.getZ(), s, SoundSource.PLAYERS, 1f, 0.9f + l.random.nextFloat() * 0.2f);
        l.sendParticles(particle, e.getX(), e.getY() + 1, e.getZ(), count, 0.6, 0.5, 0.6, 0.05);
    }

    static void setRace(ServerPlayer p, int race) {
        CompoundTag d = data(p);
        if (d.getInt("race") >= 0 || race < 0 || race > 3) return;
        d.putInt("race", race);
        if (race == 1) rep(p, 1, 30);
        if (race >= 2) rep(p, 0, -60);
        msg(p, RACES[race] + "(으)로 황야에 발을 들였다.");
        if (!d.getBoolean("kit")) {
            d.putBoolean("kit", true);
            p.getInventory().add(new ItemStack(item("rusty_blade")));
            p.getInventory().add(new ItemStack(item(race == 3 ? "repair_kit" : "bandage"), 3));
            d.putInt("money", 30);
        }
    }

    // ---------- 부상, 기절 ----------
    static void modifier(ServerPlayer p, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> a, String id, double v, boolean multiply) {
        var inst = p.getAttribute(a);
        if (inst != null) inst.addOrUpdateTransientModifier(new AttributeModifier(rl(id), v,
                multiply ? AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL : AttributeModifier.Operation.ADD_VALUE));
    }

    static void damagePart(ServerPlayer p, DamageSource src, float amount) {
        CompoundTag d = data(p);
        int roll = p.getRandom().nextInt(100);
        int part = roll < 10 ? 0 : roll < 35 ? 1 : roll < 50 ? 2 : roll < 62 ? 3 : roll < 74 ? 4 : roll < 87 ? 5 : 6;
        int hp = Math.max(0, d.getInt("p" + part) - (int) (amount * 5));
        d.putInt("p" + part, hp);
        if (hp == 0 && part >= 3 && d.getInt("pro" + part) == 0 && !d.getBoolean("lost" + part)
                && src.getEntity() != null && p.getRandom().nextInt(4) == 0) {
            d.putBoolean("lost" + part, true);
            msg(p, "§4" + PARTS[part] + "을(를) 잃었다! 의수가 필요하다.");
        }
        if (d.getInt("race") != 3 && src.getEntity() != null && amount >= 4 && p.getRandom().nextInt(3) == 0)
            d.putInt("bleed", 200);
        xp(p, "tough", Math.max(1, (int) amount));
    }

    static boolean allowDeath(LivingEntity e, DamageSource src, float amount) {
        if (!(e instanceof ServerPlayer p) || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
        CompoundTag d = data(p);
        long now = p.serverLevel().getGameTime();
        if (d.contains("ko") && now - d.getLong("ko") < 2400) return true;
        d.putLong("ko", now);
        d.putInt("bleed", 0);
        p.setHealth(2);
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 9));
        p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100));
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 9));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 4));
        for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24))) {
            if (m.getTarget() == p) m.setTarget(null);
            m.setLastHurtByMob(null);
        }
        xp(p, "tough", 40);
        msg(p, "§c기절했다... (2분 안에 다시 쓰러지면 죽는다)");
        fx(p.serverLevel(), p, S_HEAL, ParticleTypes.DAMAGE_INDICATOR, 12);
        return false;
    }

    static void tickPlayer(ServerPlayer p) {
        CompoundTag d = data(p);
        int race = d.getInt("race");
        int t = p.tickCount;
        int bleed = d.getInt("bleed");
        if (bleed > 0 && !p.isCreative()) {
            d.putInt("bleed", bleed - 1);
            if (bleed % 50 == 0) {
                if (p.getHealth() > 2) p.setHealth(p.getHealth() - 1);
                p.serverLevel().sendParticles(ParticleTypes.DAMAGE_INDICATOR, p.getX(), p.getY() + 1, p.getZ(), 3, 0.2, 0.3, 0.2, 0);
            }
        }
        if (p.isSprinting() && t % 40 == 0) xp(p, "agi", 2);
        if (t % 20 != 0) return;
        d.putInt("stamina", Math.min(100, d.getInt("stamina") + 2));
        if (bleed == 0 && t % 100 == 0)
            for (int i = 0; i < 7; i++)
                if (!d.getBoolean("lost" + i)) d.putInt("p" + i, Math.min(100, d.getInt("p" + i) + (p.isSleeping() ? 15 : 1)));
        if (race == 1) p.causeFoodExhaustion(0.15f);
        if (race == 2) {
            p.removeEffect(MobEffects.POISON);
            ItemStack head = p.getItemBySlot(EquipmentSlot.HEAD);
            if (!head.isEmpty()) {
                ItemStack copy = head.copy();
                p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                if (!p.getInventory().add(copy)) p.drop(copy, false);
                msg(p, "벌레족은 머리 방어구를 쓸 수 없다.");
            }
        }
        if (race == 3) p.getFoodData().setFoodLevel(17);

        double speed = level(d, "agi") * 0.004, attack = level(d, "str") * 0.15 + level(d, "sword") * 0.1;
        for (int i = 3; i < 7; i++) {
            int grade = d.getInt("pro" + i);
            double v = grade > 0 ? (grade - 2) * 0.05 : d.getBoolean("lost" + i) ? -0.25 : d.getInt("p" + i) < 30 ? -0.12 : 0;
            if (i < 5) attack += v * 8; else speed += v;
        }
        if (race == 1) speed -= 0.08;
        if (race == 2) speed += 0.12;
        if (p.getMainHandItem().is(item("slab_sword")) && level(d, "str") < 10) speed -= 0.2;
        if (d.getInt("p0") < 30) p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100));
        modifier(p, Attributes.MOVEMENT_SPEED, "speed", Math.max(-0.6, speed), true);
        modifier(p, Attributes.ATTACK_DAMAGE, "attack", attack, false);
        modifier(p, Attributes.MAX_HEALTH, "health", (race == 1 ? 6 : 0) + level(d, "tough") / 5 * 2, false);
        sync(p, "", 0);
    }

    // ---------- 키 동작 ----------
    static void act(ServerPlayer p, String a, int n) {
        CompoundTag d = data(p);
        switch (a) {
            case "race" -> setRace(p, n);
            case "open" -> sync(p, n == 0 ? "body" : "faction", 0);
            case "command" -> {
                int mode = (d.getInt("cmd") + 1) % 3;
                d.putInt("cmd", mode);
                msg(p, "동료 명령: " + new String[]{"따라오기", "대기", "공격"}[mode]);
            }
            case "skill" -> skill(p);
            case "unequip" -> {
                int grade = n >= 3 && n < 7 ? d.getInt("pro" + n) : 0;
                if (grade > 0) {
                    d.putInt("pro" + n, 0);
                    d.putBoolean("lost" + n, true);
                    p.getInventory().add(new ItemStack(item((n < 5 ? "arm_" : "leg_") + new String[]{"old", "steel", "fine"}[grade - 1])));
                    sync(p, "body", 0);
                }
            }
            case "buy", "sell" -> Shop.trade(p, a.equals("buy"), n);
        }
    }

    static void skill(ServerPlayer p) {
        CompoundTag d = data(p);
        ItemStack held = p.getMainHandItem();
        if (!(held.getItem() instanceof Things.Blade)) { msg(p, "모드 검을 들어야 한다."); return; }
        if (p.getCooldowns().isOnCooldown(held.getItem())) { msg(p, "아직 재사용 대기 중"); return; }
        if (d.getInt("stamina") < 50) { msg(p, "기력이 부족하다. (50 필요)"); return; }
        d.putInt("stamina", d.getInt("stamina") - 50);
        p.getCooldowns().addCooldown(held.getItem(), 100);
        double range = held.is(item("slab_sword")) ? 6 : 4;
        var look = p.getLookAngle();
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), x -> x != p)) {
            if (e instanceof Npc n && p.getUUID().equals(n.owner)) continue;
            var to = e.position().subtract(p.position()).normalize();
            if (to.x * look.x + to.z * look.z < 0.2) continue;
            e.hurt(p.damageSources().playerAttack(p), 8 + level(d, "sword") * 0.4f);
            e.knockback(1.0, -look.x, -look.z);
        }
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        ServerLevel l = p.serverLevel();
        l.playSound(null, p.blockPosition(), S_SLASH, SoundSource.PLAYERS, 1.2f, 1f);
        for (int i = -4; i <= 4; i++) {
            double ang = Math.atan2(look.z, look.x) + i * 0.22;
            l.sendParticles(ParticleTypes.SWEEP_ATTACK, p.getX() + Math.cos(ang) * 2.5, p.getY() + 1.1, p.getZ() + Math.sin(ang) * 2.5, 1, 0, 0, 0, 0);
        }
        sync(p, "", 0);
    }

    static LiteralArgumentBuilder<CommandSourceStack> cmd(String name, java.util.function.Consumer<ServerPlayer> run) {
        return Commands.literal(name).executes(c -> { run.accept(c.getSource().getPlayerOrException()); return 1; });
    }

    @Override
    public void onInitialize() {
        S_SLASH = sound("slash");
        S_HEAL = sound("heal");
        S_HORN = sound("horn");
        items();
        entities();
        tab("items", "황야 장비", "long_katana", false);
        tab("mobs", "황야 인물과 짐승", "bandit_boss_egg", true);
        PayloadTypeRegistry.playC2S().register(Act.TYPE, Act.CODEC);
        PayloadTypeRegistry.playS2C().register(Sync.TYPE, Sync.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Act.TYPE, (pl, ctx) -> act(ctx.player(), pl.a(), pl.n()));
        ServerPlayConnectionEvents.JOIN.register((h, sender, server) -> {
            ServerPlayer p = h.getPlayer();
            p.awardRecipes(server.getRecipeManager().getRecipes().stream().filter(r -> r.id().getNamespace().equals(ID)).toList());
            sync(p, data(p).getInt("race") < 0 ? "race" : "", 0);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, src, amount) -> {
            if (e instanceof ServerPlayer p && !p.isCreative() && !p.isSpectator() && p.invulnerableTime <= 10) damagePart(p, src, amount);
            return true;
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register(Mod::allowDeath);
        ServerPlayerEvents.AFTER_RESPAWN.register((old, p, alive) -> {
            if (alive) return;
            CompoundTag d = data(p);
            for (int i = 0; i < 7; i++) if (!d.getBoolean("lost" + i)) d.putInt("p" + i, 100);
            d.putInt("bleed", 0);
            d.remove("ko");
        });
        AttackEntityCallback.EVENT.register((p, level, hand, target, hit) -> {
            if (p instanceof ServerPlayer && target instanceof LivingEntity le && p.getAttackStrengthScale(0) > 0.9f) {
                xp(p, "str", 2);
                if (p.getMainHandItem().getItem() instanceof Things.Blade) xp(p, "sword", 3);
                if (p.getMainHandItem().is(item("cult_blade")) && (le instanceof Beast || (le instanceof Npc n && n.faction == 3)))
                    le.hurt(p.damageSources().magic(), 2);
            }
            return InteractionResult.PASS;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) tickPlayer(p);
            War.tick(server);
        });
        CommandRegistrationCallback.EVENT.register((disp, access, env) -> {
            var root = Commands.literal("kw").requires(s -> s.hasPermission(2));
            root.then(cmd("money", p -> { data(p).putInt("money", data(p).getInt("money") + 1000); msg(p, "동전 +1000"); }));
            root.then(cmd("village", p -> War.create(p.serverLevel(), p.blockPosition().offset(30, 0, 0), p.getRandom().nextInt(4), true)));
            root.then(cmd("war", p -> War.startWar(p.serverLevel())));
            root.then(cmd("caravan", p -> War.spawn(p.serverLevel(), Npc.Role.CARAVAN, p.blockPosition().offset(4, 0, 0), 2)));
            root.then(cmd("race", p -> { data(p).putInt("race", -1); sync(p, "race", 0); }));
            root.then(cmd("losearm", p -> { data(p).putBoolean("lost4", true); data(p).putInt("pro4", 0); data(p).putInt("p4", 0); }));
            root.then(cmd("loseleg", p -> { data(p).putBoolean("lost6", true); data(p).putInt("pro6", 0); data(p).putInt("p6", 0); }));
            root.then(cmd("heal", p -> { CompoundTag d = data(p); for (int i = 0; i < 7; i++) { d.putInt("p" + i, 100); d.putBoolean("lost" + i, false); } d.putInt("bleed", 0); d.putInt("stamina", 100); d.remove("ko"); }));
            disp.register(root);
        });
    }
}
