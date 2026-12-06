package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import ru.itmo.fuel.config.ApiExceptionHandler;
import ru.itmo.fuel.repository.PlannerDao;
import ru.itmo.fuel.repository.TripDao;
import ru.itmo.fuel.security.CurrentUser;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Планирование рейса (UC-01, FR-09 — FR-14).
 * <p>
 * Алгоритм:
 * <ol>
 *   <li>По выбранным заявкам определяются строки и объём, который осталось доставить
 *       (с учётом принятых и уже запланированных поставок и доступного объёма резервуара, BR-04, BR-12).</li>
 *   <li>Перебираются порядки посещения АЗС; для каждого считается расписание с учётом времени переездов
 *       и обслуживания; порядок допустим, если начало обслуживания попадает в окна приёма (BR-11).</li>
 *   <li>Для каждого свободного бензовоза перебором с возвратом строки распределяются по отсекам:
 *       продукт разрешён для отсека (BR-02), один продукт в отсеке (BR-01), объём загрузки разрешён (BR-05),
 *       деление отсека между АЗС — только при измерительной системе (BR-08).</li>
 *   <li>Кандидат записывается в БД черновиком рейса и проверяется функцией check_trip_plan
 *       (остатки перед каждым участком BR-06, масса BR-09, оси BR-10 и др.) и триггерами.
 *       Первый кандидат без нарушений сохраняется; иначе транзакция откатывается,
 *       а причина добавляется в список, который показывается диспетчеру (FR-14).</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class PlannerService {
    private static final int LOADING_MINUTES = 30;
    private static final double SPEED_KMH = 50;
    private static final double ROAD_FACTOR = 1.3;
    private static final int MAX_ORDERS = 5;
    private static final int MAX_SEARCH_NODES = 20000;

    private final PlannerDao dao;
    private final TripDao trips;
    private final PlatformTransactionManager transactionManager;
    private final AuditService audit;

    public record PlanDto(List<Integer> requestIds, Integer depotId, OffsetDateTime start,
                          Integer truckId, Integer driverId) {
    }

    // ---------- исходные данные ----------

    /** Строка заявки, которую нужно доставить. */
    static class Line {
        int id;
        int stationId;
        int productId;
        String productName;
        int tankNumber;
        double min;     // сколько минимум осталось доставить
        double max;     // сколько максимум можно доставить
        double target;  // желаемый объём
        boolean needsPump;
        OffsetDateTime windowStart;
        OffsetDateTime windowEnd;
    }

    static class Point {
        int id;
        String name;
        double lat;
        double lon;
        int serviceMinutes;
    }

    static class Comp {
        int id;
        int number;
        double capacity;
        Set<Integer> products = new HashSet<>();
        List<double[]> loadRules = new ArrayList<>(); // допустимые интервалы объёма загрузки
        // состояние распределения
        Integer productId;
        List<double[]> parts = new ArrayList<>();     // {индекс строки, объём}

        double load() {
            return parts.stream().mapToDouble(p -> p[1]).sum();
        }

        boolean allowed(double v) {
            if (v <= 0 || v > capacity) {
                return false;
            }
            if (loadRules.isEmpty()) {
                return true;
            }
            for (double[] r : loadRules) {
                if (v >= r[0] && v <= r[1]) {
                    return true;
                }
            }
            return false;
        }

        /** Наибольший допустимый объём загрузки, не превышающий limit; 0 — если такого нет. */
        double largestAllowed(double limit) {
            limit = Math.min(limit, capacity);
            if (loadRules.isEmpty()) {
                return Math.max(limit, 0);
            }
            double best = 0;
            for (double[] r : loadRules) {
                double v = Math.min(r[1], limit);
                if (v >= r[0] && v > best) {
                    best = v;
                }
            }
            return best;
        }

        /** Наименьший допустимый объём загрузки не меньше limit; 0 — если такого нет. */
        double smallestAllowedFrom(double limit) {
            if (loadRules.isEmpty()) {
                return limit <= capacity ? limit : 0;
            }
            double best = 0;
            for (double[] r : loadRules) {
                double v = Math.max(r[0], limit);
                if (v <= Math.min(r[1], capacity) && (best == 0 || v < best)) {
                    best = v;
                }
            }
            return best;
        }
    }

    static class Truck {
        int id;
        String regNumber;
        boolean hasPump;
        boolean hasMeter;
        List<Comp> comps = new ArrayList<>();
    }

    /** Расписание посещения АЗС. */
    record Route(List<Integer> stations, List<OffsetDateTime> serviceStarts, OffsetDateTime end) {
    }

    // ---------- точка входа ----------

    public Map<String, Object> plan(CurrentUser user, PlanDto dto) {
        if (dto.requestIds() == null || dto.requestIds().isEmpty()) {
            throw new BusinessException("Выберите хотя бы одну заявку");
        }
        if (dto.depotId() == null || dto.start() == null) {
            throw new BusinessException("Укажите нефтебазу и время начала рейса");
        }
        List<String> reasons = new ArrayList<>();

        List<Line> lines = loadLines(dto.requestIds(), reasons);
        checkDepotStock(dto.depotId(), lines, reasons);
        if (!reasons.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "Допустимый план не найден", reasons);
        }
        if (lines.isEmpty()) {
            throw new BusinessException("По выбранным заявкам не осталось объёма для доставки: минимальные объёмы "
                    + "уже приняты или запланированы в других рейсах (в том числе в черновиках — их можно отменить)");
        }

        Point depot = loadDepot(dto.depotId());
        Map<Integer, Point> stations = loadStations(lines);
        List<Route> routes = buildRoutes(depot, stations, lines, dto.start(), reasons);
        if (routes.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "Допустимый план не найден", reasons);
        }

        OffsetDateTime latestEnd = routes.stream().map(Route::end).max(OffsetDateTime::compareTo).orElseThrow();
        List<Truck> trucks = loadTrucks(dto, latestEnd, reasons);
        boolean needsPump = lines.stream().anyMatch(l -> l.needsPump);

        for (Truck truck : trucks) {
            if (needsPump && !truck.hasPump) {
                reasons.add("Бензовоз " + truck.regNumber + ": нет насоса, а он требуется для слива");
                continue;
            }
            for (Route route : routes) {
                List<Line> ordered = orderLines(lines, route);
                if (!allocate(truck, ordered)) {
                    reasons.add("Бензовоз " + truck.regNumber + ": топливо не распределяется по отсекам "
                            + "(вместимость, разрешённые продукты или допустимые объёмы загрузки)");
                    break; // от порядка АЗС распределение не зависит
                }
                Integer driverId = pickDriver(dto.driverId(), dto.start(), route.end());
                if (driverId == null) {
                    reasons.add("Нет свободного водителя на время рейса");
                    break;
                }
                Attempt attempt = tryCandidate(user, dto, truck, driverId, route, ordered);
                if (attempt.tripId() != null) {
                    return Map.of("trip_id", attempt.tripId());
                }
                reasons.add("Бензовоз " + truck.regNumber + ", порядок АЗС " + routeNames(route, stations)
                        + ": " + attempt.problem());
            }
        }
        if (reasons.isEmpty()) {
            reasons.add("Нет свободных бензовозов на время рейса");
        }
        throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "Допустимый план не найден",
                reasons.stream().distinct().toList());
    }

    // ---------- загрузка данных ----------

    private List<Line> loadLines(List<Integer> requestIds, List<String> reasons) {
        List<Line> result = new ArrayList<>();
        for (Integer requestId : requestIds) {
            String status = dao.findRequestStatus(requestId)
                    .orElseThrow(() -> BusinessException.notFound("Заявка " + requestId));
            if (!status.equals("submitted") && !status.equals("partially_done")) {
                reasons.add("Заявка " + requestId + " не ожидает планирования (статус " + status + ")");
                continue;
            }
            for (PlannerDao.RequestLineRow row : dao.findRequestLines(requestId)) {
                double done = row.doneOrPlanned();
                double min = Math.max(row.minVolume() - done, 0);
                double max = row.maxVolume() - done;
                if (min <= 0) {
                    continue; // минимальная потребность по строке уже обеспечена
                }
                Line l = new Line();
                l.id = row.id();
                l.stationId = row.stationId();
                l.productId = row.productId();
                l.productName = row.productName();
                l.tankNumber = row.tankNumber();
                l.needsPump = row.needsPump();
                l.windowStart = row.windowStart();
                l.windowEnd = row.windowEnd();
                l.min = min;
                l.max = Math.min(max, row.tankAvailable());
                if (l.max < l.min) {
                    reasons.add("Строка заявки " + l.id + " (" + l.productName + ", резервуар " + l.tankNumber
                            + "): доступный объём резервуара " + row.tankAvailable()
                            + " л меньше требуемого минимума " + l.min + " л (BR-12)");
                    continue;
                }
                BigDecimal preferred = row.preferredVolume();
                double pref = preferred == null ? l.max : preferred.doubleValue() - done;
                l.target = Math.max(l.min, Math.min(pref, l.max));
                result.add(l);
            }
        }
        return result;
    }

    private void checkDepotStock(int depotId, List<Line> lines, List<String> reasons) {
        Map<Integer, Double> need = new HashMap<>();
        Map<Integer, String> names = new HashMap<>();
        for (Line l : lines) {
            need.merge(l.productId, l.min, Double::sum);
            names.put(l.productId, l.productName);
        }
        need.forEach((productId, volume) -> {
            double available = dao.depotStock(depotId, productId);
            if (available < volume) {
                reasons.add("На нефтебазе недостаточно продукта " + names.get(productId) + ": есть "
                        + available + " л, нужно не менее " + volume + " л");
            }
        });
    }

    private Point loadDepot(int depotId) {
        return toPoint(dao.findDepot(depotId).orElseThrow(() -> BusinessException.notFound("Нефтебаза")));
    }

    private Map<Integer, Point> loadStations(List<Line> lines) {
        Map<Integer, Point> result = new LinkedHashMap<>();
        for (Line l : lines) {
            if (!result.containsKey(l.stationId)) {
                result.put(l.stationId, toPoint(dao.findStation(l.stationId)));
            }
        }
        return result;
    }

    private static Point toPoint(PlannerDao.PointRow row) {
        Point p = new Point();
        p.id = row.id();
        p.name = row.name();
        p.lat = row.latitude();
        p.lon = row.longitude();
        p.serviceMinutes = row.serviceMinutes();
        return p;
    }

    /** Кандидаты — бензовозы, которые функция available_trucks считает свободными на время рейса. */
    private List<Truck> loadTrucks(PlanDto dto, OffsetDateTime end, List<String> reasons) {
        List<Integer> ids = dao.availableTrucks(dto.start(), end);
        if (dto.truckId() != null) {
            if (!ids.contains(dto.truckId())) {
                reasons.add("Выбранный бензовоз недоступен или занят другим рейсом в это время (FR-16)");
                return List.of();
            }
            ids = List.of(dto.truckId());
        }
        List<Truck> trucks = new ArrayList<>();
        for (Integer id : ids) {
            PlannerDao.TruckRow row = dao.findTruck(id);
            Truck t = new Truck();
            t.id = row.id();
            t.regNumber = row.regNumber();
            t.hasPump = row.hasPump();
            t.hasMeter = row.hasMeter();
            for (PlannerDao.CompartmentRow cr : dao.findCompartments(id)) {
                Comp c = new Comp();
                c.id = cr.id();
                c.number = cr.number();
                c.capacity = cr.capacity();
                c.products.addAll(dao.findCompartmentProducts(c.id));
                for (PlannerDao.VolumeRange r : dao.findLoadingRanges(c.id)) {
                    c.loadRules.add(new double[]{r.min(), r.max()});
                }
                t.comps.add(c);
            }
            trucks.add(t);
        }
        return trucks;
    }

    // ---------- маршрут ----------

    private List<Route> buildRoutes(Point depot, Map<Integer, Point> stations, List<Line> lines,
                                    OffsetDateTime start, List<String> reasons) {
        List<Integer> ids = new ArrayList<>(stations.keySet());
        // АЗС упорядочиваются по началу окна приёма; при небольшом числе АЗС перебираются все порядки
        ids.sort(Comparator.comparing(id -> earliestWindow(lines, id)));
        List<List<Integer>> orders = new ArrayList<>();
        if (ids.size() <= 6) {
            permutations(ids, 0, orders);
        } else {
            orders.add(ids);
        }
        List<Route> routes = new ArrayList<>();
        String lastProblem = null;
        for (List<Integer> order : orders) {
            OffsetDateTime t = start.plusMinutes(LOADING_MINUTES);
            Point prev = depot;
            List<OffsetDateTime> starts = new ArrayList<>();
            boolean ok = true;
            for (Integer sid : order) {
                Point st = stations.get(sid);
                OffsetDateTime arrival = t.plusMinutes(travelMinutes(prev, st));
                OffsetDateTime open = latestWindowStart(lines, sid);
                OffsetDateTime close = earliestWindowEnd(lines, sid);
                OffsetDateTime serviceStart = arrival.isBefore(open) ? open : arrival;
                if (serviceStart.isAfter(close)) {
                    ok = false;
                    lastProblem = st.name + ": прибытие " + serviceStart.toLocalTime().withNano(0)
                            + " позже окончания окна приёма " + close.toLocalTime() + " (BR-11)";
                    break;
                }
                starts.add(serviceStart);
                t = serviceStart.plusMinutes(st.serviceMinutes);
                prev = st;
            }
            if (ok) {
                routes.add(new Route(order, starts, t.plusMinutes(travelMinutes(prev, depot))));
            }
        }
        if (routes.isEmpty()) {
            reasons.add("Нет порядка посещения АЗС, при котором соблюдаются окна приёма. " + lastProblem);
        }
        routes.sort(Comparator.comparing(Route::end));
        return routes.subList(0, Math.min(MAX_ORDERS, routes.size()));
    }

    private static void permutations(List<Integer> list, int k, List<List<Integer>> out) {
        if (k == list.size()) {
            out.add(new ArrayList<>(list));
            return;
        }
        for (int i = k; i < list.size(); i++) {
            Collections.swap(list, k, i);
            permutations(list, k + 1, out);
            Collections.swap(list, k, i);
        }
    }

    private static OffsetDateTime earliestWindow(List<Line> lines, int stationId) {
        return lines.stream().filter(l -> l.stationId == stationId).map(l -> l.windowStart)
                .min(OffsetDateTime::compareTo).orElseThrow();
    }

    private static OffsetDateTime latestWindowStart(List<Line> lines, int stationId) {
        return lines.stream().filter(l -> l.stationId == stationId).map(l -> l.windowStart)
                .max(OffsetDateTime::compareTo).orElseThrow();
    }

    private static OffsetDateTime earliestWindowEnd(List<Line> lines, int stationId) {
        return lines.stream().filter(l -> l.stationId == stationId).map(l -> l.windowEnd)
                .min(OffsetDateTime::compareTo).orElseThrow();
    }

    /** Время переезда по расстоянию между координатами с коэффициентом извилистости дорог. */
    static long travelMinutes(Point a, Point b) {
        double r = 6371;
        double dLat = Math.toRadians(b.lat - a.lat);
        double dLon = Math.toRadians(b.lon - a.lon);
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(a.lat)) * Math.cos(Math.toRadians(b.lat)) * Math.pow(Math.sin(dLon / 2), 2);
        double km = 2 * r * Math.asin(Math.sqrt(h)) * ROAD_FACTOR;
        return (long) Math.ceil(km / SPEED_KMH * 60);
    }

    private static List<Line> orderLines(List<Line> lines, Route route) {
        List<Line> ordered = new ArrayList<>(lines);
        ordered.sort(Comparator.comparing((Line l) -> route.stations().indexOf(l.stationId))
                .thenComparing(l -> -l.target));
        return ordered;
    }

    private static String routeNames(Route route, Map<Integer, Point> stations) {
        return String.join(" → ", route.stations().stream().map(id -> stations.get(id).name).toList());
    }

    // ---------- распределение по отсекам ----------

    /** Перебор с возвратом: каждой строке подбирается набор отсеков. */
    boolean allocate(Truck truck, List<Line> lines) {
        for (Comp c : truck.comps) {
            c.productId = null;
            c.parts.clear();
        }
        return place(truck, lines, 0, new int[1]);
    }

    private boolean place(Truck truck, List<Line> lines, int i, int[] nodes) {
        if (i == lines.size()) {
            return true;
        }
        if (++nodes[0] > MAX_SEARCH_NODES) {
            return false;
        }
        Line line = lines.get(i);
        for (List<Comp> option : options(truck, line)) {
            double[] volumes = split(option, line);
            if (volumes == null) {
                continue;
            }
            for (int k = 0; k < option.size(); k++) {
                Comp c = option.get(k);
                c.productId = line.productId;
                c.parts.add(new double[]{i, volumes[k]});
            }
            if (place(truck, lines, i + 1, nodes)) {
                return true;
            }
            for (Comp c : option) {
                c.parts.remove(c.parts.size() - 1);
                if (c.parts.isEmpty()) {
                    c.productId = null;
                }
            }
        }
        return false;
    }

    /**
     * Варианты набора отсеков для строки: один, два или три свободных отсека с разрешённым продуктом;
     * при измерительной системе — также уже занятый тем же продуктом отсек (дозированный отпуск).
     */
    private List<List<Comp>> options(Truck truck, Line line) {
        List<Comp> free = truck.comps.stream()
                .filter(c -> c.productId == null && c.products.contains(line.productId))
                .sorted(Comparator.comparingDouble(c -> c.capacity)).toList();
        List<Comp> shared = truck.hasMeter
                ? truck.comps.stream().filter(c -> c.productId != null && c.productId == line.productId
                && c.load() < c.capacity).toList()
                : List.of();
        List<List<Comp>> result = new ArrayList<>();
        for (Comp c : free) {
            result.add(List.of(c));
        }
        for (Comp s : shared) {
            result.add(List.of(s));
        }
        for (int a = 0; a < free.size(); a++) {
            for (int b = a + 1; b < free.size(); b++) {
                result.add(List.of(free.get(a), free.get(b)));
            }
            for (Comp s : shared) {
                result.add(List.of(s, free.get(a)));
            }
        }
        for (int a = 0; a < free.size(); a++) {
            for (int b = a + 1; b < free.size(); b++) {
                for (int c = b + 1; c < free.size(); c++) {
                    result.add(List.of(free.get(a), free.get(b), free.get(c)));
                }
            }
        }
        return result;
    }

    /** Делит желаемый объём строки между отсеками набора; null — если допустимого деления нет. */
    private static double[] split(List<Comp> option, Line line) {
        double[] volumes = new double[option.size()];
        double rest = line.target;
        double total = 0;
        for (int k = 0; k < option.size(); k++) {
            Comp c = option.get(k);
            double v;
            if (c.parts.isEmpty()) {
                v = c.largestAllowed(rest);
                if (v <= 0) {
                    v = c.smallestAllowedFrom(rest);
                }
            } else {
                double load = c.load();
                v = Math.min(c.capacity - load, rest);
                if (!c.allowed(load + v)) {
                    v = c.largestAllowed(load + rest) - load;
                }
            }
            if (v <= 0) {
                return null;
            }
            volumes[k] = v;
            total += v;
            rest -= v;
        }
        if (total < line.min - 1e-6 || total > line.max + 1e-6) {
            return null;
        }
        return volumes;
    }

    // ---------- проверка кандидата в БД ----------

    private Integer pickDriver(Integer requested, OffsetDateTime from, OffsetDateTime to) {
        List<Integer> free = dao.findFreeDrivers(from, to);
        if (requested != null) {
            return free.contains(requested) ? requested : null;
        }
        return free.isEmpty() ? null : free.get(0);
    }

    record Attempt(Integer tripId, String problem) {
    }

    /**
     * Записывает кандидата черновиком рейса и проверяет функцией check_trip_plan.
     * Если план допустим, транзакция фиксируется и возвращается id рейса, иначе — откат и текст нарушений.
     */
    private Attempt tryCandidate(CurrentUser user, PlanDto dto, Truck truck, int driverId, Route route,
                                List<Line> lines) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            return tx.execute(status -> {
                audit.setUser(user.id());
                int tripId = dao.insertDraftTrip(truck.id, driverId, dto.depotId(), dto.start(), route.end());
                Map<Integer, Integer> stopIds = new HashMap<>();
                for (int k = 0; k < route.stations().size(); k++) {
                    int stationId = route.stations().get(k);
                    stopIds.put(stationId, dao.insertStop(tripId, stationId, k + 1, route.serviceStarts().get(k)));
                }
                for (Comp c : truck.comps) {
                    if (c.parts.isEmpty()) {
                        continue;
                    }
                    String mode = c.parts.size() > 1 ? "metered" : "full";
                    int loadId = dao.insertLoad(tripId, c.id, c.productId, mode, c.load());
                    for (double[] part : c.parts) {
                        Line line = lines.get((int) part[0]);
                        dao.insertDelivery(stopIds.get(line.stationId), line.id, loadId, part[1]);
                    }
                }
                // итоговая проверка кандидата — функцией check_trip_plan этапа 2
                List<String> violations = trips.checkTripPlan(tripId).stream()
                        .map(v -> v.get("rule_code") + ": " + v.get("details")).toList();
                if (!violations.isEmpty()) {
                    status.setRollbackOnly();
                    return new Attempt(null, String.join("; ", violations));
                }
                return new Attempt(tripId, null);
            });
        } catch (DataAccessException e) {
            return new Attempt(null, ApiExceptionHandler.databaseMessage(e));
        }
    }
}
