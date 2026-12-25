package com.dynamika.buildwise.identity.mail;

import com.dynamika.buildwise.identity.enums.LinkPurpose;
import com.dynamika.buildwise.identity.model.UserProfile;
import jakarta.mail.MessagingException;
import java.net.IDN;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * Les e-mails de BuildWise. Un échec donne une ligne de log et null, jamais une exception.
 * Rien n'est envoyé aux domaines internes : @buildwise.tn n'appartient pas à l'équipe.
 */
@Component
public class Mailer {
    private static final Logger log = LoggerFactory.getLogger(Mailer.class);

    private final JavaMailSender sender;   // créé par Spring Boot, réglé par spring.mail.*
    private final boolean enabled;
    private final String from;
    private final String frontUrl;
    private final List<String> internalDomains;

    public Mailer(JavaMailSender sender, @Value("${buildwise.mail.enabled}") boolean enabled,
                  @Value("${buildwise.mail.from}") String from, @Value("${buildwise.front.url}") String frontUrl,
                  @Value("${buildwise.mail.internal-domains}") List<String> internalDomains) {
        this.sender = sender;
        this.enabled = enabled;
        this.from = from;
        this.frontUrl = frontUrl;
        this.internalDomains = internalDomains.stream().map(d -> d.strip().toLowerCase(Locale.ROOT))
                .filter(d -> !d.isEmpty()).toList();
    }

    /** Où écrire à cette personne : son adresse personnelle, sinon son e-mail. null : nulle part. */
    public String addressOf(UserProfile user) {
        return deliverable(user.getContactEmail() != null ? user.getContactEmail() : user.getEmail());
    }

    /** Envoie le lien posé sur ce profil ; rend l'adresse utilisée, null si rien n'est parti. */
    public String sendLink(UserProfile user, String token) {
        boolean welcome = user.getLink().purpose() == LinkPurpose.WELCOME;
        long hours = user.getLink().life().toHours();
        return send(addressOf(user), new Message(
                welcome ? "Votre accès à BuildWise" : "Votre mot de passe BuildWise", "field.gif",
                welcome ? "Votre compte est ouvert" : "Nouveau mot de passe", hello(user),
                welcome ? "Choisissez votre mot de passe pour vous connecter avec " + user.getEmail() + "."
                        : "Choisissez un nouveau mot de passe pour " + user.getEmail() + ".",
                "Choisir mon mot de passe", frontUrl + "/#/acces/" + token,
                "Ce lien est valable " + (hours == 1 ? "1 heure" : hours + " heures") + " et ne sert qu'une fois. "
                        + "Si vous n'avez rien demandé, ignorez ce message."));
    }

    /** Prévient la personne que son mot de passe vient de changer : elle seule sait si c'était elle. */
    public void sendChanged(UserProfile user) {
        send(addressOf(user), new Message("Votre mot de passe BuildWise a changé", "check.gif", "Mot de passe changé",
                hello(user), "Le mot de passe de " + user.getEmail() + " vient d'être changé.", null, null,
                "Ce n'était pas vous ? Demandez un nouveau mot de passe sur " + frontUrl
                        + "/#/mot-de-passe puis prévenez votre administrateur."));
    }

    // Cette adresse a été tapée par un inconnu : le message ne reprend rien de la demande, sinon le formulaire
    // servirait à faire écrire n'importe quoi à n'importe qui.
    public void sendRefusal(String email) {
        send(deliverable(email), new Message("Votre demande d'accès à BuildWise", null, "Votre demande d'accès",
                "Bonjour,", "Merci de votre intérêt pour BuildWise. Nous ne pouvons pas donner suite à votre demande.",
                null, null, "Si vous n'avez rien demandé, ignorez ce message."));
    }

    // le nom vient d'un formulaire : sur une seule ligne, il ne peut pas ajouter de paragraphe au message
    private static String hello(UserProfile user) {
        return "Bonjour " + user.getFullName().strip().replaceAll("\\s+", " ") + ",";
    }

