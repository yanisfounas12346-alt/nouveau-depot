package fr.mangavoice.app;

import org.junit.Test;

import static fr.mangavoice.app.BakaCommand.Kind.*;
import static fr.mangavoice.app.BakaCommand.parse;
import static org.junit.Assert.assertEquals;

public class BakaCommandTest {
    @Test public void acceptsFrenchWithOrWithoutAccents() {
        assertEquals(SETTINGS, parse(" OUVRE Réglages ").kind);
        assertEquals(SETTINGS, parse("Parametres").kind);
        assertEquals(HELP, parse("aide !").kind);
        assertEquals(TIME, parse("Quelle heure est-il ?").kind);
        assertEquals(DATE, parse("Quel jour sommes-nous ?").kind);
        assertEquals(MANGA, parse("ouvre Manga Voice").kind);
        BakaCommand search = parse("cherche  TÉLÉPHONE");
        assertEquals(APPS, search.kind);
        assertEquals("telephone", search.target);
    }

    @Test public void onlyKnownCommandsAreExecuted() {
        assertEquals(QUESTION, parse("Raconte-moi une histoire").kind);
        assertEquals(QUESTION, parse("Tu peux ouvrir les réglages ?").kind);
        assertEquals(QUESTION, parse("réglages et compose le 112").kind);
        assertEquals(QUESTION, parse("tel:+33123456789").kind);
        assertEquals(QUESTION, parse("mailbox test").kind);
    }

    @Test public void dialRejectsServiceCodesUriInjectionAndPauseCharacters() {
        BakaCommand call = parse("appelle +33 1 23.45-67.89");
        assertEquals(DIAL, call.kind);
        assertEquals("+33123456789", call.target);
        for (String invalid : new String[]{"*#06#", "1", "123;456", "123?extra", "+331,999",
                "tel:123", "1234567890123456", "++33612345678", "123 puis 456"}) {
            assertEquals(invalid, INVALID, parse("appelle " + invalid).kind);
        }
    }

    @Test public void draftsKeepBodySeparateFromTheSingleRecipient() {
        BakaCommand email = parse("mail Lea+Perso@example.org Où est le café ?");
        assertEquals(EMAIL, email.kind);
        assertEquals("Lea+Perso@example.org", email.target);
        assertEquals("Où est le café ?", email.body);
        BakaCommand sms = parse("SMS +33123456789 Texte ?bcc=123 #2");
        assertEquals(SMS, sms.kind);
        assertEquals("+33123456789", sms.target);
        assertEquals("Texte ?bcc=123 #2", sms.body);
    }

    @Test public void rejectsMalformedSensitiveCommands() {
        for (String input : new String[]{"SMS 01 23 45 67 89", "sms 123,456 texte", "mail",
                "sms *123#", "email a@b.com?bcc=x@y.fr", "mail a@b.com;c@d.com",
                "mail a@b.com Sujet\r\nBcc: other@example.org", "mail a@b.com\u202Eexample.org",
                "sms 123\u0000", "ouvre", "", "a".repeat(1001)}) {
            assertEquals(input, INVALID, parse(input).kind);
        }
    }
}
