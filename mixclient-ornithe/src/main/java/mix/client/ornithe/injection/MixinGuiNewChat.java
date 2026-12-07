package mix.client.ornithe.injection;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import mix.client.ornithe.MixLite;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Chat hooks combining Clear Chat BG, AutoGG, Kill Sounds, and OneClient
 * ChatTweaks / Chatting / ChatBlock (Timestamps, Compact Duplicate Chat, Spam Filter).
 */
@Mixin(GuiNewChat.class)
public abstract class MixinGuiNewChat {

    @Unique
    private static final DateTimeFormatter MIXCLIENT_TS_24 = DateTimeFormatter.ofPattern("HH:mm");
    @Unique
    private static final DateTimeFormatter MIXCLIENT_TS_12 = DateTimeFormatter.ofPattern("hh:mm a");
    @Unique
    private String mixclient$lastRawLine = "";
    @Unique
    private int mixclient$dupCount = 1;

    @Redirect(
            method = "drawChat",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiNewChat;drawRect(IIIII)V")
    )
    private void mixclient$clearChatBg(int left, int top, int right, int bottom, int color) {
        if (MixLite.get().isEnabled(MixLite.Module.CHAT_CLEAR_BG)
                && (mix.client.ornithe.mods.ForgeModules.chatBg == null || !mix.client.ornithe.mods.ForgeModules.chatBg.get())) {
            return;
        }
        Gui.drawRect(left, top, right, bottom, color);
    }

    @Inject(method = "printChatMessage", at = @At("HEAD"), cancellable = true)
    private void mixclient$chatFilterAndEvents(IChatComponent chatComponent, CallbackInfo ci) {
        if (chatComponent == null) return;
        String raw = chatComponent.getUnformattedText();
        MixLite.get().onChatMessage(raw);
        mix.client.ornithe.hud.HudUtilitySuite.maybeTranslateChat(raw);
        if (MixLite.get().isEnabled(MixLite.Module.CHAT_FILTER) && raw != null) {
            String low = raw.toLowerCase(Locale.ROOT);
            if (low.contains("joined the lobby!") || low.contains("mystery box!")
                    || low.contains("found a 5-star") || low.contains("spooked into the lobby")) {
                ci.cancel();
            }
        }
    }

    @ModifyVariable(method = "printChatMessageWithOptionalDeletion", at = @At("HEAD"), argsOnly = true)
    private IChatComponent mixclient$enhanceChatComponent(IChatComponent component) {
        if (component == null) return null;
        String raw = component.getUnformattedText();
        IChatComponent out = component;

        if (MixLite.get().isEnabled(MixLite.Module.COMPACT_CHAT) && raw != null && !raw.trim().isEmpty()) {
            if (raw.equals(mixclient$lastRawLine)) {
                mixclient$dupCount++;
                IChatComponent copy = out.createCopy();
                copy.appendText(" \u00A77[x" + mixclient$dupCount + "]");
                out = copy;
            } else {
                mixclient$lastRawLine = raw;
                mixclient$dupCount = 1;
            }
        }

        if (MixLite.get().isEnabled(MixLite.Module.CHAT_TIMESTAMPS)) {
            DateTimeFormatter fmt = MixLite.get().chatTimestamp24h() ? MIXCLIENT_TS_24 : MIXCLIENT_TS_12;
            IChatComponent prefixed = new ChatComponentText("\u00A78[" + LocalTime.now().format(fmt) + "] \u00A7r");
            prefixed.appendSibling(out);
            out = prefixed;
        }
        return out;
    }
}
