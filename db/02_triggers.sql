


-- Проверяет, что привязки пользователя к АЗС и нефтебазе соответствуют его роли.
CREATE FUNCTION check_user_role() RETURNS trigger AS $$
DECLARE
    v_role varchar(100);
BEGIN
    SELECT name INTO STRICT v_role FROM app_role WHERE id = NEW.role_id;
    IF (v_role = 'station_operator') <> (NEW.station_id IS NOT NULL) THEN
        RAISE EXCEPTION 'Привязка к АЗС допустима только для оператора АЗС';
    END IF;
    IF (v_role = 'depot_operator') <> (NEW.depot_id IS NOT NULL) THEN
        RAISE EXCEPTION 'Привязка к нефтебазе допустима только для оператора нефтебазы';
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

-- Проверяет роль пользователя.
-- У оператора АЗС должна быть указана его АЗС, у оператора нефтебазы — его нефтебаза.
-- Другим ролям эти привязки запрещены.
CREATE TRIGGER trg_app_user_role_check
    BEFORE INSERT OR UPDATE OF role_id, station_id, depot_id ON app_user
    FOR EACH ROW EXECUTE FUNCTION check_user_role();

-- Проверяет, что после переименования роли привязки её пользователей останутся правильными.
CREATE FUNCTION check_role_name() RETURNS trigger AS $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM app_user
        WHERE role_id = OLD.id
          AND ((NEW.name = 'station_operator') <> (station_id IS NOT NULL)
            OR (NEW.name = 'depot_operator') <> (depot_id IS NOT NULL))) THEN
        RAISE EXCEPTION 'Новое наименование роли противоречит привязкам пользователей';
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

-- Проверяет переименование роли.
-- Не даёт переименовать роль так, чтобы у её пользователей появились неправильные привязки.
-- Например, превратить оператора АЗС в водителя, оставив ему привязанную АЗС.
CREATE TRIGGER trg_app_role_name_check
    BEFORE UPDATE OF name ON app_role
    FOR EACH ROW EXECUTE FUNCTION check_role_name();

-- Проверяет роль водителя и занятость машины и водителя на время рейса.
CREATE FUNCTION check_trip() RETURNS trigger AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM app_user u
                   JOIN app_role r ON r.id = u.role_id
                   WHERE u.id = NEW.driver_id AND r.name = 'driver') THEN
        RAISE EXCEPTION 'Пользователь % не является водителем', NEW.driver_id;
    END IF;
    IF NEW.status NOT IN ('completed', 'cancelled') AND EXISTS (
        SELECT 1 FROM trip t
        WHERE t.id <> NEW.id AND t.status NOT IN ('completed', 'cancelled')
          AND (t.truck_id = NEW.truck_id OR t.driver_id = NEW.driver_id)
          AND t.planned_start < NEW.planned_end
          AND t.planned_end > NEW.planned_start) THEN
        RAISE EXCEPTION 'Бензовоз или водитель уже назначен на пересекающийся рейс';
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

-- Проверяет назначение рейса.
-- Назначенный водитель должен иметь роль водителя.
-- Нельзя назначить машину или водителя на два пересекающихся по времени рейса,
-- если эти рейсы не завершены и не отменены.
CREATE TRIGGER trg_trip_check
    BEFORE INSERT OR UPDATE OF truck_id, driver_id, planned_start, planned_end, status
    ON trip
    FOR EACH ROW EXECUTE FUNCTION check_trip();
-- Проверяет загрузку отсека и вычисляет остаток: загрузили минус отпустили.
CREATE FUNCTION check_compartment_load() RETURNS trigger AS $$
DECLARE
    c  compartment%ROWTYPE;
    tr truck%ROWTYPE;
    tp truck_parameters%ROWTYPE;
BEGIN
    SELECT * INTO c FROM compartment WHERE id = NEW.compartment_id;
    SELECT tk.* INTO tr FROM trip t JOIN truck tk ON tk.id = t.truck_id
    WHERE t.id = NEW.trip_id;
    SELECT * INTO STRICT tp FROM truck_parameters WHERE truck_id = tr.id;

    IF c.truck_id <> tr.id THEN
        RAISE EXCEPTION 'Отсек % не принадлежит бензовозу рейса', c.id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compartment_product
                   WHERE compartment_id = c.id AND product_id = NEW.product_id) THEN
        RAISE EXCEPTION 'Продукт % не разрешён для отсека %', NEW.product_id, c.id;
    END IF;
    IF greatest(NEW.planned_volume, NEW.actual_volume) > c.capacity THEN
        RAISE EXCEPTION 'Объём превышает вместимость отсека % (% л)', c.id, c.capacity;
    END IF;
    IF NEW.discharge_mode = 'metered' AND NOT tp.has_meter THEN
        RAISE EXCEPTION 'Дозированный отпуск невозможен без измерительной системы';
    END IF;

    NEW.current_volume := coalesce(NEW.actual_volume, 0)
        - (SELECT coalesce(sum(dispensed_volume), 0) FROM delivery
           WHERE compartment_load_id = NEW.id);
    RETURN NEW;
END $$ LANGUAGE plpgsql;

