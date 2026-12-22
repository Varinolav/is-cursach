



-- Показывает свободные бензовозы на указанный промежуток времени.
-- Убирает недоступные машины и машины с пересекающимися рейсами, которые не завершены и не отменены.
-- Для каждой показывает номер, общую вместимость отсеков, наличие насоса и измерительной системы.
CREATE FUNCTION available_trucks(p_from timestamptz, p_to timestamptz)
RETURNS TABLE (truck_id int, reg_number varchar, total_capacity numeric,
               has_pump boolean, has_meter boolean) AS $$
    SELECT tk.id, tk.reg_number, sum(c.capacity), tp.has_pump, tp.has_meter
    FROM truck tk JOIN compartment c ON c.truck_id = tk.id
    JOIN truck_parameters tp ON tp.truck_id = tk.id
    WHERE tk.is_available
      AND NOT EXISTS (SELECT 1 FROM trip t
                      WHERE t.truck_id = tk.id AND t.status NOT IN ('completed', 'cancelled')
                        AND t.planned_start < p_to AND t.planned_end > p_from)
    GROUP BY tk.id, tp.has_pump, tp.has_meter
    ORDER BY tk.id;
$$ LANGUAGE sql STABLE;

-- Проверяет, разрешён ли указанный объём топлива в отсеке при загрузке или движении.
-- Если объём попадает в разрешённый интервал, возвращает true, иначе false.
-- Если для этого режима правила не заданы, разрешает любой объём.
CREATE FUNCTION fill_allowed(p_compartment_id int, p_purpose fill_purpose,
                             p_volume numeric) RETURNS boolean AS $$
    SELECT NOT EXISTS (SELECT 1 FROM compartment_fill_rule
                       WHERE compartment_id = p_compartment_id AND purpose = p_purpose)
        OR EXISTS (SELECT 1 FROM compartment_fill_rule
                   WHERE compartment_id = p_compartment_id AND purpose = p_purpose
                     AND p_volume BETWEEN min_volume AND max_volume);
$$ LANGUAGE sql STABLE;

