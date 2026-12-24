package com.dynamika.buildwise.identity.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "company")
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)   // Hibernate génère l'UUID, colonne texte de 36 caractères
    private UUID id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false)
    private String city;

    /**
     * Côté inverse de Company 1 -- * UserProfile (la clé étrangère est dans user_profile).
     * Pas de cascade : les utilisateurs sont des comptes, une entreprise qui en a encore ne se supprime pas.
     */
    @OneToMany(mappedBy = "company")
    private List<UserProfile> users = new ArrayList<>();

    public Company() {
    }

    public UUID getId() { return id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public List<UserProfile> getUsers() { return users; }
}
