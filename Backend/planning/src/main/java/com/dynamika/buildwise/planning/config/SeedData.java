package com.dynamika.buildwise.planning.config;

import com.dynamika.buildwise.planning.repository.ProjectRepository;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class SeedData {
    // Ids fixes, pour tester les services entre eux : chantiers d0…N (les mêmes que l'index de search),
    // phases 90…N, tâches e0…N (le taskId des affectations et des pointages de workforce).
    // En SQL et non par save() : Hibernate génère les ids (@GeneratedValue) et refuse un id déjà posé.
    // Les tables existent déjà : Hibernate les crée avant ce runner.
    @Bean
    CommandLineRunner seedProjects(ProjectRepository projects, JdbcTemplate jdbc) {
        return args -> {
            if (projects.count() > 0) return;
            project(jdbc, 1, 1, "Résidence Les Jasmins", "Avenue de la Liberté, La Marsa", "2026-09-01", "2027-06-30", "IN_PROGRESS");
            project(jdbc, 2, 1, "Pont de Radès, réfection", "Route nationale 1, Radès", "2026-10-05", "2027-03-31", "IN_PROGRESS");
            project(jdbc, 3, 1, "École primaire El Menzah", "Rue Tahar Ben Achour, El Menzah 6", "2027-01-11", "2027-08-27", "PLANNED");
            project(jdbc, 4, 2, "Entrepôt logistique Sfax Sud", "Zone industrielle Thyna, Sfax", "2026-02-02", "2026-10-16", "DONE");
            project(jdbc, 5, 2, "Clinique Les Oliviers", "Boulevard de l'Environnement, Sousse", "2027-02-01", "2028-01-28", "PLANNED");

            phase(jdbc, 1, 1, "Gros œuvre", 1);
            phase(jdbc, 2, 1, "Second œuvre", 2);
            phase(jdbc, 3, 2, "Réfection du tablier", 1);

            task(jdbc, 1, 1, "Couler les fondations", "2026-10-15", 100, "DONE", "MASON");
            task(jdbc, 2, 1, "Monter les murs porteurs", "2026-12-20", 40, "IN_PROGRESS", "MASON");
            task(jdbc, 3, 2, "Tirer les câbles électriques", "2027-02-10", 0, "TODO", "ELECTRICIAN");
            task(jdbc, 4, 2, "Poser la plomberie", "2027-02-24", 0, "TODO", "PLUMBER");
            task(jdbc, 5, 3, "Souder les renforts", "2026-12-05", 20, "IN_PROGRESS", "WELDER");
        };
    }

    private static UUID id(char prefix, int n) {
        return UUID.fromString(prefix + "0000000-0000-0000-0000-00000000000" + n);
    }

    private static void project(JdbcTemplate jdbc, int n, int company, String name, String address, String start,
                                String end, String status) {
        jdbc.update("insert into project (id, company_id, name, address, start_date, end_date, status) "
                        + "values (?, ?, ?, ?, ?, ?, ?)",
                id('d', n), id('c', company), name, address, LocalDate.parse(start), LocalDate.parse(end), status);
    }

    private static void phase(JdbcTemplate jdbc, int n, int project, String name, int position) {
        jdbc.update("insert into phase (id, project_id, name, position) values (?, ?, ?, ?)",
                id('9', n), id('d', project), name, position);
    }

    private static void task(JdbcTemplate jdbc, int n, int phase, String name, String plannedEnd, int progress,
                             String status, String skill) {
        jdbc.update("insert into task (id, phase_id, name, planned_end, progress, status, required_skill) "
                        + "values (?, ?, ?, ?, ?, ?, ?)",
                id('e', n), id('9', phase), name, LocalDate.parse(plannedEnd), progress, status, skill);
    }
}
