package ru.itmo.fuel.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Распределение строк заявок по отсекам (без базы данных) на примерах первого этапа.
 */
class PlannerAllocationTest {
    private static final int AI95 = 2;
    private static final int DT = 4;

    private final PlannerService planner = new PlannerService(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);

    private static PlannerService.Truck truck(boolean meter, double... capacities) {
        PlannerService.Truck t = new PlannerService.Truck();
        t.hasMeter = meter;
        int n = 1;
        for (double c : capacities) {
            PlannerService.Comp comp = new PlannerService.Comp();
            comp.id = n;
            comp.number = n++;
            comp.capacity = c;
            comp.products.addAll(Set.of(AI95, DT));
            t.comps.add(comp);
        }
        return t;
    }

    private static PlannerService.Line line(int station, int product, double min, double max) {
        PlannerService.Line l = new PlannerService.Line();
        l.stationId = station;
        l.productId = product;
        l.min = min;
        l.max = max;
        l.target = max;
        return l;
    }

    @Test
    void stageOneExampleFitsByVolume() {
        // отсеки 5000, 6000, 7000, 7000; А: 5000 АИ-95 и 7000 ДТ; Б: 7000 АИ-95
        PlannerService.Truck t = truck(false, 5000, 6000, 7000, 7000);
        List<PlannerService.Line> lines = List.of(
                line(1, AI95, 5000, 5000), line(1, DT, 7000, 7000), line(2, AI95, 7000, 7000));
        assertTrue(planner.allocate(t, lines));
        for (PlannerService.Comp c : t.comps) {
            assertTrue(c.load() <= c.capacity, "объём не больше вместимости");
            assertTrue(c.parts.size() <= 1, "без измерительной системы отсек не делится (BR-08)");
        }
    }

    @Test
    void nominalBatchesRejectTwoSixThousandLines() {
        // загрузка только номинальными партиями: в отсеки 5000/6000/7000 л — ровно их вместимость
        PlannerService.Truck t = truck(false, 5000, 6000, 7000);
        for (PlannerService.Comp c : t.comps) {
            c.loadRules.add(new double[]{c.capacity, c.capacity});
        }
        List<PlannerService.Line> lines = List.of(line(1, AI95, 6000, 6000), line(2, DT, 6000, 6000));
        assertFalse(planner.allocate(t, lines), "подходящий отсек на 6000 л только один");
    }

    @Test
    void meteredCompartmentServesTwoStations() {
        // один отсек 7000 л: 4000 л на АЗС А и 3000 л на АЗС Б — только при измерительной системе
        List<PlannerService.Line> lines = List.of(line(1, AI95, 4000, 4000), line(2, AI95, 3000, 3000));
        assertFalse(planner.allocate(truck(false, 7000), lines));
        PlannerService.Truck metered = truck(true, 7000);
        assertTrue(planner.allocate(metered, lines));
        assertEquals(2, metered.comps.get(0).parts.size());
        assertEquals(7000, metered.comps.get(0).load());
    }

    @Test
    void oneProductPerCompartment() {
        // два продукта по 3000 л не могут делить один отсек даже при измерительной системе (BR-01)
        List<PlannerService.Line> lines = List.of(line(1, AI95, 3000, 3000), line(2, DT, 3000, 3000));
        assertFalse(planner.allocate(truck(true, 7000), lines));
    }
}