    /** L'adresse elle-même, ou null si on ne peut pas ou ne doit pas y écrire. */
    private String deliverable(String address) {
        return enabled && !isInternal(address) ? address : null;
    }

    // IDN : d'autres caractères Unicode peuvent désigner le même domaine. Un domaine illisible ne reçoit rien.
    private boolean isInternal(String address) {
        try {
            String domain = IDN.toASCII(address.substring(address.lastIndexOf('@') + 1)).toLowerCase(Locale.ROOT)
                    .replaceAll("\\.+$", "");
            return internalDomains.stream().anyMatch(d -> domain.equals(d) || domain.endsWith("." + d));
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    /** image, button et link : null quand le message n'en a pas. */
    private record Message(String subject, String image, String title, String hello, String text, String button,
                           String link, String note) {}

    private String send(String to, Message m) {
        if (to == null) return null;
        try {
            MimeMessageHelper message = new MimeMessageHelper(sender.createMimeMessage(), true, "UTF-8");
            message.setFrom(from);
            message.setTo(to);
            message.setSubject(m.subject());
            message.setText(plain(m), html(m));
            // l'image voyage dans le message : elle s'affiche sans rien demander à un serveur
            if (m.image() != null) message.addInline("header", "buildwise.gif", new ClassPathResource("mail/" + m.image()));
            sender.send(message.getMimeMessage());
            return to;
        } catch (MessagingException | RuntimeException e) {
            // le type seulement : le texte de l'erreur peut contenir l'adresse
            log.warn("e-mail non envoyé ({})", e.getClass().getSimpleName());
            return null;
        }
    }

    private static String plain(Message m) {
        return m.hello() + "\n\n" + m.text() + "\n\n" + (m.link() == null ? "" : m.link() + "\n\n") + m.note()
                + "\n\nBuildWise\n";
    }

    // Des tableaux et des styles en ligne : Gmail et Outlook ignorent le reste. Couleurs : la palette du front.
    private static String html(Message m) {
        String image = m.image() == null ? "" : """
                <tr><td style="line-height:0"><img src="cid:header" width="520" alt="BuildWise" \
                style="display:block;width:100%;height:auto;border:0"></td></tr>
                """;
        String button = m.link() == null ? "" : """
                <p style="margin:24px 0 0"><a href="%1$s" style="display:inline-block;background:#12215A;\
                color:#ffffff;padding:13px 22px;border-radius:6px;font-size:15px;font-weight:bold;\
                text-decoration:none">%2$s</a></p>
                <p style="margin:18px 0 0;font-size:12px;line-height:1.5"><a href="%1$s" \
                style="color:#4A5A80;word-break:break-all">%1$s</a></p>
                """.formatted(escape(m.link()), escape(m.button()));
        String note = escape(m.note()).replaceAll("https?://\\S+",
                "<a href=\"$0\" style=\"color:#12215A;font-weight:bold\">$0</a>");
        return """
                <!doctype html>
                <html lang="fr"><body style="margin:0;padding:24px 12px;background:#F4F6FA">
                <table role="presentation" align="center" width="100%%" cellpadding="0" cellspacing="0" \
                style="max-width:520px;margin:0 auto;background:#ffffff;border:1px solid #D6DCE8;border-radius:10px;\
                border-collapse:separate;overflow:hidden;font-family:Figtree,Arial,sans-serif;color:#12215A">
                %s<tr><td style="padding:18px 32px 30px">
                <h1 style="margin:0;font-size:23px;line-height:1.25">%s</h1>
                <p style="margin:12px 0 0;font-size:15px;line-height:1.6;color:#4A5A80">%s<br>%s</p>
                %s<p style="margin:26px 0 0;padding-top:16px;border-top:1px solid #D6DCE8;font-size:13px;\
                line-height:1.55;color:#4A5A80">%s</p>
                </td></tr></table></body></html>
                """.formatted(image, escape(m.title()), escape(m.hello()), escape(m.text()), button, note);
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
