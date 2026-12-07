package dev.kysmod;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class KysCommands {
    private static final long REQUEST_TIMEOUT_MS = 60_000;
    private static final String SERVER_NAME = "Server";
    /** Request key for non-player senders. Player names cannot contain '-', so it never collides. */
    private static final String SERVER_KEY = "-server";

    /** target UUID -> (lowercase requester name -> request). */
    private static final Map<UUID, Map<String, Request>> PENDING = new ConcurrentHashMap<>();

    private record Request(String requesterName, boolean fromServer, long expiresAt) {
        boolean expired() {
            return System.currentTimeMillis() > expiresAt;
        }
    }

    private KysCommands() {}

    static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();

        d.register(Commands.literal("kms")
                .executes(ctx -> {
                    ctx.getSource().getPlayerOrException().kill();
                    return 1;
                }));

        d.register(Commands.literal("kys")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(KysCommands::request)));

        // Targets of the clickable [accept]/[reject] buttons.
        d.register(Commands.literal("kysaccept")
                .then(Commands.argument("requester", StringArgumentType.word())
                        .executes(ctx -> respond(ctx, true))));
        d.register(Commands.literal("kysreject")
                .then(Commands.argument("requester", StringArgumentType.word())
                        .executes(ctx -> respond(ctx, false))));
    }

    private static int request(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        // Players send as themselves; the console, command blocks and RCON send as "Server".
        ServerPlayer requester = ctx.getSource().getPlayer();
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");

        if (target == requester) {
            ctx.getSource().sendFailure(Component.literal("Use /kms to kill yourself."));
            return 0;
        }

        boolean fromServer = requester == null;
        String requesterName = fromServer ? SERVER_NAME : requester.getGameProfile().getName();
        String key = fromServer ? SERVER_KEY : requesterName.toLowerCase(Locale.ROOT);
        PENDING.computeIfAbsent(target.getUUID(), k -> new ConcurrentHashMap<>())
                .put(key, new Request(requesterName, fromServer, System.currentTimeMillis() + REQUEST_TIMEOUT_MS));

        MutableComponent msg = Component.literal(requesterName + " request you to kys ")
                .append(button("[✔accept]", ChatFormatting.GREEN, "/kysaccept " + key, "Accept and die"))
                .append(Component.literal(" "))
                .append(button("[❌reject]", ChatFormatting.RED, "/kysreject " + key, "Reject the request"));
        target.sendSystemMessage(msg);

        ctx.getSource().sendSuccess(
                () -> Component.literal("Sent kys request to " + target.getGameProfile().getName() + "."), false);
        return 1;
    }

    private static int respond(CommandContext<CommandSourceStack> ctx, boolean accept) throws CommandSyntaxException {
        ServerPlayer target = ctx.getSource().getPlayerOrException();
        String requesterArg = StringArgumentType.getString(ctx, "requester");

        Map<String, Request> requests = PENDING.get(target.getUUID());
        Request req = requests == null ? null : requests.remove(requesterArg.toLowerCase(Locale.ROOT));
        if (requests != null && requests.isEmpty()) {
            PENDING.remove(target.getUUID(), requests);
        }
        if (req == null || req.expired()) {
            ctx.getSource().sendFailure(Component.literal("No pending kys request from " + requesterArg + "."));
            return 0;
        }

        String targetName = target.getGameProfile().getName();
        if (accept) {
            Component deathMessage = Component.literal(req.requesterName() + " tell " + targetName + " to kys and they do");
            target.hurt(new KysDamageSource(target, deathMessage), Float.MAX_VALUE);
        } else {
            Component rejected = Component.literal(targetName + " rejected your kys request.").withStyle(ChatFormatting.RED);
            if (req.fromServer()) {
                ctx.getSource().getServer().sendSystemMessage(rejected);
            } else {
                ServerPlayer requester = ctx.getSource().getServer().getPlayerList().getPlayerByName(req.requesterName());
                if (requester != null) {
                    requester.sendSystemMessage(rejected);
                }
            }
            ctx.getSource().sendSuccess(() -> Component.literal("Rejected kys request from " + req.requesterName() + "."), false);
        }
        return 1;
    }

    private static Component button(String text, ChatFormatting color, String command, String hover) {
        return Component.literal(text).withStyle(Style.EMPTY
                .withColor(color)
                .withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(hover))));
    }

    /**
     * Uses the vanilla generic_kill damage type (same as /kill: bypasses armor, totems, creative)
     * but carries a literal death message, so clients without the mod render it correctly.
     */
    private static final class KysDamageSource extends DamageSource {
        private final Component deathMessage;

        KysDamageSource(ServerPlayer victim, Component deathMessage) {
            super(victim.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.GENERIC_KILL));
            this.deathMessage = deathMessage;
        }

        @Override
        public Component getLocalizedDeathMessage(LivingEntity killed) {
            return deathMessage;
        }
    }
}
