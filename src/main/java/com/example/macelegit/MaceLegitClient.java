package com.example.macelegit;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;

import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import org.lwjgl.glfw.GLFW;

public class MaceLegitClient implements ClientModInitializer {
    private KeyBinding menuKey;

    @Override
    public void onInitializeClient() {
        KeyBinding.Category category = KeyBinding.Category.create(
                Identifier.of("macelegit", "main")
        );

        menuKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding(
                        "key.macelegit.menu",
                        InputUtil.Type.KEYSYM,
                        GLFW.GLFW_KEY_C,
                        category
                )
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new MaceScreen());
                }
            }

            MaceLogic.tick(client);
        });
    }
}

class MaceScreen extends Screen {
    MaceScreen() {
        super(Text.literal("Mace Legit"));
    }

    private static Text label(String name, boolean enabled) {
        return Text.literal(name + ": " + (enabled ? "ON" : "OFF"));
    }

    @Override
    protected void init() {
        int x = width / 2 - 100;
        int y = height / 2 - 35;

        addDrawableChild(ButtonWidget.builder(
                label("Mace Legit", Config.maceLegit),
                button -> {
                    Config.maceLegit = !Config.maceLegit;
                    button.setMessage(label("Mace Legit", Config.maceLegit));
                }
        ).dimensions(x, y, 200, 20).build());

        addDrawableChild(ButtonWidget.builder(
                Text.literal("Settings"),
                button -> client.setScreen(new SettingsScreen())
        ).dimensions(x, y + 25, 200, 20).build());

        addDrawableChild(ButtonWidget.builder(
                Text.literal("Done"),
                button -> close()
        ).dimensions(x, y + 50, 200, 20).build());
    }

    static class SettingsScreen extends Screen {
        SettingsScreen() {
            super(Text.literal("Mace Legit Settings"));
        }

        @Override
        protected void init() {
            int x = width / 2 - 100;
            int y = height / 2 - 35;

            addDrawableChild(ButtonWidget.builder(
                    label("Players", Config.players),
                    button -> {
                        Config.players = !Config.players;
                        button.setMessage(label("Players", Config.players));
                    }
            ).dimensions(x, y, 200, 20).build());

            addDrawableChild(ButtonWidget.builder(
                    label("Mobs", Config.mobs),
                    button -> {
                        Config.mobs = !Config.mobs;
                        button.setMessage(label("Mobs", Config.mobs));
                    }
            ).dimensions(x, y + 25, 200, 20).build());

            addDrawableChild(ButtonWidget.builder(
                    Text.literal("Back"),
                    button -> client.setScreen(new MaceScreen())
            ).dimensions(x, y + 50, 200, 20).build());
        }
    }
}

class MaceLogic {
    private static int previousSlot = -1;

    static void tick(MinecraftClient mc) {
        ClientPlayerEntity player = mc.player;

        if (player == null || mc.world == null || mc.interactionManager == null) {
            previousSlot = -1;
            return;
        }

        if (!Config.maceLegit || mc.currentScreen != null
                || !player.isGliding() || player.getVelocity().y >= -0.2) {
            restoreSlot(player);
            return;
        }

        LivingEntity target = findTarget(mc, player);
        if (target == null) {
            restoreSlot(player);
            return;
        }

        int maceSlot = findMace(player);
        if (maceSlot == -1) {
            restoreSlot(player);
            return;
        }

        if (player.getInventory().getSelectedSlot() != maceSlot) {
            if (previousSlot == -1) {
                previousSlot = player.getInventory().getSelectedSlot();
            }
            player.getInventory().setSelectedSlot(maceSlot);
        }

        aimAt(player, target);

        if (player.distanceTo(target) <= Config.reach
                && player.getAttackCooldownProgress(0.5f) >= 0.95f) {
            mc.interactionManager.attackEntity(player, target);
            player.swingHand(Hand.MAIN_HAND);
            restoreSlot(player);
        }
    }

    private static LivingEntity findTarget(
            MinecraftClient mc, ClientPlayerEntity player
    ) {
        LivingEntity best = null;
        double bestDistance = Config.range * Config.range;

        for (Entity entity : mc.world.getEntities()) {
            if (entity == player || !(entity instanceof LivingEntity living)
                    || !living.isAlive()) {
                continue;
            }

            if (entity instanceof PlayerEntity targetPlayer) {
                if (!Config.players || targetPlayer.isSpectator()) {
                    continue;
                }
            } else if (!(entity instanceof MobEntity) || !Config.mobs) {
                continue;
            }

            double distance = player.squaredDistanceTo(entity);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = living;
            }
        }

        return best;
    }

    private static int findMace(ClientPlayerEntity player) {
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getStack(i).isOf(Items.MACE)) {
                return i;
            }
        }
        return -1;
    }

    private static void aimAt(ClientPlayerEntity player, LivingEntity target) {
        Vec3d from = player.getEyePos();
        Vec3d to = target.getPos().add(0, target.getHeight() * 0.5, 0);

        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        double flat = Math.sqrt(dx * dx + dz * dz);

        float yaw = (float) (MathHelper.atan2(dz, dx) * 180.0 / Math.PI) - 90f;
        float pitch = (float) -(MathHelper.atan2(dy, flat) * 180.0 / Math.PI);

        float yawDiff = MathHelper.wrapDegrees(yaw - player.getYaw());
        float pitchDiff = pitch - player.getPitch();

        player.setYaw(player.getYaw()
                + MathHelper.clamp(yawDiff, -Config.rotSpeed, Config.rotSpeed));

        player.setPitch(MathHelper.clamp(
                player.getPitch()
                        + MathHelper.clamp(pitchDiff, -Config.rotSpeed, Config.rotSpeed),
                -90f, 90f
        ));
    }

    private static void restoreSlot(ClientPlayerEntity player) {
        if (previousSlot != -1) {
            player.getInventory().setSelectedSlot(previousSlot);
            previousSlot = -1;
        }
    }
                          }
