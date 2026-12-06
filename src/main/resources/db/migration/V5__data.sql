-- Заполнение базы тестовыми данными
-- Запуск после create.sql и triggers.sql на пустой схеме:
--   psql -h pg -d studs -f data.sql
-- Идентификаторы назначаются по порядку вставки, начиная с 1.
-- У всех тестовых пользователей пароль 'password' (хеш bcrypt).


-- Справочники

INSERT INTO product (name, density) VALUES
    ('АИ-92', 0.735), ('АИ-95', 0.750), ('АИ-98', 0.760), ('ДТ', 0.840);

INSERT INTO depot (name, address, latitude, longitude) VALUES
    ('Нефтебаза «Северная»', 'пос. Парголово, Ленинградская ул., 2', 60.081, 30.262),
    ('Нефтебаза «Южная»', 'пос. Шушары, Московское ш., 177', 59.801, 30.384);

INSERT INTO depot_product (depot_id, product_id, available_volume) VALUES
    (1, 1, 450000), (1, 2, 380000), (1, 3, 60000), (1, 4, 520000),
    (2, 1, 300000), (2, 2, 250000), (2, 4, 400000);

INSERT INTO station (name, address, latitude, longitude, service_minutes) VALUES
    ('АЗС № 1', 'пр. Энгельса, 120', 60.031, 30.331, 40),
    ('АЗС № 2', 'Выборгское ш., 15', 60.048, 30.301, 40),
    ('АЗС № 3', 'Московский пр., 200', 59.851, 30.321, 45),
    ('АЗС № 4', 'пр. Ветеранов, 87', 59.836, 30.248, 45),
    ('АЗС № 5', 'Софийская ул., 60', 59.861, 30.402, 40),
    ('АЗС № 6', 'Пулковское ш., 35', 59.803, 30.322, 50);

-- Резервуары: у каждой АЗС АИ-92, АИ-95 и ДТ, у АЗС № 1 и № 3 ещё АИ-98.
-- Доступный объём -- 95 % вместимости за вычетом остатка.
INSERT INTO tank (station_id, product_id, number, capacity, current_volume,
                  available_volume, measured_at)
SELECT s, p, n, cap, cur, round(cap * 0.95 - cur), now() - interval '1 hour'
FROM (VALUES
    (1, 1, 1, 25000, 11000), (1, 2, 2, 25000, 14000), (1, 4, 3, 30000, 9000),
    (1, 3, 4, 15000, 6000),
    (2, 1, 1, 25000, 12500), (2, 2, 2, 25000, 8000), (2, 4, 3, 30000, 16000),
    (3, 1, 1, 25000, 10000), (3, 2, 2, 25000, 9500), (3, 4, 3, 30000, 15000),
    (3, 3, 4, 15000, 7000),
    (4, 1, 1, 25000, 13000), (4, 2, 2, 25000, 12000), (4, 4, 3, 30000, 17000),
    (5, 1, 1, 25000, 9000), (5, 2, 2, 25000, 15000), (5, 4, 3, 30000, 27000),
    (6, 1, 1, 25000, 10500), (6, 2, 2, 25000, 11000), (6, 4, 3, 30000, 14000)
) AS v (s, p, n, cap, cur);

INSERT INTO app_role (name) VALUES
    ('admin'), ('dispatcher'), ('station_operator'), ('depot_operator'), ('driver');

INSERT INTO app_user (login, password_hash, full_name, role_id, station_id, depot_id)
SELECT login,
       '$2a$10$7gugs/.6R1NRKibTTLskwerwPQ0FFktaOFigj0skrhlPoEyw2tea6',
       full_name, (SELECT id FROM app_role WHERE name = v.role), station_id, depot_id
