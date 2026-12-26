package kw;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** 마을 생성, 거점, 영토 전쟁. 데이터는 오버월드에 저장 */
public class War {
    public static CompoundTag data(ServerLevel overworld) { return overworld.getAttachedOrCreate(Mod.DATA); }

    static void save(ServerLevel l, CompoundTag d) { l.getServer().overworld().setAttached(Mod.DATA, d); }

    static ListTag villages(CompoundTag d) {
        if (!d.contains("villages")) d.put("villages", new ListTag());
        return d.getList("villages", 10);
    }

    static void announce(MinecraftServer s, String text) { s.getPlayerList().broadcastSystemMessage(Component.literal(text), false); }

    static BlockPos ground(ServerLevel l, int x, int z) {
        return new BlockPos(x, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    static void spawn(ServerLevel l, Npc.Role role, BlockPos pos, int count) {
        for (int i = 0; i < count; i++)
            Mod.NPCS.get(role).spawn(l, ground(l, pos.getX() + i, pos.getZ()), MobSpawnType.EVENT);
    }

    /** 자연 지형이고 평평한지 검사 */
    static boolean suitable(ServerLevel l, BlockPos c, int r) {
        int min = 999, max = -999;
        for (int dx = -r; dx <= r; dx += r) for (int dz = -r; dz <= r; dz += r) {
            BlockPos p = new BlockPos(c.getX() + dx, c.getY(), c.getZ() + dz);
            if (!l.hasChunkAt(p)) return false;
            p = ground(l, p.getX(), p.getZ());
            BlockState s = l.getBlockState(p.below());
            if (!(s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD)
                    || s.is(Blocks.GRAVEL) || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.SNOW) || s.is(Blocks.SNOW_BLOCK))) return false;
            min = Math.min(min, p.getY());
            max = Math.max(max, p.getY());
        }
        return max - min <= 6;
    }

    static void set(ServerLevel l, BlockPos p, Block b) { l.setBlock(p, b.defaultBlockState(), 3); }

    static void house(ServerLevel l, BlockPos o, Block wall, Block roof) {
        for (int x = 0; x < 6; x++) for (int z = 0; z < 6; z++) {
            boolean edge = x == 0 || x == 5 || z == 0 || z == 5;
            for (int y = 0; y < 3; y++)
                if (edge && !(z == 0 && x == 2 && y < 2)) set(l, o.offset(x, y, z), y == 1 && (x == 3 || z == 3) ? Blocks.IRON_BARS : wall);
            set(l, o.offset(x, 3, z), roof);
        }
        set(l, o.offset(1, 0, 4), Blocks.CRAFTING_TABLE);
        set(l, o.offset(4, 0, 4), Blocks.BARREL);
        set(l, o.offset(1, 0, 1), Blocks.LANTERN);
    }

