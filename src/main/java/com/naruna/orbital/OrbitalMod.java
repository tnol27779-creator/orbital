package com.naruna.orbital;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.*;

public class OrbitalMod implements ModInitializer {
    private static final int DELAY_TICKS = 15; // 0.75초

    private record Task(long due, Runnable action) {}
    private static final List<Task> TASKS = new ArrayList<>();
    private static final Set<String> FIRED = new HashSet<>();
    private static long tick = 0;

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tick++;
            List<Task> ready = TASKS.stream().filter(t -> t.due() <= tick).toList();
            TASKS.removeAll(ready);
            ready.forEach(t -> t.action().run());
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
            return useRod(sp, hand);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> {
            var givef = Commands.literal("givef")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
            for (String type : new String[]{"nuke", "stab"}) {
                givef.then(Commands.literal(type)
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                .executes(c -> give(c, type, 10))
                                .then(Commands.argument("rings", IntegerArgumentType.integer(1, 32))
                                        .executes(c -> give(c, type, IntegerArgumentType.getInteger(c, "rings"))))));
            }
            dispatcher.register(givef);

            var strike = Commands.literal("orbitalstrike")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
            for (String type : new String[]{"nuke", "stab"}) {
                strike.then(Commands.literal(type)
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("y", IntegerArgumentType.integer())
                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                .executes(c -> {
                                    ServerLevel level = c.getSource().getLevel();
                                    BlockPos pos = new BlockPos(
                                            IntegerArgumentType.getInteger(c, "x"),
                                            IntegerArgumentType.getInteger(c, "y"),
                                            IntegerArgumentType.getInteger(c, "z"));
                                    schedule(level, type, pos, 10);
                                    return 1;
                                })))));
            }
            dispatcher.register(strike);
        });
    }

    private static int give(CommandContext<CommandSourceStack> c, String type, int rings) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        int amount = IntegerArgumentType.getInteger(c, "amount");
        for (int i = 0; i < amount; i++) {
            ItemStack rod = new ItemStack(Items.FISHING_ROD);
            rod.set(DataComponents.CUSTOM_NAME, Component.literal(type.equals("nuke") ? "Nuke Shot" : "Stab Shot"));
            rod.set(DataComponents.DAMAGE, rod.getMaxDamage() - 1);
            CompoundTag tag = new CompoundTag();
            tag.putString("orbital_type", type);
            tag.putString("item_uuid", UUID.randomUUID().toString());
            tag.putInt("rings", rings);
            rod.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            if (!player.getInventory().add(rod)) player.drop(rod, false);
        }
        return amount;
    }

    private static InteractionResult useRod(ServerPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (!stack.is(Items.FISHING_ROD) || data == null) return InteractionResult.PASS;
        CompoundTag tag = data.copyTag();
        String type = tag.getStringOr("orbital_type", "");
        String id = tag.getStringOr("item_uuid", "");
        if (type.isEmpty()) return InteractionResult.PASS;

        // 두 번째 우클릭(줄 감기): 낚싯대가 부서짐
        if (FIRED.remove(id)) {
            player.onEquippedItemBroken(Items.FISHING_ROD,
                    hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
            player.setItemInHand(hand, ItemStack.EMPTY);
            return InteractionResult.SUCCESS_SERVER;
        }

        HitResult hit = player.pick(500.0, 0.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.displayClientMessage(Component.literal("No block in crosshair!"), false);
            return InteractionResult.PASS;
        }
        FIRED.add(id);
        schedule(player.level(), type, ((BlockHitResult) hit).getBlockPos(), tag.getIntOr("rings", 10));
        return InteractionResult.PASS; // 찌는 그대로 던져짐
    }

    private static void schedule(ServerLevel level, String type, BlockPos pos, int rings) {
        TASKS.add(new Task(tick + DELAY_TICKS, () -> {
            if (type.equals("nuke")) Strikes.nuke(level, pos, rings);
            else Strikes.stab(level, pos);
        }));
    }
}
