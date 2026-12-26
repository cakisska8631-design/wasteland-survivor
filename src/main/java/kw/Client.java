package kw;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

public class Client implements ClientModInitializer {
    static CompoundTag data = new CompoundTag();

    static KeyMapping key(String id, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyMapping("key.kw." + id, InputConstants.Type.KEYSYM, code, "key.categories.kw"));
    }

    static void send(String a, int n) { ClientPlayNetworking.send(new Mod.Act(a, n)); }

    @Override
    public void onInitializeClient() {
        KeyMapping body = key("body", GLFW.GLFW_KEY_K), command = key("command", GLFW.GLFW_KEY_G),
                faction = key("faction", GLFW.GLFW_KEY_J), skill = key("skill", GLFW.GLFW_KEY_V);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null) return;
            while (body.consumeClick()) send("open", 0);
            while (faction.consumeClick()) send("open", 1);
            while (command.consumeClick()) send("command", 0);
            while (skill.consumeClick()) send("skill", 0);
        });
        ClientPlayNetworking.registerGlobalReceiver(Mod.Sync.TYPE, (payload, ctx) -> ctx.client().execute(() -> {
            data = payload.data();
            String open = data.getString("open");
            if (!open.isEmpty()) ctx.client().setScreen(new Panel(open, data.getInt("arg")));
        }));
        HudRenderCallback.EVENT.register((g, delta) -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || !data.contains("p0")) return;
            int y = g.guiHeight() - 70;
            g.fill(6, y, 112, y + 6, 0xAA000000);
            g.fill(7, y + 1, 7 + data.getInt("stamina") * 104 / 100, y + 5, 0xFFE8A030);
            g.drawString(mc.font, "기력  동전 " + data.getInt("money"), 6, y - 11, 0xFFFFFF);
            // 부위 상태 인형
            int[][] r = {{14, 0, 8, 8}, {12, 9, 12, 8}, {12, 18, 12, 6}, {6, 9, 5, 14}, {25, 9, 5, 14}, {12, 25, 5, 14}, {19, 25, 5, 14}};
            for (int i = 0; i < 7; i++)
                g.fill(6 + r[i][0], y - 54 + r[i][1], 6 + r[i][0] + r[i][2], y - 54 + r[i][1] + r[i][3], color(i));
            if (data.getInt("bleed") > 0) g.drawString(mc.font, "출혈!", 42, y - 30, 0xFF4040);
        });
        TooltipComponentCallback.EVENT.register(c -> c instanceof Things.Big b ? new BigName(b.title()) : null);
        for (Npc.Role role : Npc.Role.values())
            EntityRendererRegistry.register(Mod.NPCS.get(role), ctx -> new NpcRenderer(ctx, role));
        EntityModelLayerRegistry.registerModelLayer(BeastModel.LAYER, BeastModel::create);
        EntityRendererRegistry.register(Mod.BEAST, BeastRenderer::new);
    }

    static int color(int part) {
        if (data.getBoolean("lost" + part)) return 0xFF202020;
        if (data.getInt("pro" + part) > 0) return 0xFF70A8C8;
        int hp = data.getInt("p" + part);
        return hp > 70 ? 0xFF50B050 : hp > 30 ? 0xFFD0B030 : 0xFFC03030;
    }

    record BigName(String title) implements ClientTooltipComponent {
        @Override public int getHeight() { return 18; }
        @Override public int getWidth(Font font) { return font.width(title) * 3 / 2; }
        @Override public void renderImage(Font font, int x, int y, GuiGraphics g) {
            g.pose().pushPose();
            g.pose().translate(x, y + 1, 0);
            g.pose().scale(1.5f, 1.5f, 1);
            g.drawString(font, title, 0, 0, 0xFFC860);
            g.pose().popPose();
        }
    }

    static class Panel extends Screen {
        final String kind; final int arg;
        int left, top;
        static final int W = 300, H = 220;
        Panel(String kind, int arg) { super(Component.literal(kind)); this.kind = kind; this.arg = arg; }
        @Override public boolean isPauseScreen() { return false; }

        void button(String text, int x, int y, int w, Runnable run) {
            addRenderableWidget(Button.builder(Component.literal(text), b -> run.run()).bounds(x, y, w, 18).build());
        }

        @Override protected void init() {
            left = (width - W) / 2;
            top = (height - H) / 2;
            if (kind.equals("race"))
                for (int i = 0; i < 4; i++) {
                    int race = i;
                    button(Mod.RACES[i], left + 12, top + 36 + i * 42, 70, () -> { send("race", race); onClose(); });
                }
            if (kind.equals("body"))
                for (int i = 3; i < 7; i++) {
                    int part = i;
                    if (data.getInt("pro" + i) > 0) button("해제", left + 112, top + 26 + i * 16, 36, () -> send("unequip", part));
                }
            if (kind.equals("shop")) {
                Shop.Good[] goods = Shop.stock(arg);
                for (int i = 0; i < goods.length; i++) {
                    int n = arg * 100 + i, y = top + 32 + i * 22;
                    button("구매 " + Shop.price(data, goods[i].price()), left + 170, y, 56, () -> send("buy", n));
                    button("판매 " + goods[i].price() / 2, left + 232, y, 56, () -> send("sell", n));
                }
            }
        }

        @Override public void renderBackground(GuiGraphics g, int mx, int my, float dt) {
            super.renderBackground(g, mx, my, dt);
            g.fill(left - 3, top - 3, left + W + 3, top + H + 3, 0xFF8A6B45);
            g.fill(left, top, left + W, top + H, 0xF0231C15);
            g.fill(left, top, left + W, top + 22, 0xFF4A3724);
        }

        void text(GuiGraphics g, String s, int x, int y, int color) { g.drawString(font, s, left + x, top + y, color); }

        @Override public void render(GuiGraphics g, int mx, int my, float dt) {
            super.render(g, mx, my, dt);
            switch (kind) {
                case "race" -> {
                    text(g, "종족 선택 (한 번 고르면 유지)", 10, 7, 0xFFD890);
                    String[][] info = {{"성장 1.5배, 가격 15% 할인", "특별한 강점 없음"}, {"체력 +3칸, 왕국 평판 +30", "느리고 허기가 빨리 짐"},
                            {"빠름, 독 면역", "머리 방어구 불가, 교단 적대"}, {"출혈, 허기 없음", "수리 키트로 치료, 교단 적대"}};
                    for (int i = 0; i < 4; i++) { text(g, info[i][0], 92, 36 + i * 42, 0x90E090); text(g, info[i][1], 92, 48 + i * 42, 0xE09090); }
                }
                case "body" -> {
                    text(g, "몸 상태 / 능력치", 10, 7, 0xFFD890);
                    for (int i = 0; i < 7; i++) {
                        String state = data.getInt("pro" + i) > 0 ? "의수 " + data.getInt("pro" + i) + "등급" : data.getBoolean("lost" + i) ? "상실" : "" + data.getInt("p" + i);
                        text(g, Mod.PARTS[i] + ": " + state, 12, 31 + i * 16, color(i));
                    }
                    for (int i = 0; i < 5; i++) {
                        int lv = Mod.level(data, Mod.STATS[i]);
                        text(g, Mod.STAT_NAMES[i] + " Lv." + lv, 170, 31 + i * 24, 0xFFFFFF);
                        g.fill(left + 170, top + 42 + i * 24, left + 270, top + 46 + i * 24, 0xFF000000);
                        g.fill(left + 170, top + 42 + i * 24, left + 170 + lv * 2, top + 46 + i * 24, 0xFFE8A030);
                    }
                    int race = data.getInt("race");
                    text(g, "종족: " + (race < 0 ? "-" : Mod.RACES[race]) + "   동전: " + data.getInt("money"), 12, 160, 0xC0C0C0);
                    text(g, "의수는 손에 들고 우클릭해서 장착", 12, 176, 0x909090);
                }
                case "faction" -> {
                    text(g, "세력 관계 / 영토", 10, 7, 0xFFD890);
                    for (int i = 0; i < 4; i++) {
                        int rep = data.getInt("r" + i);
                        text(g, Mod.FACTIONS[i] + "  " + rep + (rep <= -30 ? " (적대)" : rep >= 30 ? " (우호)" : " (중립)"), 12, 30 + i * 14,
                                rep <= -30 ? 0xFF6060 : rep >= 30 ? 0x80E080 : 0xFFFFFF);
                    }
                    var list = data.getList("villages", 10);
                    text(g, "발견된 영토 " + list.size() + "곳 (최근 8곳)", 12, 94, 0xFFD890);
                    for (int i = 0; i < Math.min(8, list.size()); i++) {
                        CompoundTag v = list.getCompound(list.size() - 1 - i);
                        text(g, "X " + v.getInt("x") + "  Z " + v.getInt("z") + " : " + Mod.FACTIONS[v.getInt("owner")], 12, 108 + i * 13, 0xD0D0D0);
                    }
                }
                case "shop" -> {
                    text(g, Npc.Role.values()[arg].title + "   동전 " + data.getInt("money"), 10, 7, 0xFFD890);
                    Shop.Good[] goods = Shop.stock(arg);
                    for (int i = 0; i < goods.length; i++) {
                        var item = Mod.item(goods[i].id());
                        g.renderItem(new net.minecraft.world.item.ItemStack(item), left + 10, top + 33 + i * 22);
                        g.drawString(font, item.getDescription(), left + 32, top + 37 + i * 22, 0xFFFFFF);
                    }
                }
                default -> {}
            }
        }
    }

    static class NpcRenderer extends HumanoidMobRenderer<Npc, HumanoidModel<Npc>> {
        final ResourceLocation texture;
        NpcRenderer(EntityRendererProvider.Context ctx, Npc.Role role) {
            super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5f);
            texture = Mod.rl("textures/entity/" + role.id + ".png");
        }
        @Override public ResourceLocation getTextureLocation(Npc e) { return texture; }
    }

    static class BeastModel extends HierarchicalModel<Beast> {
        static final ModelLayerLocation LAYER = new ModelLayerLocation(Mod.rl("bone_beast"), "main");
        final ModelPart root, head;
        final ModelPart[] legs = new ModelPart[4];
        BeastModel(ModelPart root) {
            this.root = root;
            head = root.getChild("head");
            for (int i = 0; i < 4; i++) legs[i] = root.getChild("leg" + i);
        }
        static LayerDefinition create() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition r = mesh.getRoot();
            r.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -4, -7, 8, 8, 14)
                    .texOffs(44, 0).addBox(-1, -7, -5, 2, 3, 2).addBox(-1, -7, -1, 2, 3, 2).addBox(-1, -7, 3, 2, 3, 2), PartPose.offset(0, 14, 0));
            r.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 22).addBox(-3, -3, -7, 6, 6, 7)
                    .texOffs(26, 22).addBox(-2, 3, -7, 4, 2, 5).texOffs(44, 6).addBox(-4, -6, -3, 2, 4, 2).addBox(2, -6, -3, 2, 4, 2), PartPose.offset(0, 13, -7));
            int[][] at = {{-3, -5}, {3, -5}, {-3, 5}, {3, 5}};
            for (int i = 0; i < 4; i++)
                r.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(0, 36).addBox(-1.5f, 0, -1.5f, 3, 8, 3), PartPose.offset(at[i][0], 16, at[i][1]));
            return LayerDefinition.create(mesh, 64, 64);
        }
        @Override public ModelPart root() { return root; }
        @Override public void setupAnim(Beast e, float swing, float amount, float age, float yaw, float pitch) {
            head.yRot = yaw * Mth.DEG_TO_RAD;
            head.xRot = pitch * Mth.DEG_TO_RAD;
            for (int i = 0; i < 4; i++) legs[i].xRot = Mth.cos(swing * 0.66f + (i == 0 || i == 3 ? 0 : Mth.PI)) * 1.3f * amount;
        }
    }

    static class BeastRenderer extends MobRenderer<Beast, BeastModel> {
        BeastRenderer(EntityRendererProvider.Context ctx) { super(ctx, new BeastModel(ctx.bakeLayer(BeastModel.LAYER)), 0.5f); }
        @Override public ResourceLocation getTextureLocation(Beast e) { return Mod.rl("textures/entity/bone_beast.png"); }
    }
}