FROM (VALUES
    ('admin',     'Смирнов Олег Петрович',      'admin',            NULL, NULL),
    ('dispatch1', 'Кузнецова Анна Сергеевна',   'dispatcher',       NULL, NULL),
    ('dispatch2', 'Попов Дмитрий Игоревич',     'dispatcher',       NULL, NULL),
    ('station1',  'Васильева Елена Олеговна',   'station_operator', 1,    NULL),
    ('station2',  'Морозов Игорь Викторович',   'station_operator', 2,    NULL),
    ('station3',  'Новикова Мария Андреевна',   'station_operator', 3,    NULL),
    ('station4',  'Фёдоров Павел Николаевич',   'station_operator', 4,    NULL),
    ('station5',  'Волкова Ольга Дмитриевна',   'station_operator', 5,    NULL),
    ('station6',  'Алексеев Артём Сергеевич',   'station_operator', 6,    NULL),
    ('depot1',    'Лебедев Николай Иванович',   'depot_operator',   NULL, 1),
    ('depot2',    'Семёнова Ирина Павловна',    'depot_operator',   NULL, 2),
    ('driver1',   'Егоров Андрей Михайлович',   'driver',           NULL, NULL),
    ('driver2',   'Павлов Сергей Александрович', 'driver',          NULL, NULL),
    ('driver3',   'Козлов Максим Юрьевич',      'driver',           NULL, NULL),
    ('driver4',   'Степанов Роман Олегович',    'driver',           NULL, NULL),
    ('driver5',   'Николаев Илья Викторович',   'driver',           NULL, NULL)
) AS v (login, full_name, role, station_id, depot_id);

-- Бензовозы: 1 -- машина из примера первого этапа; 5 -- в ремонте

INSERT INTO truck (reg_number, is_available) VALUES
    ('А101ВС178', true),
    ('В202ОР178', true),
    ('Е303КХ178', true),
    ('К404МН178', true),
    ('М505ТТ178', false);

INSERT INTO truck_parameters (truck_id, curb_mass, max_gross_mass, has_pump,
                              has_meter) VALUES
    (1, 15000, 40000, true,  true),
    (2, 14500, 40000, true,  true),
    (3, 13500, 38000, false, false),
    (4, 12000, 32000, true,  false),
    (5, 15000, 40000, true,  true);


INSERT INTO compartment (truck_id, number, capacity) VALUES
    (1, 1, 5000), (1, 2, 6000), (1, 3, 7000), (1, 4, 7000),
    (2, 1, 7000), (2, 2, 7000), (2, 3, 6000), (2, 4, 5000),
    (3, 1, 6000), (3, 2, 6000), (3, 3, 6000), (3, 4, 6000),
    (4, 1, 8000), (4, 2, 8000),
    (5, 1, 7000), (5, 2, 7000), (5, 3, 7000), (5, 4, 7000);

-- Бензовоз 3 возит только бензин, бензовоз 4 -- только ДТ
INSERT INTO compartment_product (compartment_id, product_id)
SELECT c.id, p.id
FROM compartment c JOIN truck t ON t.id = c.truck_id CROSS JOIN product p
WHERE NOT (t.reg_number = 'Е303КХ178' AND p.name = 'ДТ')
  AND NOT (t.reg_number = 'К404МН178' AND p.name <> 'ДТ');
-- Контролируемые группы осей: доля снаряжённой массы и допустимая нагрузка
INSERT INTO axle_group (truck_id, name, empty_load, max_load)
SELECT t.id, g.name, round(tp.curb_mass * g.share), g.max_load
FROM truck t JOIN truck_parameters tp ON tp.truck_id = t.id
CROSS JOIN (VALUES
    ('передняя ось тягача', 0.30, 7500),
    ('ведущая ось тягача',  0.27, 11500),
    ('оси полуприцепа',     0.43, 24000)
) AS g (name, share, max_load);

-- Доли массы отсека по группам осей: чем дальше отсек, тем больше
-- нагрузка на оси полуприцепа
INSERT INTO compartment_axle_load (compartment_id, axle_group_id, load_share)
SELECT c.id, a.id, s.share
FROM compartment c
JOIN (SELECT truck_id, count(*) AS n FROM compartment GROUP BY truck_id) k
  ON k.truck_id = c.truck_id
