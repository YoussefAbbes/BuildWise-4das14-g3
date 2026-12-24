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
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * Les e-mails de BuildWise. Envoyer est facultatif : un échec donne une ligne de log et null, jamais une exception.
 * Un identifiant de connexion n'est pas toujours une boîte aux lettres : les domaines internes (…@buildwise.tn, que
 * l'équipe ne possède pas) ne reçoivent jamais rien, le message arriverait chez quelqu'un d'autre.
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
        // le nom vient d'un formulaire : sur une seule ligne, il ne peut pas ajouter de paragraphe au message
        return send(addressOf(user),
                welcome ? "Votre accès à BuildWise" : "Votre mot de passe BuildWise",
                "Bonjour " + user.getFullName().strip().replaceAll("\\s+", " ") + ",",
                welcome ? "Votre compte BuildWise est ouvert. Choisissez votre mot de passe pour vous connecter avec "
                        + user.getEmail() + "."
                        : "Vous pouvez choisir un nouveau mot de passe pour votre compte BuildWise.",
                frontUrl + "/#/acces/" + token,
                "Ce lien est valable " + (hours == 1 ? "1 heure" : hours + " heures") + " et ne sert qu'une fois. "
                        + "Si vous n'avez rien demandé, ignorez ce message.");
    }

    // Cette adresse a été tapée par un inconnu : le message ne reprend rien de la demande, sinon le formulaire
    // servirait à faire écrire n'importe quoi à n'importe qui.
    public void sendRefusal(String email) {
        send(deliverable(email), "Votre demande d'accès à BuildWise", "Bonjour,",
                "Merci de votre intérêt pour BuildWise. Nous ne pouvons pas donner suite à votre demande d'accès.",
                null, "Si vous n'avez rien demandé, ignorez ce message.");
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

    private String send(String to, String subject, String hello, String text, String link, String note) {
        if (to == null) return null;
        try {
            MimeMessageHelper message = new MimeMessageHelper(sender.createMimeMessage(), true, "UTF-8");
            message.setFrom(from);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(plain(hello, text, link, note), html(hello, text, link, note));
            sender.send(message.getMimeMessage());
            return to;
        } catch (MessagingException | RuntimeException e) {
            // le type seulement : le texte de l'erreur peut contenir l'adresse
            log.warn("e-mail non envoyé ({})", e.getClass().getSimpleName());
            return null;
        }
    }

    private static String plain(String hello, String text, String link, String note) {
        return hello + "\n\n" + text + "\n\n" + (link == null ? "" : link + "\n\n") + note + "\n\nBuildWise\n";
    }

    private static String html(String hello, String text, String link, String note) {
        String button = link == null ? "" : """
                <p style="margin:24px 0"><a href="%1$s" style="background:#1f2937;color:#ffffff;padding:12px 20px;\
                border-radius:6px;text-decoration:none;font-weight:bold">Choisir mon mot de passe</a></p>
                <p style="font-size:13px;color:#4b5563">Si le bouton ne marche pas, copiez cette adresse :<br>
                <a href="%1$s" style="color:#1f2937;word-break:break-all">%1$s</a></p>
                """.formatted(escape(link));
        return """
                <!doctype html>
                <html lang="fr"><body style="margin:0;padding:24px;background:#f3f4f6;font-family:Arial,sans-serif;\
                color:#111827">
                <div style="max-width:520px;margin:0 auto;padding:28px;background:#ffffff;border-radius:8px;\
                line-height:1.5">
                <p style="margin-top:0;font-size:20px;font-weight:bold">BuildWise</p>
                <p>%s</p>
                <p>%s</p>
                %s<p style="font-size:13px;color:#4b5563">%s</p>
                </div></body></html>
                """.formatted(escape(hello), escape(text), button, escape(note));
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
