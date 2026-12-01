package cz.clearit.plugin.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MessageUtil {

    private static final Pattern HEX_AMPERSAND_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final LegacyComponentSerializer LEGACY_SERIALIZER = LegacyComponentSerializer.builder()
            .character('&')
            .hexCharacter('#')
            .useUnusualXRepeatedCharacterHexFormat()
            .build();
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private MessageUtil() {
    }

    public static Component parse(String raw, Integer removedAmount, Integer remainingSeconds) {
        if (raw == null || raw.isEmpty()) {
            return Component.empty();
        }

        String processed = raw;
        if (removedAmount != null) {
            processed = processed.replace("+RemoveAmount", String.valueOf(removedAmount));
        }
        if (remainingSeconds != null) {
            processed = processed.replace("+remaining", String.valueOf(remainingSeconds));
        }

        // Podpora &#RRGGBB -> <#RRGGBB> pro MiniMessage
        Matcher hexMatcher = HEX_AMPERSAND_PATTERN.matcher(processed);
        processed = hexMatcher.replaceAll("<#$1>");

        // Pokud text obsahuje MiniMessage tagy (<red>, <#ff0000>, <gradient:...>), parsuj přes MiniMessage
        if (containsMiniMessageTag(processed)) {
            Component miniParsed = MINI_MESSAGE.deserialize(processed);
            // Pokud zůstaly legacy & kódy, převedeme je také
            return LEGACY_SERIALIZER.deserialize(LEGACY_SERIALIZER.serialize(miniParsed).replace('§', '&'));
        }

        return LEGACY_SERIALIZER.deserialize(processed);
    }

    private static boolean containsMiniMessageTag(String text) {
        return text.indexOf('<') != -1 && text.indexOf('>') > text.indexOf('<');
    }
}
