package fr.mangavoice.app;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only explicit user input reaches this parser. Model output is always plain text. */
final class BakaCommand {
    enum Kind { HELP, TIME, DATE, SETTINGS, APPS, MANGA, DIAL, SMS, EMAIL, INVALID, QUESTION }

    private static final Pattern COMMAND = Pattern.compile("^(\\S+)\\s+(.+)$");
    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9._+-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+");
    private static final Pattern PHONE = Pattern.compile("\\+?[0-9]{3,15}");
    static final int MAX_INPUT = 1000;
    final Kind kind;
    final String target;
    final String body;

    private BakaCommand(Kind kind, String target, String body) {
        this.kind = kind;
        this.target = target;
        this.body = body;
    }

    private static BakaCommand simple(Kind kind) {
        return new BakaCommand(kind, "", "");
    }

    static String normalized(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
    }

    static BakaCommand parse(String input) {
        if (input == null || input.trim().isEmpty() || input.length() > MAX_INPUT
                || input.matches("(?s).*[\\p{Cc}\\p{Cf}].*")) return simple(Kind.INVALID);
        String value = input.trim();
        switch (normalized(value).replaceFirst("[?.!]+$", "").trim()) {
            case "aide": case "bonjour": return simple(Kind.HELP);
            case "heure": case "quelle heure est-il": case "quelle heure est il": return simple(Kind.TIME);
            case "date": case "quel jour sommes-nous": return simple(Kind.DATE);
            case "reglages": case "parametres": return simple(Kind.SETTINGS);
            case "mangavoice": case "manga voice": return simple(Kind.MANGA);
            case "ouvre": case "ouvrir": case "cherche": case "appelle": case "appeler":
            case "sms": case "e-mail": case "email": case "mail": return simple(Kind.INVALID);
        }
        Matcher match = COMMAND.matcher(value);
        if (!match.matches()) return simple(Kind.QUESTION);
        String argument = match.group(2).trim();
        switch (normalized(match.group(1))) {
            case "ouvre": case "ouvrir": case "cherche":
                String name = normalized(argument);
                if (name.equals("reglages") || name.equals("parametres")) return simple(Kind.SETTINGS);
                if (name.equals("mangavoice") || name.equals("manga voice")) return simple(Kind.MANGA);
                return name.isEmpty() ? simple(Kind.INVALID) : new BakaCommand(Kind.APPS, name, "");
            case "appelle": case "appeler":
                String number = argument.replaceAll("[ .()-]", "");
                if (PHONE.matcher(number).matches()) return new BakaCommand(Kind.DIAL, number, "");
                return simple(Kind.INVALID);
            case "sms":
                return draft(Kind.SMS, argument, PHONE);
            case "mail": case "email": case "e-mail":
                return draft(Kind.EMAIL, argument, EMAIL);
            default: return simple(Kind.QUESTION);
        }
    }

    private static BakaCommand draft(Kind kind, String argument, Pattern targetPattern) {
        String[] parts = argument.split("\\s+", 2);
        if (!targetPattern.matcher(parts[0]).matches() || parts[0].length() > 254) {
            return simple(Kind.INVALID);
        }
        return new BakaCommand(kind, parts[0], parts.length > 1 ? parts[1] : "");
    }
}
