package com.dynamika.buildwise.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.dynamika.buildwise.notification.events.AlertEventListener;
import com.dynamika.buildwise.notification.events.BudgetOverrun;
import com.dynamika.buildwise.notification.events.MaterialAlert;
import com.dynamika.buildwise.notification.events.SafetyAlert;
import com.dynamika.buildwise.notification.events.TaskDelayed;
import com.dynamika.buildwise.notification.events.TaskUpserted;
import com.dynamika.buildwise.notification.mapper.NotificationMapper;
import com.dynamika.buildwise.notification.model.Notification;
import com.dynamika.buildwise.notification.model.OpenAlert;
import com.dynamika.buildwise.notification.model.Recipient;
import com.dynamika.buildwise.notification.model.Site;
import com.dynamika.buildwise.notification.repository.NotificationRepository;
import com.dynamika.buildwise.notification.repository.OpenAlertRepository;
import com.dynamika.buildwise.notification.repository.RecipientRepository;
import com.dynamika.buildwise.notification.repository.SiteRepository;
import com.dynamika.buildwise.notification.service.AlertService;
import com.dynamika.buildwise.notification.service.NotificationService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

/** Qui est prévenu, une seule fois par problème, et de nouveau s'il revient. */
class AlertEventListenerTest {
    private static final UUID US = UUID.randomUUID(), OTHERS = UUID.randomUUID(), LAC = UUID.randomUUID(),
            TASK = UUID.randomUUID(), CEMENT = UUID.randomUUID(), SLIM = UUID.randomUUID();
    private static final Map<UUID, String> TEAM = Map.of(UUID.randomUUID(), "PROJECT_MANAGER", UUID.randomUUID(), "SITE_MANAGER",
            UUID.randomUUID(), "PURCHASING_MANAGER", UUID.randomUUID(), "EXECUTIVE", UUID.randomUUID(), "ADMIN");

    private final Map<UUID, Notification> inbox = new HashMap<>();
    private final Map<String, OpenAlert> open = new HashMap<>();
    private final RecipientRepository recipients = mock(RecipientRepository.class);
    private final SiteRepository sites = mock(SiteRepository.class);
    private AlertEventListener listener;

    @BeforeEach
    void aCompanyAndItsSite() {
        NotificationRepository notifications = mock(NotificationRepository.class);
        when(notifications.existsById(any())).thenAnswer(c -> inbox.containsKey(c.<UUID>getArgument(0)));
        when(notifications.save(any())).thenAnswer(c -> {
            Notification n = c.getArgument(0);
            inbox.put(n.id(), n);
            return n;
        });
        OpenAlertRepository alerts = mock(OpenAlertRepository.class);
        when(alerts.findById(any())).thenAnswer(c -> Optional.ofNullable(open.get(c.<String>getArgument(0))));
        when(alerts.insert(any(OpenAlert.class))).thenAnswer(c -> {
            OpenAlert a = c.getArgument(0);
            open.put(a.key(), a);
            return a;
        });
        doAnswer(c -> open.remove(c.<String>getArgument(0))).when(alerts).deleteById(any());
        doAnswer(c -> open.keySet().removeIf(k -> k.startsWith(c.getArgument(0)))).when(alerts).deleteByKeyStartingWith(any());
        when(recipients.findByCompanyIdAndRoleIn(any(), any())).thenAnswer(c -> US.equals(c.getArgument(0))
                ? TEAM.entrySet().stream().filter(p -> c.<Collection<String>>getArgument(1).contains(p.getValue()))
                        .map(p -> new Recipient(p.getKey(), US, p.getValue())).toList() : List.of());
        when(sites.findById(LAC)).thenReturn(Optional.of(new Site(LAC, "Tour Lac 2", US)));
        listener = new AlertEventListener(new AlertService(alerts, recipients,
                new NotificationService(notifications, mock(NotificationMapper.class), mock(StringRedisTemplate.class))), recipients, sites);
    }

    private TreeSet<String> told() {
        return new TreeSet<>(inbox.values().stream().map(n -> TEAM.get(n.userId())).toList());
    }

    private static TaskDelayed late(int days) {
        return new TaskDelayed(LAC, TASK, "Coulage", days);
    }

    @Test
    void aLateTaskTellsTheTwoManagersOnce() {
        listener.onTaskDelayed(late(1));
        listener.onTaskDelayed(late(2));   // redite le lendemain
        assertThat(told()).containsExactly("PROJECT_MANAGER", "SITE_MANAGER");
        assertThat(inbox.values()).hasSize(2).allSatisfy(n -> {
            assertThat(n.message()).isEqualTo("Tour Lac 2 : «\u00a0Coulage\u00a0» devait être finie il y a 1 jour.");
            assertThat(n.subjectId()).isEqualTo(TASK);
        });
    }

