package kw;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import java.util.UUID;

public class Npc extends PathfinderMob {
    public enum Role {
        BANDIT("bandit", "황야 도적", 3, 20, 3, "rusty_blade", "패턴: 무리로 공격, 체력이 낮으면 도주", "부가: 처음부터 적대"),
        BOSS("bandit_boss", "도적 두목", 3, 70, 6, "slab_sword", "패턴: 돌진, 내려치기", "부가: 현상금 증서를 떨어뜨림"),
        CULT_SOLDIER("cult_soldier", "교단 병사", 0, 28, 4, "cult_blade", "패턴: 정면에서 압박", "부가: 강철인, 벌레족 적대"),
        CULT_CAPTAIN("cult_captain", "교단 심문관", 0, 55, 6, "cult_blade", "패턴: 돌진, 내려치기", "부가: 철의 교단의 지휘관"),
        KING_SOLDIER("sand_soldier", "왕국 전사", 1, 34, 4, "sand_saber", "패턴: 적을 끈질기게 추격", "부가: 뿔족에게 우호적"),
        KING_CAPTAIN("sand_captain", "왕국 대장", 1, 65, 7, "sand_saber", "패턴: 돌진, 내려치기", "부가: 모래 왕국의 지휘관"),
        GUILD_GUARD("guild_guard", "연맹 호위", 2, 28, 4, "guild_spike", "패턴: 공격자를 반격", "부가: 상인을 지킴"),
        GUILD_CAPTAIN("guild_captain", "연맹 호위대장", 2, 55, 6, "guild_spike", "패턴: 돌진, 내려치기", "부가: 용병단 지휘관"),
        VILLAGER("settler", "황야 주민", 2, 16, 2, null, "패턴: 마을 배회", "부가: 공격하면 평판 하락"),
        MERC("mercenary", "떠돌이 용병", -1, 40, 5, "long_katana", "패턴: 명령에 따라 따라오기, 대기, 공격", "부가: 동료 계약서로 고용"),
        WEAPON_MERCHANT("weapon_merchant", "무기 상인", 2, 24, 2, null, "패턴: 상점 지키기", "부가: 우클릭으로 거래"),
        LIMB_MERCHANT("limb_merchant", "의수 상인", 2, 24, 2, null, "패턴: 상점 지키기", "부가: 우클릭으로 의수 거래"),
        FOOD_MERCHANT("food_merchant", "식료품 상인", 2, 24, 2, null, "패턴: 상점 지키기", "부가: 우클릭으로 식량 거래"),
        CARAVAN("caravan", "떠돌이 상단", 2, 30, 3, "guild_spike", "패턴: 황야를 떠돎", "부가: 모든 상품 판매");

        final String id, title, weapon; final int faction; final double hp, dmg; final String[] lines;
        Role(String id, String title, int faction, double hp, double dmg, String weapon, String a, String b) {
            this.id = id; this.title = title; this.faction = faction; this.hp = hp; this.dmg = dmg; this.weapon = weapon;
            this.lines = new String[]{a, b};
        }
        boolean merchant() { return this == WEAPON_MERCHANT || this == LIMB_MERCHANT || this == FOOD_MERCHANT || this == CARAVAN; }
        boolean captain() { return this == BOSS || this == CULT_CAPTAIN || this == KING_CAPTAIN || this == GUILD_CAPTAIN; }
    }

    public final Role role;
    public UUID owner;
    public int faction;
    private boolean downed, looted;
    private int downedTime;

