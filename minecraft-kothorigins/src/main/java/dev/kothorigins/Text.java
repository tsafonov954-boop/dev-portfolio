package dev.kothorigins;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.List;

/** Turns "&6Blaze" style strings from the config into Adventure components. */
final class Text {
    private static final LegacyComponentSerializer AMP = LegacyComponentSerializer.legacyAmpersand();

    private Text() {}

    static Component of(String raw) {
        return AMP.deserialize(raw == null ? "" : raw);
    }

    /** For item names and lore: no forced italics. */
    static Component item(String raw) {
        return of(raw).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    static List<Component> items(List<String> raw) {
        return raw.stream().map(Text::item).toList();
    }
}