-- Проверяет план рейса и возвращает список нарушений.
-- Проверяет объёмы загрузки и остатки в отсеках, полную массу машины, нагрузки на оси,
-- объёмы поставок по заявкам и время прибытия на АЗС.
-- Если всё правильно, возвращает пустой список.
CREATE FUNCTION check_trip_plan(p_trip_id int)
RETURNS TABLE (rule_code text, details text) AS $$
    WITH legs AS (
        SELECT g.k FROM generate_series(0, (SELECT coalesce(max(seq_no), 0)
                                            FROM trip_stop
                                            WHERE trip_id = p_trip_id)) AS g (k)
    ), rest AS (
        -- остаток в каждом отсеке перед каждым участком
        SELECT g.k, l.compartment_id, c.number, p.density,
               coalesce(l.actual_volume, l.planned_volume)
               - coalesce((SELECT sum(coalesce(d.dispensed_volume, d.planned_volume))
                           FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                           WHERE d.compartment_load_id = l.id
                             AND d.status NOT IN ('cancelled', 'rejected')
                             AND s.seq_no <= g.k), 0) AS vol
        FROM legs g
        CROSS JOIN compartment_load l
        JOIN compartment c ON c.id = l.compartment_id
        JOIN product p ON p.id = l.product_id
        WHERE l.trip_id = p_trip_id
    ), tk AS (
        SELECT truck.*, tp.curb_mass, tp.max_gross_mass, tp.has_pump, tp.has_meter
        FROM trip JOIN truck ON truck.id = trip.truck_id
        JOIN truck_parameters tp ON tp.truck_id = truck.id
        WHERE trip.id = p_trip_id
    )
    SELECT 'BR-05', format('Отсек %s: объём загрузки %s л недопустим',
                           c.number, l.planned_volume)
    FROM compartment_load l JOIN compartment c ON c.id = l.compartment_id
    WHERE l.trip_id = p_trip_id
      AND NOT fill_allowed(l.compartment_id, 'loading', l.planned_volume)
    UNION ALL
    SELECT 'BR-06', format('Участок %s: остаток %s л в отсеке %s недопустим',
                           r.k + 1, r.vol, r.number)
    FROM rest r
    WHERE r.vol < 0 OR NOT fill_allowed(r.compartment_id, 'transit', r.vol)
    UNION ALL
    SELECT 'BR-09', format('Участок %s: полная масса %s кг больше допустимой %s кг',
                           m.k + 1, round(tk.curb_mass + m.cargo), tk.max_gross_mass)
    FROM (SELECT r.k, sum(greatest(r.vol, 0) * r.density) AS cargo
          FROM rest r GROUP BY r.k) m, tk
    WHERE tk.curb_mass + m.cargo > tk.max_gross_mass
    UNION ALL
    SELECT 'BR-10', format('Участок %s: нагрузка на «%s» %s кг больше допустимой %s кг',
                           a.k + 1, a.name, round(a.axle_load), a.max_load)
    FROM (SELECT r.k, ag.name, ag.max_load,
                 ag.empty_load + sum(greatest(r.vol, 0) * r.density * cal.load_share)
                     AS axle_load
          FROM rest r
          JOIN compartment_axle_load cal ON cal.compartment_id = r.compartment_id
          JOIN axle_group ag ON ag.id = cal.axle_group_id
          GROUP BY r.k, ag.id) a
    WHERE a.axle_load > a.max_load
    UNION ALL
    SELECT 'BR-04', format('Строка заявки %s: суммарный объём %s л больше %s л',
                           x.id, x.total, x.max_volume)
    FROM (SELECT rl.id, rl.max_volume,
                 sum(coalesce(d.accepted_volume, d.planned_volume)) AS total
          FROM request_line rl JOIN delivery d ON d.request_line_id = rl.id
          WHERE d.status NOT IN ('cancelled', 'rejected')
            AND rl.id IN (SELECT d2.request_line_id
                          FROM delivery d2 JOIN trip_stop s2 ON s2.id = d2.stop_id
                          WHERE s2.trip_id = p_trip_id)
          GROUP BY rl.id) x
    WHERE x.total > x.max_volume
    UNION ALL
    SELECT 'BR-11', format('Поставка %s: прибытие %s вне окна приёма', d.id,
                           to_char(s.planned_arrival, 'DD.MM HH24:MI'))
    FROM delivery d
    JOIN trip_stop s ON s.id = d.stop_id
    JOIN request_line rl ON rl.id = d.request_line_id
    WHERE s.trip_id = p_trip_id AND s.actual_arrival IS NULL
      AND d.status <> 'cancelled'
      AND s.planned_arrival NOT BETWEEN rl.window_start AND rl.window_end;
$$ LANGUAGE sql STABLE;

-- Утверждает рейс.
-- Сначала проверяет план. Если есть нарушения, не даёт утвердить рейс.
-- Если всё правильно, переводит черновик рейса в approved,
-- а связанные поданные и частично исполненные заявки — в planned.
CREATE PROCEDURE approve_trip(p_trip_id int) AS $$
DECLARE
    v_errors text;
BEGIN
    SELECT string_agg(details, '; ') INTO v_errors FROM check_trip_plan(p_trip_id);
    IF v_errors IS NOT NULL THEN
        RAISE EXCEPTION 'План рейса % недопустим: %', p_trip_id, v_errors;
    END IF;
    UPDATE trip SET status = 'approved' WHERE id = p_trip_id AND status = 'draft';
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Рейс % не является черновиком', p_trip_id;
    END IF;
    UPDATE fuel_request SET status = 'planned'
    WHERE status IN ('submitted', 'partially_done')
      AND id IN (SELECT rl.request_id
                 FROM delivery d
                 JOIN trip_stop s ON s.id = d.stop_id
                 JOIN request_line rl ON rl.id = d.request_line_id
                 WHERE s.trip_id = p_trip_id);
END $$ LANGUAGE plpgsql;