-- Проверяет загрузку отсека.
-- Отсек должен принадлежать машине рейса, топливо должно быть разрешено для этого отсека,
-- а объём — помещаться в него. Для дозированного слива нужна измерительная система.
-- Ещё он вычисляет остаток: фактически загрузили минус отпустили.
CREATE TRIGGER trg_compartment_load_check
    BEFORE INSERT OR UPDATE ON compartment_load
    FOR EACH ROW EXECUTE FUNCTION check_compartment_load();

-- Проверяет соответствие поставки рейсу и заявке, полный слив и число одновременных сливов.
CREATE FUNCTION check_delivery() RETURNS trigger AS $$
DECLARE
    l compartment_load%ROWTYPE;
    s trip_stop%ROWTYPE;
BEGIN
    SELECT * INTO l FROM compartment_load WHERE id = NEW.compartment_load_id;
    SELECT * INTO s FROM trip_stop WHERE id = NEW.stop_id;

    IF s.trip_id <> l.trip_id THEN
        RAISE EXCEPTION 'Остановка и отсек относятся к разным рейсам';
    END IF;
    IF s.station_id <> (SELECT r.station_id FROM request_line rl
                        JOIN fuel_request r ON r.id = rl.request_id
                        WHERE rl.id = NEW.request_line_id) THEN
        RAISE EXCEPTION 'Остановка не относится к АЗС заявки';
    END IF;
    IF l.product_id <> (SELECT t.product_id FROM request_line rl
                        JOIN tank t ON t.id = rl.tank_id
                        WHERE rl.id = NEW.request_line_id) THEN
        RAISE EXCEPTION 'Продукт отсека не совпадает с продуктом резервуара';
    END IF;
    IF l.discharge_mode = 'full' AND NEW.status <> 'cancelled' AND EXISTS (
        SELECT 1 FROM delivery
        WHERE compartment_load_id = l.id AND id <> NEW.id
          AND status <> 'cancelled') THEN
        RAISE EXCEPTION 'При полном сливе отсек закрепляется за одной поставкой';
    END IF;
    IF NEW.status = 'discharging' AND (
        SELECT count(*) FROM delivery d JOIN trip_stop ts ON ts.id = d.stop_id
        WHERE ts.trip_id = l.trip_id AND d.status = 'discharging'
          AND d.id <> NEW.id) >= 2 THEN
        RAISE EXCEPTION 'Одновременно сливается не более двух отсеков';
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

-- Проверяет поставку.
-- Остановка и загруженный отсек должны относиться к одному рейсу.
-- АЗС и топливо должны совпадать с заявкой.
-- При полном сливе у отсека может быть только одна неотменённая поставка,
-- а одновременно в рейсе могут сливаться максимум два отсека.
CREATE TRIGGER trg_delivery_check
    BEFORE INSERT OR UPDATE ON delivery
    FOR EACH ROW EXECUTE FUNCTION check_delivery();

-- Запускает пересчёт остатка топлива в отсеке после изменения отпущенного объёма.
CREATE FUNCTION update_load_rest() RETURNS trigger AS $$
BEGIN
    UPDATE compartment_load SET current_volume = current_volume
    WHERE id = NEW.compartment_load_id;
    RETURN NULL;
END $$ LANGUAGE plpgsql;

-- Запускает пересчёт остатка.
-- Когда добавили поставку или изменили отпущенный объём, заново считает остаток в отсеке.
-- Отпустить больше загруженного не получится: остаток станет отрицательным,
-- и база отклонит изменение.
CREATE TRIGGER trg_delivery_rest
    AFTER INSERT OR UPDATE OF dispensed_volume ON delivery
    FOR EACH ROW EXECUTE FUNCTION update_load_rest();
    

-- Записывает в журнал, кто, когда и какое действие выполнил над записью.
CREATE FUNCTION log_change() RETURNS trigger AS $$
DECLARE
    rec jsonb := CASE WHEN TG_OP = 'DELETE' THEN to_jsonb(OLD) ELSE to_jsonb(NEW) END;
BEGIN
    INSERT INTO operation_log (user_id, action, entity_type, entity_id, details)
    VALUES (nullif(current_setting('app.user_id', true), '')::int, lower(TG_OP),
            TG_TABLE_NAME, (rec ->> 'id')::bigint, rec);
    RETURN NULL;
END $$ LANGUAGE plpgsql;

-- Записывает в журнал создание, изменение и удаление заявки.
CREATE TRIGGER trg_fuel_request_log AFTER INSERT OR UPDATE OR DELETE ON fuel_request
    FOR EACH ROW EXECUTE FUNCTION log_change();
-- Записывает в журнал создание, изменение и удаление рейса.
CREATE TRIGGER trg_trip_log AFTER INSERT OR UPDATE OR DELETE ON trip
    FOR EACH ROW EXECUTE FUNCTION log_change();
-- Записывает в журнал создание, изменение и удаление поставки.
CREATE TRIGGER trg_delivery_log AFTER INSERT OR UPDATE OR DELETE ON delivery
    FOR EACH ROW EXECUTE FUNCTION log_change();
-- Записывает в журнал создание, изменение и удаление отклонения.
CREATE TRIGGER trg_deviation_log AFTER INSERT OR UPDATE OR DELETE ON deviation
    FOR EACH ROW EXECUTE FUNCTION log_change();