JOIN (VALUES
    (4, 1, 'передняя ось тягача', 0.04), (4, 1, 'ведущая ось тягача', 0.52),
    (4, 1, 'оси полуприцепа', 0.44),
    (4, 2, 'передняя ось тягача', 0.02), (4, 2, 'ведущая ось тягача', 0.38),
    (4, 2, 'оси полуприцепа', 0.60),
    (4, 3, 'передняя ось тягача', 0.01), (4, 3, 'ведущая ось тягача', 0.22),
    (4, 3, 'оси полуприцепа', 0.77),
    (4, 4, 'ведущая ось тягача', 0.08), (4, 4, 'оси полуприцепа', 0.92),
    (2, 1, 'передняя ось тягача', 0.03), (2, 1, 'ведущая ось тягача', 0.45),
    (2, 1, 'оси полуприцепа', 0.52),
    (2, 2, 'передняя ось тягача', 0.01), (2, 2, 'ведущая ось тягача', 0.15),
    (2, 2, 'оси полуприцепа', 0.84)
) AS s (n, number, axle, share) ON s.n = k.n AND s.number = c.number
JOIN axle_group a ON a.truck_id = c.truck_id AND a.name = s.axle;

-- Допустимые заполнения:
--   с измерительной системой -- загрузка от 1000 л, в пути любой остаток;
--   бензовоз 3 -- только полная загрузка, в пути полный или пустой отсек;
--   бензовоз 4 -- загрузка от 80 %, в пути от 80 % или пустой отсек.
INSERT INTO compartment_fill_rule (compartment_id, purpose, min_volume, max_volume)
SELECT c.id, r.purpose::fill_purpose,
       CASE r.kind WHEN 'from1000' THEN 1000 WHEN 'zero' THEN 0
                   WHEN 'any' THEN 0 WHEN 'full' THEN c.capacity
                   ELSE c.capacity * 0.8 END,
       CASE r.kind WHEN 'zero' THEN 0 ELSE c.capacity END
FROM compartment c JOIN truck t ON t.id = c.truck_id
JOIN truck_parameters tp ON tp.truck_id = t.id
JOIN (VALUES
    ('meter', 'loading', 'from1000'), ('meter', 'transit', 'any'),
    ('nominal', 'loading', 'full'), ('nominal', 'transit', 'full'),
    ('nominal', 'transit', 'zero'),
    ('partial', 'loading', 'from80'), ('partial', 'transit', 'from80'),
    ('partial', 'transit', 'zero')
) AS r (grp, purpose, kind)
  ON r.grp = CASE WHEN tp.has_meter THEN 'meter'
                  WHEN t.reg_number = 'Е303КХ178' THEN 'nominal'
                  ELSE 'partial' END;

-- Заявки текущего периода

INSERT INTO fuel_request (station_id, status, created_at, submitted_at, comment) VALUES
    (1, 'partially_done', current_date - 3, current_date - 3 + time '10:00', NULL),
    (2, 'done',           current_date - 3, current_date - 3 + time '11:00', NULL),
    (3, 'in_progress',    current_date - 2, current_date - 2 + time '09:30', NULL),
    (4, 'in_progress',    current_date - 2, current_date - 2 + time '12:00',
        'Слив только насосом'),
    (5, 'planned',        current_date - 1, current_date - 1 + time '09:00', NULL),
    (6, 'planned',        current_date - 1, current_date - 1 + time '10:15', NULL),
    (5, 'in_progress',    current_date - 1, current_date - 1 + time '14:00', NULL),
    (6, 'submitted',      current_date,     current_date + time '08:40', NULL),
    (1, 'submitted',      current_date,     current_date + time '09:10', NULL),
    (2, 'draft',          current_date,     NULL, 'Уточнить объём'),
    (4, 'cancelled',      current_date - 2, current_date - 2 + time '15:00',
        'Отменена оператором АЗС');

-- Окно приёма: день относительно текущей даты, время начала и длительность в часах
INSERT INTO request_line (request_id, tank_id, min_volume, max_volume,
                          preferred_volume, window_start, window_end, needs_pump)
SELECT r, t, mn, mx, pref, current_date + d + h::time,
       current_date + d + h::time + len * interval '1 hour', pump
