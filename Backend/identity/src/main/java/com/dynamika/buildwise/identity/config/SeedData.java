package com.dynamika.buildwise.identity.config;

import com.dynamika.buildwise.identity.repository.CompanyRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class SeedData {
    // Ids fixes, pour tester les services entre eux : entreprises c0…N (le companyId de planning et de workforce),
    // utilisateurs 80…N ; leurs comptes Keycloak 10…N viennent du fichier du realm buildwise.
    // En SQL et non par save() : Hibernate génère les ids (@GeneratedValue) et refuse un id déjà posé.
    // Les ids sont écrits en texte : les colonnes sont du texte, pas du binaire.
    // Les tables existent déjà : Hibernate les crée avant ce runner.
    @Bean
    CommandLineRunner seedCompanies(CompanyRepository companies, JdbcTemplate jdbc) {
        return args -> {
            if (companies.count() > 0) return;
            company(jdbc, 1, "Dynamika Construction", "Tunis");
            company(jdbc, 2, "Bâtisseurs du Sahel", "Sousse");

            user(jdbc, 1, "admin@buildwise.tn", "Amine Admin", "ADMIN", 1);
            user(jdbc, 2, "chef.projet@buildwise.tn", "Salma Projet", "PROJECT_MANAGER", 1);
            user(jdbc, 3, "chef.chantier@buildwise.tn", "Hatem Chantier", "SITE_MANAGER", 2);
        };
    }

    private static String id(char prefix, int n) {
        return prefix + "0000000-0000-0000-0000-00000000000" + n;
    }

    private static void company(JdbcTemplate jdbc, int n, String name, String city) {
        jdbc.update("insert into company (id, name, city) values (?, ?, ?)", id('c', n), name, city);
    }

    private static void user(JdbcTemplate jdbc, int n, String email, String fullName, String role, int company) {
        jdbc.update("insert into user_profile (id, keycloak_id, email, full_name, role, company_id) "
                        + "values (?, ?, ?, ?, ?, ?)",
                id('8', n), id('1', n), email, fullName, role, id('c', company));
    }
}