    static void platform(ServerLevel l, BlockPos c, int r, Block floor, Block wall, int wallHeight) {
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            BlockPos p = c.offset(x, 0, z);
            for (int y = 0; y < 8; y++) set(l, p.above(y), Blocks.AIR);
            set(l, p.below(), floor);
            for (int y = 2; y < 6 && l.getBlockState(p.below(y)).canBeReplaced(); y++) set(l, p.below(y), Blocks.DIRT);
            boolean edge = Math.abs(x) == r || Math.abs(z) == r;
            if (edge && Math.abs(x) > 2 && Math.abs(z) > 0) for (int y = 0; y < wallHeight; y++) set(l, p.above(y), wall);
        }
    }

    static void record(ServerLevel l, BlockPos c, int owner) {
        CompoundTag d = data(l.getServer().overworld());
        CompoundTag v = new CompoundTag();
        v.putInt("x", c.getX()); v.putInt("y", c.getY()); v.putInt("z", c.getZ()); v.putInt("owner", owner);
        villages(d).add(v);
        save(l, d);
    }

    /** faction: 0 교단 성채, 1 왕국 도시, 2 평원 마을, 3 도적 소굴 */
    static boolean create(ServerLevel l, BlockPos near, int faction, boolean force) {
        if (l.dimension() != Level.OVERWORLD) return false;
        BlockPos c = ground(l, near.getX(), near.getZ());
        if (!force && !suitable(l, c, 15)) return false;
        Block floor = new Block[]{Blocks.STONE, Blocks.SMOOTH_SANDSTONE, Blocks.COARSE_DIRT, Blocks.PACKED_MUD}[faction];
        Block wall = new Block[]{Blocks.STONE_BRICKS, Blocks.CUT_SANDSTONE, Blocks.STRIPPED_OAK_LOG, Blocks.SPRUCE_LOG}[faction];
        Block roof = new Block[]{Blocks.DEEPSLATE_TILES, Blocks.RED_SANDSTONE, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS}[faction];
        platform(l, c, 15, floor, wall, faction == 2 ? 1 : 4);
        int[][] spots = {{-12, -12}, {6, -12}, {-12, 6}, {6, 6}};
        for (int[] s : spots) house(l, c.offset(s[0], 0, s[1]), wall, roof);
        set(l, c, Blocks.CAMPFIRE);
        record(l, c, faction);
        populate(l, c, faction);
        return true;
    }

    static Npc.Role soldier(int f) {
        return new Npc.Role[]{Npc.Role.CULT_SOLDIER, Npc.Role.KING_SOLDIER, Npc.Role.GUILD_GUARD, Npc.Role.BANDIT, Npc.Role.MERC}[f];
    }

    static void resident(ServerLevel l, Npc.Role role, BlockPos pos, int faction) {
        Npc n = Mod.NPCS.get(role).spawn(l, pos, MobSpawnType.EVENT);
        if (n == null) return;
        n.faction = faction;
        n.setPersistenceRequired();
        n.restrictTo(pos, 14);
    }

    static void populate(ServerLevel l, BlockPos c, int f) {
        for (int i = 0; i < 3; i++) resident(l, soldier(f), c.offset(i * 2 - 2, 0, 3), f);
        Npc.Role[] captains = {Npc.Role.CULT_CAPTAIN, Npc.Role.KING_CAPTAIN, Npc.Role.GUILD_CAPTAIN, Npc.Role.BOSS};
        resident(l, captains[f], c.offset(0, 0, -3), f);
        if (f == 3) return;
        for (int i = 0; i < 3; i++) resident(l, Npc.Role.VILLAGER, c.offset(i * 2 - 2, 0, 6), f);
        resident(l, Npc.Role.WEAPON_MERCHANT, c.offset(-9, 0, -5), f);
        resident(l, Npc.Role.LIMB_MERCHANT, c.offset(9, 0, -5), f);
        resident(l, Npc.Role.FOOD_MERCHANT, c.offset(-9, 0, 4), f);
        resident(l, Npc.Role.MERC, c.offset(9, 0, 4), -1);
    }

    static boolean buildBase(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        BlockPos c = ground(l, p.getBlockX(), p.getBlockZ());
        if (l.dimension() != Level.OVERWORLD || !suitable(l, c, 8)) { Mod.msg(p, "평평한 자연 지형에서만 지을 수 있다."); return false; }
        platform(l, c, 9, Blocks.SPRUCE_PLANKS, Blocks.COBBLESTONE_WALL, 2);
        house(l, c.offset(-7, 0, 2), Blocks.STRIPPED_SPRUCE_LOG, Blocks.DARK_OAK_PLANKS);
        set(l, c.offset(3, 0, 4), Blocks.FURNACE);
        set(l, c.offset(4, 0, 4), Blocks.CHEST);
        set(l, c.offset(5, 0, 4), Blocks.ANVIL);
        set(l, c.offset(0, 0, -4), Blocks.CAMPFIRE);
        record(l, c, 4);
        for (int i = 0; i < 2; i++) resident(l, Npc.Role.MERC, c.offset(i * 3, 0, -2), 4);
        return true;
    }

    static int nearest(ListTag list, BlockPos p, int range) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag v = list.getCompound(i);
            if (Math.abs(v.getInt("x") - p.getX()) < range && Math.abs(v.getInt("z") - p.getZ()) < range) return i;
        }
        return -1;
    }

    static BlockPos pos(CompoundTag v) { return new BlockPos(v.getInt("x"), v.getInt("y"), v.getInt("z")); }

    static boolean capture(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        CompoundTag d = data(p.server.overworld());
        ListTag list = villages(d);
        int i = nearest(list, p.blockPosition(), 20);
        if (i < 0) { Mod.msg(p, "마을 안에서 사용해야 한다."); return false; }
        CompoundTag v = list.getCompound(i);
        int owner = v.getInt("owner");
        if (owner == 4) { Mod.msg(p, "이미 내 영토다."); return false; }
        boolean defended = !l.getEntitiesOfClass(Npc.class, p.getBoundingBox().inflate(32),
                n -> n.isAlive() && n.faction == owner && n.getPose() != net.minecraft.world.entity.Pose.SLEEPING
                        && n.role != Npc.Role.VILLAGER && !n.role.merchant()).isEmpty();
        if (defended) { Mod.msg(p, "아직 수비병이 남아 있다."); return false; }
        v.putInt("owner", 4);
        for (Npc n : l.getEntitiesOfClass(Npc.class, new net.minecraft.world.phys.AABB(pos(v)).inflate(32), m -> m.owner == null && (m.role == Npc.Role.VILLAGER || m.role.merchant()))) n.faction = 4;
        save(l, d);
        Mod.rep(p, owner, -30);
        resident(l, Npc.Role.MERC, pos(v).offset(2, 0, 2), 4);
        announce(p.server, "§a[전쟁] " + Mod.FACTIONS[owner] + "의 영토를 점령했다!");
        l.playSound(null, p.blockPosition(), Mod.S_HORN, SoundSource.PLAYERS, 2f, 1f);
        return true;
    }

    static void startWar(ServerLevel any) {
        ServerLevel l = any.getServer().overworld();
        CompoundTag d = data(l);
        ListTag list = villages(d);
        if (list.isEmpty() || d.contains("warEnd")) return;
        int i = l.random.nextInt(list.size());
        CompoundTag v = list.getCompound(i);
        int owner = v.getInt("owner");
        int attacker = l.random.nextInt(4);
        if (attacker == owner) attacker = (attacker + 1) % 4;
        BlockPos c = pos(v);
        if (!l.hasChunkAt(c)) {
            if (l.random.nextBoolean()) v.putInt("owner", attacker);
            announce(l.getServer(), "§6[전쟁] 먼 곳에서 " + Mod.FACTIONS[attacker] + "이(가) 공격했다. 현재 주인: " + Mod.FACTIONS[v.getInt("owner")]);
        } else {
            BlockPos from = c.offset(20, 0, 0);
            for (int n = 0; n < 5; n++) resident(l, soldier(attacker), ground(l, from.getX(), from.getZ() + n * 2 - 4), attacker);
            for (Npc n : l.getEntitiesOfClass(Npc.class, new net.minecraft.world.phys.AABB(c).inflate(32), m -> m.owner == null)) n.clearRestriction();
            d.putLong("warEnd", l.getGameTime() + 2400);
            d.putInt("warAt", i);
            d.putInt("warBy", attacker);
            announce(l.getServer(), "§c[전쟁] " + Mod.FACTIONS[attacker] + " → " + Mod.FACTIONS[owner] + " 영토 (" + c.getX() + ", " + c.getZ() + ") 습격!");
            l.playSound(null, from, Mod.S_HORN, SoundSource.HOSTILE, 4f, 0.8f);
            l.sendParticles(ParticleTypes.LARGE_SMOKE, c.getX(), c.getY() + 3, c.getZ(), 60, 4, 2, 4, 0.02);
        }
        save(l, d);
    }

    static void endWar(ServerLevel l, CompoundTag d) {
        ListTag list = villages(d);
        int i = d.getInt("warAt"), attacker = d.getInt("warBy");
        d.remove("warEnd");
        if (i >= list.size()) return;
        CompoundTag v = list.getCompound(i);
        int owner = v.getInt("owner");
        var box = new net.minecraft.world.phys.AABB(pos(v)).inflate(40);
        int a = l.getEntitiesOfClass(Npc.class, box, n -> n.isAlive() && n.faction == attacker).size();
        int b = l.getEntitiesOfClass(Npc.class, box, n -> n.isAlive() && n.faction == owner && !n.role.merchant() && n.role != Npc.Role.VILLAGER).size();
        if (l.hasChunkAt(pos(v)) && a > b) v.putInt("owner", attacker);
        announce(l.getServer(), "§6[전쟁 종료] 현재 주인: " + Mod.FACTIONS[v.getInt("owner")]);
    }

    static void tick(MinecraftServer server) {
        ServerLevel l = server.overworld();
        long time = l.getGameTime();
        if (time % 100 != 0) return;
        CompoundTag d = data(l);
        if (d.contains("warEnd") && time >= d.getLong("warEnd")) endWar(l, d);
        if (time - d.getLong("day") >= 24000) {
            d.putLong("day", time);
            int mine = 0;
            for (int i = 0; i < villages(d).size(); i++) if (villages(d).getCompound(i).getInt("owner") == 4) mine++;
            for (ServerPlayer p : server.getPlayerList().getPlayers())
                if (mine > 0) { Mod.data(p).putInt("money", Mod.data(p).getInt("money") + mine * 10); Mod.msg(p, "영토 수입: " + mine * 10); }
            save(l, d);
            startWar(l);
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.serverLevel() != l || Mod.data(p).getInt("race") < 0 || p.isSpectator()) continue;
            var r = l.random;
            double ang = r.nextDouble() * Math.PI * 2;
            int dist = 56 + r.nextInt(32);
            BlockPos at = p.blockPosition().offset((int) (Math.cos(ang) * dist), 0, (int) (Math.sin(ang) * dist));
            if (!l.hasChunkAt(at)) continue;
            if (time % 600 == 0 && nearest(villages(d), at, 220) < 0) create(l, at, r.nextInt(4), false);
            if (time % 2400 == 0 && nearest(villages(d), at, 50) < 0 && !p.isCreative()) {
                BlockPos g = ground(l, at.getX(), at.getZ());
                if (!l.getFluidState(g.below()).isEmpty()) continue;
                int roll = r.nextInt(10);
                if (roll < 4) spawn(l, Npc.Role.BANDIT, g, 3);
                else if (roll < 7) for (int i = 0; i < 3; i++) Mod.BEAST.spawn(l, ground(l, g.getX() + i, g.getZ()), MobSpawnType.EVENT);
                else if (roll < 8) spawn(l, Npc.Role.CARAVAN, g, 1);
                else if (roll < 9) spawn(l, Npc.Role.MERC, g, 1);
                else spawn(l, Npc.Role.BOSS, g, 1);
            }
        }
    }
}