FROM (VALUES
    (1,  2,  4500, 5000,  5000, -1, '08:00', 4,  false),
    (1,  3,  7000, 7000,  NULL, -1, '08:00', 4,  false),
    (2,  6,  6000, 7000,  7000, -1, '10:00', 4,  false),
    (3,  9,  3500, 4500,  4000,  0, '08:00', 4,  false),
    (3,  10, 5000, 6000,  6000,  0, '08:00', 4,  false),
    (4,  13, 3000, 3000,  NULL,  0, '10:00', 6,  true),
    (5,  15, 5000, 6000,  6000,  1, '08:00', 4,  false),
    (6,  19, 6000, 6000,  NULL,  1, '10:00', 5,  false),
    (7,  17, 6000, 6500,  6400,  0, '09:00', 4,  false),
    (8,  20, 8000, 10000, NULL,  1, '08:00', 36, false),
    (8,  18, 4000, 6000,  5000,  1, '08:00', 36, false),
    (9,  4,  3000, 5000,  NULL,  2, '08:00', 10, false),
    (10, 5,  5000, 7000,  NULL,  3, '08:00', 10, false),
    (11, 14, 6000, 8000,  NULL,  0, '08:00', 10, false)
) AS v (r, t, mn, mx, pref, d, h, len, pump);

-- Рейс 1 (вчера, завершён): пример первого этапа -- отсеки 5000, 6000, 7000,
-- 7000 л; АЗС № 1 получает 5000 л АИ-95 и 7000 л ДТ, АЗС № 2 -- 7000 л АИ-95,
-- второй отсек пуст.
-- Рейс 2 (сегодня, выполняется): дозированный отпуск 7000 л АИ-95 -- 4000 л на
-- АЗС № 3 и 3000 л на АЗС № 4.
-- Рейс 3 (завтра, утверждён).
-- Рейс 4 (сегодня, приостановлен): у резервуара АЗС № 5 нет свободного объёма.
INSERT INTO trip (truck_id, driver_id, depot_id, status, planned_start, planned_end,
                  actual_start)
SELECT tr, drv, dep, st::trip_status, current_date + d + p_start::time,
       current_date + d + p_end::time, current_date + d + a_start::time
FROM (VALUES
    (1, 12, 1, 'in_progress', -1, '06:00', '13:00', '06:05'),
    (2, 13, 2, 'in_progress',  0, '06:00', '14:00', '06:10'),
    (3, 14, 2, 'approved',     1, '06:00', '13:00', NULL),
    (4, 15, 2, 'suspended',    0, '07:00', '12:00', '07:00')
) AS v (tr, drv, dep, st, d, p_start, p_end, a_start);

INSERT INTO trip_stop (trip_id, station_id, seq_no, planned_arrival,
                       actual_arrival) VALUES
    (1, 1, 1, current_date - 1 + time '08:30', current_date - 1 + time '08:40'),
    (1, 2, 2, current_date - 1 + time '10:30', current_date - 1 + time '11:05'),
    (2, 3, 1, current_date + time '08:30', current_date + time '08:25'),
    (2, 4, 2, current_date + time '11:00', current_date + time '11:10'),
    (3, 5, 1, current_date + 1 + time '08:30', NULL),
    (3, 6, 2, current_date + 1 + time '10:30', NULL),
    (4, 5, 1, current_date + time '09:00', current_date + time '09:15');

INSERT INTO compartment_load (trip_id, compartment_id, product_id, discharge_mode,
                              planned_volume, actual_volume) VALUES
    (1, 1, 2, 'full', 5000, 5000),
    (1, 3, 4, 'full', 7000, 7000),
    (1, 4, 2, 'full', 7000, 7000),
    (2, 5, 2, 'metered', 7000, 7000),
    (2, 7, 4, 'full', 6000, 6000),
    (3, 9, 1, 'full', 6000, NULL),
    (3, 10, 2, 'full', 6000, NULL),
    (4, 13, 4, 'full', 6400, 6400);

INSERT INTO delivery (stop_id, request_line_id, compartment_load_id, status,
                      planned_volume, dispensed_volume, accepted_volume,
                      started_at, finished_at, posted_at)
VALUES
    (1, 1, 1, 'accepted', 5000, 5000, 5000, current_date - 1 + time '09:00',
        current_date - 1 + time '09:25', current_date - 1 + time '09:50'),
    (1, 2, 2, 'partially_accepted', 7000, 7000, 6950, current_date - 1 + time '09:00',
        current_date - 1 + time '09:35', current_date - 1 + time '09:55'),
    (2, 3, 3, 'accepted', 7000, 7000, 7000, current_date - 1 + time '11:20',
        current_date - 1 + time '11:50', current_date - 1 + time '12:10'),
    (3, 4, 4, 'accepted', 4000, 4000, 3990, current_date + time '08:40',
        current_date + time '09:00', NULL),
    (3, 5, 5, 'accepted', 6000, 6000, 6000, current_date + time '08:40',
        current_date + time '09:10', current_date + time '09:30'),
    (4, 6, 4, 'admitted', 3000, NULL, NULL, NULL, NULL, NULL),
    (5, 7, 6, 'planned', 6000, NULL, NULL, NULL, NULL, NULL),
    (6, 8, 7, 'planned', 6000, NULL, NULL, NULL, NULL, NULL),
    (7, 9, 8, 'arrived', 6400, NULL, NULL, NULL, NULL, NULL);

