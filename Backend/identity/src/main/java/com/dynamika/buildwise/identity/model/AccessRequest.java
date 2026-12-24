package com.dynamika.buildwise.identity.model;

import com.dynamika.buildwise.identity.enums.AccessRequestStatus;
import com.dynamika.buildwise.identity.enums.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "access_request")
public class AccessRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String companyName;

    @Column(nullable = false)
    private String city;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false)
    private String email;

    // L'e-mail tant que la demande attend, null ensuite. Unique : la base refuse une seconde demande en attente, même
    // si deux arrivent en même temps, et permet d'en refaire une après un refus.
    @Column(unique = true)
    private String pendingEmail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(length = 500)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccessRequestStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant decidedAt;

    protected AccessRequest() {
    }

    public AccessRequest(String companyName, String city, String fullName, String email, Role role, String message) {
        this.companyName = companyName.strip();
        this.city = city.strip();
        this.fullName = fullName.strip();
        this.email = email;
        this.pendingEmail = pendingKey(email);
        this.role = role;
        this.message = message;
        this.status = AccessRequestStatus.PENDING;
        this.createdAt = Instant.now();
    }

    /** Keycloak met les e-mails en minuscules : Ali@x.tn et ali@x.tn sont la même personne. */
    public static String pendingKey(String email) {
        return email.toLowerCase(Locale.ROOT);
    }

    public void decide(AccessRequestStatus decision) {
        status = decision;
        decidedAt = Instant.now();
        pendingEmail = null;
    }

    public UUID getId() { return id; }
    public String getCompanyName() { return companyName; }
    public String getCity() { return city; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public Role getRole() { return role; }
    public String getMessage() { return message; }
    public AccessRequestStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDecidedAt() { return decidedAt; }
}