    @Test
    void aTaskLateAgainAfterBeingFixedIsAnnouncedAgain() throws Exception {
        listener.onTaskDelayed(late(1));
        listener.onTaskUpserted(new TaskUpserted(TASK, LAC, "IN_PROGRESS", LocalDate.now().minusDays(1)));   // toujours en retard
        assertThat(open).hasSize(1);
        listener.onTaskUpserted(new TaskUpserted(TASK, LAC, "IN_PROGRESS", LocalDate.now().plusDays(3)));
        assertThat(open).isEmpty();
        Thread.sleep(5);
        listener.onTaskDelayed(late(1));
        assertThat(inbox).hasSize(4);
    }

    @Test
    void budgetGoesToTheProjectManagerAndTheDirection() {
        listener.onBudgetOverrun(new BudgetOverrun(LAC, new BigDecimal("100"), new BigDecimal("2500.5")));
        assertThat(told()).containsExactly("EXECUTIVE", "PROJECT_MANAGER");
        assertThat(inbox.values().iterator().next().message()).contains("Tour Lac 2").contains("500,5 DT");
    }

    @Test
    void lowStockAndAReportedShortageAreTwoMessages() {
        listener.onLowStock(new MaterialAlert(LAC, CEMENT, "Ciment", "sac", BigDecimal.ONE, BigDecimal.TEN, null));
        assertThat(told()).containsExactly("PROJECT_MANAGER", "PURCHASING_MANAGER");
        listener.onShortage(new MaterialAlert(LAC, CEMENT, "Ciment", "sac", null, null, BigDecimal.TEN), "message-1");
        listener.onShortage(new MaterialAlert(LAC, CEMENT, "Ciment", "sac", null, null, BigDecimal.TEN), "message-1");   // livré deux fois
        assertThat(inbox).hasSize(4);
        assertThat(inbox.values()).extracting(Notification::message).contains(
                "Tour Lac 2 : Ciment, il reste 1 sac pour un seuil de 10.", "Tour Lac 2 : Ciment, il manque 10 sacs.");
    }

    @Test
    void aLowSafetyMarkIsKeptForTheManagersAndItsReminderAddsNothing() {
        SafetyAlert alert = new SafetyAlert(UUID.randomUUID(), SLIM, "Slim Bouazizi", US, LAC, 1);
        listener.onSafety(alert);
        listener.onSafety(alert);
        assertThat(told()).containsExactly("PROJECT_MANAGER", "SITE_MANAGER");
        assertThat(inbox.values()).hasSize(2)
                .allSatisfy(n -> assertThat(n.message()).isEqualTo("Slim Bouazizi a reçu 1 sur 5 en sécurité sur Tour Lac 2."));
    }

    // Note corrigée de 1 à 4, puis remise à 1 : le problème est revenu.
    @Test
    void aSafetyMarkThatDropsAgainIsToldAgain() throws InterruptedException {
        SafetyAlert alert = new SafetyAlert(UUID.randomUUID(), SLIM, "Slim", US, LAC, 1);
        listener.onSafety(alert);
        listener.onSafetyCleared(new SafetyAlert(null, SLIM, null, null, null, null));
        Thread.sleep(2);
        listener.onSafety(alert);
        assertThat(inbox).hasSize(4);
    }

    @Test
    void aUnitOfSeveralWordsAgreesOnTheFirst() {
        listener.onShortage(new MaterialAlert(LAC, CEMENT, "Ciment", "sac 50 kg", null, null, BigDecimal.valueOf(17)), "message-2");
        assertThat(inbox.values()).extracting(Notification::message).contains("Tour Lac 2 : Ciment, il manque 17 sacs 50 kg.");
    }

    @Test
    void anotherCompanyIsNeverTold() {
        listener.onSafety(new SafetyAlert(UUID.randomUUID(), SLIM, "Slim", OTHERS, LAC, 1));
        assertThat(inbox).isEmpty();
    }

    // L'exception fait réessayer le message ; le service le redira de toute façon.
    @Test
    void anUnknownSiteIsNotGuessed() {
        assertThatThrownBy(() -> listener.onTaskDelayed(new TaskDelayed(UUID.randomUUID(), TASK, "Coulage", 1)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(inbox).isEmpty();
    }
}