INSERT INTO deviation (trip_id, delivery_id, type, description, status, decision,
                       result, registered_at, decided_at, closed_at) VALUES
    (1, 3, 'delay', 'Площадка слива АЗС № 2 занята другим бензовозом', 'closed', 'wait',
        'Слив выполнен после освобождения площадки', current_date - 1 + time '11:05',
        current_date - 1 + time '11:08', current_date - 1 + time '11:50'),
    (1, 2, 'other', 'Принятый объём ДТ меньше отпущенного на 50 л', 'closed', 'wait',
        'Расхождение в пределах погрешности, приёмка частичная',
        current_date - 1 + time '09:40', current_date - 1 + time '09:45',
        current_date - 1 + time '09:50'),
    (4, 9, 'insufficient_space', 'Свободный объём резервуара ДТ 1500 л вместо 6400 л',
        'open', NULL, NULL, current_date + time '09:20', NULL, NULL);

UPDATE trip SET status = 'completed', actual_end = current_date - 1 + time '12:40',
                residual_action = 'no_residual'
WHERE id = 1;

-- История: два завершённых рейса за предыдущие дни.
-- Идентификаторы продолжают записи выше: заявки 12–13, строки 15–16,
-- рейсы 5–6, остановки 8–9, загрузки 9–10, поставки 10–11.

INSERT INTO fuel_request (station_id, status, created_at, submitted_at) VALUES
    (1, 'done', current_date - 4 + time '10:00', current_date - 4 + time '11:00'),
    (2, 'done', current_date - 3 + time '10:00', current_date - 3 + time '11:00');

INSERT INTO request_line (request_id, tank_id, min_volume, max_volume,
                          window_start, window_end) VALUES
    (12, 2, 5000, 5000, current_date - 3 + time '06:00',
        current_date - 3 + time '12:00'),
    (13, 6, 7000, 7000, current_date - 2 + time '06:00',
        current_date - 2 + time '12:00');

INSERT INTO trip (truck_id, driver_id, depot_id, status, planned_start, planned_end,
                  actual_start, actual_end, residual_action) VALUES
    (1, 12, 1, 'completed', current_date - 3 + time '06:00',
        current_date - 3 + time '12:00', current_date - 3 + time '06:05',
        current_date - 3 + time '11:30', 'no_residual'),
    (2, 13, 2, 'completed', current_date - 2 + time '06:00',
        current_date - 2 + time '12:00', current_date - 2 + time '06:10',
        current_date - 2 + time '11:40', 'no_residual');

INSERT INTO trip_stop (trip_id, station_id, seq_no, planned_arrival,
                       actual_arrival) VALUES
    (5, 1, 1, current_date - 3 + time '08:00', current_date - 3 + time '08:05'),
    (6, 2, 1, current_date - 2 + time '08:00', current_date - 2 + time '08:10');

INSERT INTO compartment_load (trip_id, compartment_id, product_id, discharge_mode,
                              planned_volume, actual_volume) VALUES
    (5, 1, 2, 'full', 5000, 5000),
    (6, 5, 2, 'full', 7000, 7000);

INSERT INTO delivery (stop_id, request_line_id, compartment_load_id, status,
                      planned_volume, dispensed_volume, accepted_volume,
                      started_at, finished_at, posted_at) VALUES
    (8, 15, 9, 'accepted', 5000, 5000, 5000, current_date - 3 + time '08:15',
        current_date - 3 + time '08:45', current_date - 3 + time '09:00'),
    (9, 16, 10, 'accepted', 7000, 7000, 7000, current_date - 2 + time '08:20',
        current_date - 2 + time '08:55', current_date - 2 + time '09:10');