-- Разрешает слив по поставке, которая уже прибыла на АЗС.
-- Проверяет, что нет открытого отклонения, в резервуаре хватает места,
-- а у бензовоза есть насос, если он нужен.
-- Также проверяет остатки топлива, полную массу и нагрузки на оси.
-- Если всё правильно, переводит поставку в admitted.
CREATE PROCEDURE admit_discharge(p_delivery_id int) AS $$
DECLARE
    d        delivery%ROWTYPE;
    rl       request_line%ROWTYPE;
    v_trip   trip%ROWTYPE;
    v_errors text;
BEGIN
    SELECT * INTO d FROM delivery WHERE id = p_delivery_id;
    IF NOT FOUND OR d.status <> 'arrived' THEN
        RAISE EXCEPTION 'Поставка % не ожидает допуска к сливу', p_delivery_id;
    END IF;
    SELECT * INTO rl FROM request_line WHERE id = d.request_line_id;
    SELECT t.* INTO v_trip FROM trip t JOIN trip_stop s ON s.trip_id = t.id
    WHERE s.id = d.stop_id;

    IF EXISTS (SELECT 1 FROM deviation
               WHERE delivery_id = d.id AND status = 'open') THEN
        RAISE EXCEPTION 'По поставке % есть нерассмотренное отклонение', d.id;
    END IF;
    IF d.planned_volume > (SELECT available_volume FROM tank WHERE id = rl.tank_id) THEN
        RAISE EXCEPTION 'Объём слива превышает доступный объём резервуара';
    END IF;
    IF rl.needs_pump
       AND NOT (SELECT has_pump FROM truck_parameters WHERE truck_id = v_trip.truck_id) THEN
        RAISE EXCEPTION 'Для слива требуется насос, у бензовоза его нет';
    END IF;
    SELECT string_agg(details, '; ') INTO v_errors
    FROM check_trip_plan(v_trip.id)
    WHERE rule_code IN ('BR-06', 'BR-09', 'BR-10');
    IF v_errors IS NOT NULL THEN
        RAISE EXCEPTION 'Слив не допускается: %', v_errors;
    END IF;

    UPDATE delivery SET status = 'admitted' WHERE id = d.id;
END $$ LANGUAGE plpgsql;

-- Записывает, сколько топлива АЗС приняла после измерения.
-- Принятый объём не может быть отрицательным или больше отпущенного.
-- Если приняли всё — ставит accepted, часть — partially_accepted, ничего — rejected.
-- При положительном объёме ставит время оприходования, затем обновляет статус заявки.
CREATE PROCEDURE accept_delivery(p_delivery_id int, p_volume numeric) AS $$
DECLARE
    d delivery%ROWTYPE;
BEGIN
    SELECT * INTO d FROM delivery WHERE id = p_delivery_id;
    IF NOT FOUND OR d.status <> 'measured' THEN
        RAISE EXCEPTION 'Поставка % не ожидает приёмки', p_delivery_id;
    END IF;
    IF p_volume NOT BETWEEN 0 AND d.dispensed_volume THEN
        RAISE EXCEPTION 'Принятый объём должен быть от 0 до % л', d.dispensed_volume;
    END IF;

    UPDATE delivery
    SET accepted_volume = p_volume,
        status = CASE WHEN p_volume = 0 THEN 'rejected'
                      WHEN p_volume < dispensed_volume THEN 'partially_accepted'
                      ELSE 'accepted' END::delivery_status,
        posted_at = CASE WHEN p_volume > 0 THEN now() END
    WHERE id = d.id;

    -- заявка исполнена, если по каждой строке принят минимальный объём
    UPDATE fuel_request r
    SET status = CASE
        WHEN NOT EXISTS (
            SELECT 1 FROM request_line l
            WHERE l.request_id = r.id
              AND l.min_volume > (SELECT coalesce(sum(x.accepted_volume), 0)
                                  FROM delivery x
                                  WHERE x.request_line_id = l.id
                                    AND x.posted_at IS NOT NULL)) THEN 'done'
        WHEN EXISTS (
            SELECT 1 FROM request_line l JOIN delivery x ON x.request_line_id = l.id
            WHERE l.request_id = r.id
              AND x.status IN ('planned', 'arrived', 'admitted', 'discharging',
                               'measured')) THEN 'in_progress'
        ELSE 'partially_done' END::request_status
    WHERE r.id = (SELECT request_id FROM request_line WHERE id = d.request_line_id);
