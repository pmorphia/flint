package polymorphia.flint;

import net.minecraft.network.chat.Component;

/** Text with color codes: "&a" green, "&l" bold, "&r" plain, and so on; "&&" is one "&". */
final class Text {
    static Component of(String text) {
        return Component.literal(colored(text));
    }

    static String colored(String text) {
        var out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '&' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                if (code == '&' || "0123456789abcdefklmnor".indexOf(code) >= 0) {
                    out.append(code == '&' ? "&" : "\u00a7" + code);
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    /** "ruby_sword" as people read it: "Ruby Sword". */
    static String title(String id) {
        var out = new StringBuilder();
        for (var word : id.substring(id.indexOf(':') + 1).split("[_/-]+"))
            if (!word.isEmpty())
                out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        return out.toString();
    }
}
