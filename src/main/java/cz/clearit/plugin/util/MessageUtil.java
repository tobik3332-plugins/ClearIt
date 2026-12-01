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

    public record TimeLabels(
            String secondSingular,
            String secondFew,
            String secondMany,
            String minuteSingular,
            String minuteFew,
            String minuteMany,
            String hourSingular,
            String hourFew,
            String hourMany
    ) {
        public static TimeLabels defaults() {
            return new TimeLabels(
                    "sekunda", "sekundy", "sekund",
                    "minuta", "minuty", "minut",
                    "hodina", "hodiny", "hodin"
            );
        }

        public String pluralizeSeconds(int amount) {
            return pluralize(amount, secondSingular, secondFew, secondMany);
        }

        public String pluralizeMinutes(int amount) {
            return pluralize(amount, minuteSingular, minuteFew, minuteMany);
        }

        public String pluralizeHours(int amount) {
            return pluralize(amount, hourSingular, hourFew, hourMany);
        }

        private static String pluralize(int amount, String singular, String few, String many) {
            int abs = Math.abs(amount);
            if (abs == 1) {
                return singular;
            }
            if (abs >= 2 && abs <= 4) {
                return few;
            }
            return many;
        }
    }

    private MessageUtil() {
    }

    public static Component parse(String raw, Integer removedAmount, Integer remainingSeconds) {
        return parse(raw, removedAmount, remainingSeconds, null, TimeLabels.defaults());
    }

    public static Component parse(String raw, Integer removedAmount, Integer remainingSeconds, String worldName, TimeLabels timeLabels) {
        if (raw == null || raw.isEmpty()) {
            return Component.empty();
        }

        TimeLabels labels = (timeLabels != null) ? timeLabels : TimeLabels.defaults();
        String processed = raw;

        if (worldName != null) {
            processed = processed.replace("+world", worldName);
        }
        if (removedAmount != null) {
            processed = processed.replace("+RemoveAmount", String.valueOf(removedAmount));
        }
        if (remainingSeconds != null) {
            int sec = Math.max(0, remainingSeconds);
            int mins = sec / 60;
            int hrs = sec / 3600;

            String formattedDynamicTime;
            String unitWord;
            int unitValue;

            if (sec >= 3600 && sec % 3600 == 0) {
                unitValue = hrs;
                unitWord = labels.pluralizeHours(hrs);
                formattedDynamicTime = hrs + " " + unitWord;
            } else if (sec >= 60 && sec % 60 == 0) {
                unitValue = mins;
                unitWord = labels.pluralizeMinutes(mins);
                formattedDynamicTime = mins + " " + unitWord;
            } else {
                unitValue = sec;
                unitWord = labels.pluralizeSeconds(sec);
                formattedDynamicTime = sec + " " + unitWord;
            }

            processed = processed
                    .replace("+remaining-time", formattedDynamicTime)
                    .replace("+remaining-unit", unitWord)
                    .replace("+remaining-minutes", String.valueOf(mins))
                    .replace("+remaining-hours", String.valueOf(hrs))
                    .replace("+remaining", String.valueOf(unitValue));
        }

        Matcher hexMatcher = HEX_AMPERSAND_PATTERN.matcher(processed);
        processed = hexMatcher.replaceAll("<#$1>");

        if (containsMiniMessageTag(processed)) {
            Component miniParsed = MINI_MESSAGE.deserialize(processed);
            return LEGACY_SERIALIZER.deserialize(LEGACY_SERIALIZER.serialize(miniParsed).replace('§', '&'));
        }

        return LEGACY_SERIALIZER.deserialize(processed);
    }

    private static boolean containsMiniMessageTag(String text) {
        return text.indexOf('<') != -1 && text.indexOf('>') > text.indexOf('<');
    }
}
