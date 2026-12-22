package ma.emsi.smartpark.pricing.service;

import static ma.emsi.smartpark.TestUser.code;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.pricing.model.Holiday;
import ma.emsi.smartpark.pricing.model.PricingRule;
import ma.emsi.smartpark.pricing.repository.HolidayRepository;
import ma.emsi.smartpark.pricing.repository.PricingAuditRepository;
import ma.emsi.smartpark.pricing.repository.PricingRuleRepository;
import ma.emsi.smartpark.pricing.service.dto.HolidayRequest;
import ma.emsi.smartpark.pricing.service.dto.RuleRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Versions de tarifs : jamais dans le passé, toujours dans l'ordre, et tracées dans l'audit. */
@ExtendWith(MockitoExtension.class)
class PricingAdminServiceTest {

    private static final LocalDateTime FUTURE = LocalDateTime.of(2099, 1, 10, 8, 0);

    @Mock
    private PricingRuleRepository rules;
    @Mock
    private HolidayRepository holidays;
    @Mock
    private PricingServiceImpl pricing;
    @Mock
    private PricingAuditRepository audit;
    @Mock
    private RequestValidator validator;
    @Mock
    private EntityManager em;

    @InjectMocks
    private PricingAdminService service;

    private final TestUser user = new TestUser();

    @BeforeEach
    void connect() {
        user.connectTo(service);
        user.is(RoleName.MANAGER, 5L);
        lenient().when(rules.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void newVersionEndsThePreviousOne() {
        PricingRule first = service.createVersion(5L, request(" Hiver ", FUTURE));
        assertEquals(1, first.getVersion());
        assertEquals("Hiver", first.getLabel());
        assertEquals(new BigDecimal("8.00"), first.rateFor(SpotCategory.STANDARD));
        assertEquals(new BigDecimal("4.00"), first.rateFor(SpotCategory.MOTO));

        when(rules.findLatestForUpdate(5L)).thenReturn(Optional.of(first));
        assertEquals("PRICING_VERSION_ORDER", code(() -> service.createVersion(5L, request(null, FUTURE))));
        PricingRule second = service.createVersion(5L, request(" ", FUTURE.plusDays(1)));
        assertEquals(2, second.getVersion());
        assertNull(second.getLabel());
        assertEquals(FUTURE.plusDays(1), first.getValidTo());
        verify(audit, times(2)).record(eq(TestUser.ID), eq("PRICING_RULE_CREATED"), contains("Parking 5"));
    }

    @Test
    void versionInThePastIsRefused() {
        assertEquals("VALIDATION_ERROR", code(() -> service.createVersion(5L, request(null, LocalDateTime.of(2020, 1, 1, 0, 0)))));
        verify(rules, never()).save(any());
    }

    @Test
    void globalRuleBelongsToTheAdministrator() {
        assertEquals("FORBIDDEN", code(() -> service.createVersion(null, request(null, FUTURE))));
        assertEquals("FORBIDDEN", code(() -> service.createVersion(6L, request(null, FUTURE))));
        assertEquals("FORBIDDEN", code(() -> service.versions(6L)));
        user.is(RoleName.ADMIN);
        service.createVersion(null, request(null, FUTURE));
        verify(audit).record(anyLong(), anyString(), contains("Règle globale"));
        user.is(RoleName.DRIVER);
        assertEquals("FORBIDDEN", code(() -> service.current(null)));
    }

    @Test
    void simulationConvertsTheOccupancy() {
        service.simulate(null, SpotCategory.PMR, FUTURE, FUTURE.plusHours(1), 85, true);
        verify(pricing).breakdown(0L, SpotCategory.PMR, FUTURE, FUTURE.plusHours(1), new BigDecimal("0.85"), null, true);
        assertEquals("VALIDATION_ERROR", code(() -> service.simulate(5L, SpotCategory.PMR, FUTURE, FUTURE.plusHours(1), 101, true)));
    }

    @Test
    void holidaysAreManagedByTheAdministrator() {
        LocalDate day = LocalDate.of(2027, 1, 11);
        HolidayRequest request = new HolidayRequest(day, " Manifeste ");
        assertEquals("FORBIDDEN", code(() -> service.addHoliday(request)));
        user.is(RoleName.ADMIN);
        when(holidays.save(any())).thenAnswer(call -> call.getArgument(0));
        Holiday saved = service.addHoliday(request);
        assertEquals("Manifeste", saved.getLabel());
        when(holidays.isHoliday(day)).thenReturn(true);
        assertEquals("HOLIDAY_EXISTS", code(() -> service.addHoliday(request)));

        when(holidays.findById(3)).thenReturn(Optional.of(saved));
        service.deleteHoliday(3);
        verify(holidays).delete(saved);
        assertEquals("NOT_FOUND", code(() -> service.deleteHoliday(4)));
        service.holidays(day);
        verify(holidays).findFrom(day);
    }

    @Test
    void readsTheAuthors() {
        Query query = mock(Query.class);
        when(em.createNativeQuery(anyString())).thenReturn(query);
        List<Object[]> rows = List.<Object[]>of(new Object[] {8, "Sara", "sara@exemple.test"});
        when(query.getResultList()).thenReturn(rows);
        assertEquals("Sara", service.users(Arrays.asList(8L, null)).get(8L).getFullName());
        assertNull(service.users(Arrays.asList((Long) null)).get(null)); // auteur null = système, sans erreur
    }

    private static RuleRequest request(String label, LocalDateTime from) {
        BigDecimal one = new BigDecimal("1.00");
        return new RuleRequest(label, from, new BigDecimal("8.00"), new BigDecimal("6.00"), new BigDecimal("10.00"), new BigDecimal("4.00"),
                one, one, one, one, one, one, one, BigDecimal.ZERO, BigDecimal.ZERO, one, one, BigDecimal.ZERO);
    }
}
