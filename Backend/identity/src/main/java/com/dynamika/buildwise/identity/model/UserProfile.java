package com.dynamika.buildwise.identity.model;

import com.dynamika.buildwise.identity.enums.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;

// Le mot de passe n'est pas ici : il est dans Keycloak.
// DynamicUpdate : seules les colonnes modifiées sont écrites. Sans lui, modifier un nom pendant qu'un lien sert
// réécrirait l'ancien lien, qui marcherait une seconde fois.
@Entity
@DynamicUpdate
@Table(name = "user_profile")
public class UserProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // Id du compte dans Keycloak = champ "sub" des jetons de cet utilisateur.
    @Column(nullable = false, unique = true)
    private String keycloakId;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    /** Côté propriétaire : user_profile.company_id -> company.id. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id")
    private Company company;

    // Où écrire à la personne quand son e-mail de connexion n'a pas de boîte aux lettres ; null : lui écrire à email.
    private String contactEmail;

    /** Son dernier lien pour choisir un mot de passe ; un nouveau remplace l'ancien, donc l'annule. */
    @Embedded
    private PasswordLink link;

    /** true : choisi par la personne. false : compte ouvert sans mot de passe. null : donné par un autre, on ne sait pas. */
    private Boolean passwordChosen;

    public UserProfile() {
    }

    public UUID getId() { return id; }

    public String getKeycloakId() { return keycloakId; }
    public void setKeycloakId(String keycloakId) { this.keycloakId = keycloakId; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public Company getCompany() { return company; }
    public void setCompany(Company company) { this.company = company; }

    public String getContactEmail() { return contactEmail; }
    /** Vide = pas d'adresse. */
    public void setContactEmail(String contactEmail) {
        this.contactEmail = contactEmail == null || contactEmail.isBlank() ? null : contactEmail.strip();
    }

    public PasswordLink getLink() { return link; }
    public void setLink(PasswordLink link) { this.link = link; }

    public Boolean getPasswordChosen() { return passwordChosen; }
    public void setPasswordChosen(Boolean passwordChosen) { this.passwordChosen = passwordChosen; }

    /** La personne a son mot de passe à elle : le lien en cours, s'il y en a un, ne sert plus. */
    public void passwordChosen() {
        passwordChosen = true;
        if (link != null) link = link.used();
    }
}