    public Npc(EntityType<? extends PathfinderMob> type, Level level, Role role) {
        super(type, level);
        this.role = role;
        this.faction = role.faction;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7) {
            @Override public boolean canUse() {
                return !(owner != null) && !((Npc) mob).role.merchant() && super.canUse();
            }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, this::isEnemy));
    }

    static boolean atWar(int a, int b) {
        if (a == b || a < 0 || b < 0) return false;
        return a == 3 || b == 3 || a == 4 || b == 4 || (a == 0 && b == 1) || (a == 1 && b == 0);
    }

    boolean isEnemy(LivingEntity e) {
        if (role == Role.VILLAGER || role.merchant()) return false;
        if (owner != null) {
            Player p = level().getPlayerByUUID(owner);
            if (p == null || Mod.data(p).getInt("cmd") != 2) return false;
            return e instanceof Beast || e instanceof net.minecraft.world.entity.monster.Enemy
                    || (e instanceof Npc n && n.owner == null && !n.downed && (n.faction == 3 || (n.faction >= 0 && n.faction < 4 && Mod.data(p).getInt("r" + n.faction) <= -30)));
        }
        if (role == Role.MERC && faction != 4) return e instanceof Beast;
        if (e instanceof Player p) return faction >= 0 && faction < 4 && Mod.data(p).getInt("r" + faction) <= -30;
        if (e instanceof Npc n) {
            if (n.downed) return false;
            if (n.owner != null) {
                Player p = level().getPlayerByUUID(n.owner);
                return p != null && faction < 4 && Mod.data(p).getInt("r" + faction) <= -30;
            }
            return atWar(faction, n.faction);
        }
        return e instanceof Beast;
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance diff, MobSpawnType reason, SpawnGroupData data) {
        if (role.weapon != null) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Mod.item(role.weapon)));
            setDropChance(EquipmentSlot.MAINHAND, 0);
        }
        setCustomName(net.minecraft.network.chat.Component.literal(role.title));
        return super.finalizeSpawn(level, diff, reason, data);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel l = (ServerLevel) level();
        if (downed) {
            if (++downedTime > 600) kill();
            return;
        }
        LivingEntity t = getTarget();
        if (role == Role.BANDIT && getHealth() < getMaxHealth() * 0.3 && t != null) {
            var away = position().add(position().subtract(t.position()).normalize().scale(10));
            setTarget(null);
            setLastHurtByMob(null);
            getNavigation().moveTo(away.x, away.y, away.z, 1.35);
        }
        if (role.captain() && t != null) {
            if (tickCount % 120 == 0 && distanceTo(t) > 4 && distanceTo(t) < 14) {
                var v = t.position().subtract(position()).normalize().scale(1.3);
                setDeltaMovement(v.x, 0.35, v.z);
                Mod.fx(l, this, Mod.S_HORN, ParticleTypes.CLOUD, 15);
            }
            if (tickCount % 160 == 80 && distanceTo(t) < 4) {
                for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.5), x -> x != this && (x == t || isEnemy(x)))) {
                    e.hurt(damageSources().mobAttack(this), (float) role.dmg + 2);
                    e.knockback(1.2, getX() - e.getX(), getZ() - e.getZ());
                }
                Mod.fx(l, this, Mod.S_SLASH, ParticleTypes.EXPLOSION, 4);
            }
        }
        if (owner != null && l.getPlayerByUUID(owner) instanceof ServerPlayer p) {
            int mode = Mod.data(p).getInt("cmd");
            if (mode == 1) { setTarget(null); getNavigation().stop(); }
            else if (distanceTo(p) > 24) teleportTo(p.getX(), p.getY(), p.getZ());
            else if (getTarget() == null && distanceTo(p) > 4 && tickCount % 10 == 0) getNavigation().moveTo(p, 1.2);
        }
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (src.getEntity() instanceof Player p && p.getUUID().equals(owner)) return false;
        boolean knock = !level().isClientSide && !downed && owner == null && !role.captain() && amount >= getHealth()
                && src.getEntity() != null && random.nextBoolean();
        if (knock) {
            downed = true;
            setHealth(1);
            setNoAi(true);
            setTarget(null);
            setPose(Pose.SLEEPING);
            if (src.getEntity() instanceof Player p) Mod.msg(p, role.title + "이(가) 쓰러졌다. 우클릭하면 약탈.");
            return true;
        }
        if (src.getEntity() instanceof ServerPlayer p && faction >= 0 && faction < 3 && owner == null) {
            Mod.rep(p, faction, role == Role.VILLAGER || role.merchant() ? -20 : -8);
            if (role.merchant() && random.nextInt(3) == 0) War.spawn((ServerLevel) level(), Role.GUILD_GUARD, blockPosition().offset(5, 0, 5), 2);
        }
        return super.hurt(src, amount);
    }

    @Override
    public void die(DamageSource src) {
        if (!level().isClientSide) {
            if (src.getEntity() instanceof ServerPlayer p) {
                if (faction >= 0 && faction < 4) {
                    Mod.rep(p, faction, -10);
                    for (int i = 0; i < 3; i++) if (atWar(faction, i)) Mod.rep(p, i, 3);
                }
            }
            if (!looted) loot();
        }
        super.die(src);
    }

    private void loot() {
        looted = true;
        spawnAtLocation(new ItemStack(Mod.item("coin"), 2 + random.nextInt(role.captain() ? 30 : 8)));
        if (role == Role.BOSS) spawnAtLocation(new ItemStack(Mod.item("bounty_ticket")));
        if (random.nextInt(4) == 0) spawnAtLocation(new ItemStack(Mod.item(random.nextBoolean() ? "bandage" : "jerky")));
        if (role.weapon != null && random.nextInt(role.captain() ? 2 : 10) == 0) spawnAtLocation(new ItemStack(Mod.item(role.weapon)));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        ServerPlayer p = (ServerPlayer) player;
        ItemStack stack = p.getItemInHand(hand);
        if (downed) {
            if (!looted) { loot(); Mod.msg(p, "약탈했다."); if (faction >= 0 && faction < 3) Mod.rep(p, faction, -5); }
        } else if (role == Role.MERC) {
            if (owner == null && stack.is(Mod.item("contract"))) {
                owner = p.getUUID();
                faction = -1;
                setPersistenceRequired();
                if (!p.isCreative()) stack.shrink(1);
                Mod.fx(p.serverLevel(), this, Mod.S_HORN, ParticleTypes.HEART, 8);
                Mod.msg(p, "동료가 되었다! G로 명령");
            } else Mod.msg(p, owner == null ? "동료 계약서가 필요하다." : "동료: 체력 " + (int) getHealth());
        } else if (role.merchant()) {
            if (Mod.data(p).getInt("r2") <= -30) Mod.msg(p, "상인이 거래를 거부했다.");
            else Mod.sync(p, "shop", role.ordinal());
        } else Mod.msg(p, role.title + " (" + (faction >= 0 ? Mod.FACTIONS[faction] : "무소속") + ")");
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean removeWhenFarAway(double d) { return owner == null; }

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        if (owner != null) t.putUUID("kwOwner", owner);
        t.putInt("kwFaction", faction);
        t.putBoolean("kwDown", downed);
        t.putBoolean("kwLooted", looted);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        if (t.hasUUID("kwOwner")) owner = t.getUUID("kwOwner");
        if (t.contains("kwFaction")) faction = t.getInt("kwFaction");
        downed = t.getBoolean("kwDown");
        looted = t.getBoolean("kwLooted");
        if (downed) setPose(Pose.SLEEPING);
    }
}