END $$ LANGUAGE plpgsql;

-- Применяет решение диспетчера по открытому отклонению.
-- Может оставить план как есть, отменить поставку, вернуть заявку на планирование
-- или уменьшить плановый объём поставки для частичного слива.
-- После изменения проверяет план рейса. Если появились нарушения, откатывает изменения.
-- Если всё правильно, записывает решение и переводит отклонение в decided.
CREATE PROCEDURE resolve_deviation(p_deviation_id int, p_decision deviation_decision,
                                   p_volume numeric DEFAULT NULL) AS $$
DECLARE
    dv       deviation%ROWTYPE;
    v_errors text;
BEGIN
    SELECT * INTO dv FROM deviation WHERE id = p_deviation_id;
    IF NOT FOUND OR dv.status <> 'open' THEN
        RAISE EXCEPTION 'Отклонение % не найдено или уже рассмотрено', p_deviation_id;
    END IF;

    IF p_decision IN ('cancel_delivery', 'reschedule') THEN
        UPDATE delivery SET status = 'cancelled' WHERE id = dv.delivery_id;
    ELSIF p_decision = 'partial_discharge' THEN
        UPDATE delivery SET planned_volume = p_volume WHERE id = dv.delivery_id;
    END IF;
    -- при переносе заявка снова ожидает планирования
    IF p_decision = 'reschedule' THEN
        UPDATE fuel_request SET status = 'submitted'
        WHERE id = (SELECT rl.request_id FROM delivery d
                    JOIN request_line rl ON rl.id = d.request_line_id
                    WHERE d.id = dv.delivery_id);
    END IF;

    SELECT string_agg(details, '; ') INTO v_errors FROM check_trip_plan(dv.trip_id);
    IF v_errors IS NOT NULL THEN
        RAISE EXCEPTION 'Решение недопустимо: %', v_errors;
    END IF;
    UPDATE deviation SET status = 'decided', decision = p_decision, decided_at = now()
    WHERE id = dv.id;
END $$ LANGUAGE plpgsql;

-- Завершает выполняющийся рейс.
-- У всех поставок должен быть итог, а все отклонения должны быть закрыты.
-- Если в отсеках осталось топливо, нужно выбрать возврат на нефтебазу.
-- После проверки ставит completed, время завершения и решение по остатку.
-- Сам остаток топлива не списывает.
CREATE PROCEDURE complete_trip(p_trip_id int, p_residual residual_action) AS $$
DECLARE
    v_rest numeric;
BEGIN
    IF EXISTS (SELECT 1 FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
               WHERE s.trip_id = p_trip_id
                 AND d.status NOT IN ('accepted', 'partially_accepted',
                                      'rejected', 'cancelled')) THEN
        RAISE EXCEPTION 'Рейс %: не по всем поставкам есть результат', p_trip_id;
    END IF;
    IF EXISTS (SELECT 1 FROM deviation
               WHERE trip_id = p_trip_id AND status <> 'closed') THEN
        RAISE EXCEPTION 'Рейс %: есть незакрытые отклонения', p_trip_id;
    END IF;
    SELECT coalesce(sum(current_volume), 0) INTO v_rest
    FROM compartment_load WHERE trip_id = p_trip_id;
    IF v_rest > 0 AND p_residual <> 'return_to_depot' THEN
        RAISE EXCEPTION 'Рейс %: в отсеках осталось % л, нужен возврат',
            p_trip_id, v_rest;
    END IF;

    UPDATE trip
    SET status = 'completed', actual_end = now(), residual_action = p_residual
    WHERE id = p_trip_id AND status = 'in_progress';
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Рейс % не выполняется', p_trip_id;
    END IF;
END $$ LANGUAGE plpgsql;
