package com.dynamika.buildwise.identity.model;

import com.dynamika.buildwise.identity.enums.LinkPurpose;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Un lien à usage unique pour choisir son mot de passe, gardé dans la ligne de l'utilisateur.
 * hash : l'empreinte SHA-256 du jeton, jamais le jeton ; lire la base ne permet pas d'ouvrir un compte.
 * Un hachage lent (bcrypt) n'apporterait rien : le jeton est fait de 32 octets au hasard, pas choisi par quelqu'un.
 */
@Embeddable
public record PasswordLink(
        @Column(name = "link_hash", length = 64, unique = true) String hash,
        @Enumerated(EnumType.STRING) @Column(name = "link_purpose") LinkPurpose purpose,
        @Column(name = "link_created_at") Instant createdAt,
        @Column(name = "link_expires_at") Instant expiresAt) {

    private static final SecureRandom RANDOM = new SecureRandom();

    public static PasswordLink of(String token, LinkPurpose purpose, Duration life) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);   // la base garde moins de décimales que Java
        return new PasswordLink(hash(token), purpose, now, now.plus(life));
    }

    /** Déjà utilisé : l'empreinte part, la date reste (un e-mail au plus toutes les 2 minutes). */
    public PasswordLink used() {
        return new PasswordLink(null, purpose, createdAt, expiresAt);
    }

    public Duration life() {
        return Duration.between(createdAt, expiresAt);
    }

    /** 32 octets au hasard, en base64url : 43 caractères, sans rien à échapper dans une adresse. */
    public static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);   // SHA-256 existe dans tout Java
        }
    }
}
